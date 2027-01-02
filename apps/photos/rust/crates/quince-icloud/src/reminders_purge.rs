//! Permanent removal of soft-deleted reminders and their validating references.
use super::{details, field, ZoneClient, CONTAINER, ZONE};
use crate::Result;
use serde_json::{json, Value};
use std::collections::{BTreeMap, BTreeSet};

fn child_name(kind: &str, id: &str) -> String {
    if id.starts_with(&format!("{kind}/")) {
        id.to_owned()
    } else {
        format!("{kind}/{id}")
    }
}

fn gone(record: &Value) -> bool {
    matches!(record["serverErrorCode"].as_str(), Some("UNKNOWN_ITEM" | "NOT_FOUND"))
        || (record.get("serverErrorCode").is_none() && record["deleted"] == true)
}

// A tag is essential: a concurrent restore or reassignment must veto the entire deletion.
fn delete_op(record: &Value) -> Option<Value> {
    if record.get("serverErrorCode").is_some() || record.get("reason").is_some() {
        return None;
    }
    let tag = record["recordChangeTag"].as_str().filter(|s| !s.is_empty())?;
    let name = field::record_name(record)?;
    Some(json!({"operationType": "delete", "record": {
        "recordName": name, "recordChangeTag": tag,
    }}))
}

/// Only the supplied reminders may be purged. Check both ends of every association,
/// then delete the entire tree in a single atomic modify, leaves first.
pub async fn purge_batch_cloudkit(
    http: &reqwest::Client,
    root: &str,
    params: Vec<(String, String)>,
    guids: &[String],
) -> Result<Vec<String>> {
    let client = ZoneClient::new(http, root, CONTAINER, params);
    let roots = client.lookup_replies(ZONE, guids).await?;
    let mut confirmed = Vec::new();
    let mut groups = BTreeMap::new();
    let mut children = BTreeSet::new();
    for guid in guids {
        let Some(record) = roots.get(guid) else { continue };
        if gone(record) {
            confirmed.push(guid.clone());
            continue;
        }
        if record["recordType"] != "Reminder" || !field::flag(record, "Deleted") {
            continue;
        }
        let Some(op) = delete_op(record) else { continue };
        groups.insert(guid.clone(), vec![op]);
        for kind in ["Alarm", "Attachment", "Hashtag", "RecurrenceRule"] {
            for id in details::id_list(record, &format!("{kind}IDs")) {
                children.insert((child_name(kind, &id), kind, guid.clone(), guid.clone()));
            }
        }
    }
    // An alarm's trigger itself holds a validating reference to that alarm.
    for relation in ["Reminder", "Alarm"] {
        let names: Vec<_> = children.iter().map(|(name, _, _, _)| name.clone()).collect();
        let records = client.lookup_replies(ZONE, &names).await?;
        let mut triggers = BTreeSet::new();
        for (name, kind, parent, root) in children {
            let Some(record) = records.get(&name) else { continue };
            if gone(record) || record["recordType"] != kind {
                continue;
            }
            let Some(owner) = field::reference(record, relation) else { continue };
            if owner != parent {
                continue;
            }
            let Some(op) = delete_op(record) else { continue };
            if kind == "Alarm" {
                if let Some(id) = field::string(record, "TriggerID") {
                    triggers.insert((child_name("AlarmTrigger", &id), "AlarmTrigger", name, root.clone()));
                }
            }
            if let Some(group) = groups.get_mut(&root) {
                group.push(op);
            }
        }
        children = triggers;
    }
    // Never split a reminder from its dependents. A rejected group can be isolated
    // without replaying successful writes or fetching newer tags.
    let groups: Vec<_> = groups.into_iter().filter(|(_, ops)| ops.len() <= 200).collect();
    let mut pending = vec![groups.as_slice()];
    while let Some(batch) = pending.pop() {
        if batch.is_empty() { continue; }
        let ops: Vec<_> = batch.iter().flat_map(|(_, ops)| ops.iter().rev().cloned()).collect();
        if ops.len() <= 200 {
            let names = client.modify_ops(ZONE, &ops, true).await?;
            if ops.iter().all(|op| names.iter().any(|name| op["record"]["recordName"] == *name)) {
                confirmed.extend(batch.iter().map(|(id, _)| id.clone()));
                continue;
            }
            if !names.is_empty() { continue; }
        }
        if batch.len() > 1 {
            let (left, right) = batch.split_at(batch.len() / 2);
            pending.extend([right, left]);
        }
    }
    Ok(confirmed)
}

#[cfg(test)]
mod tests {
    use super::*;
    use wiremock::matchers::path_regex;
    use wiremock::{Mock, MockServer, Request, ResponseTemplate};

    async fn server(records: Vec<Value>) -> MockServer {
        let server = MockServer::start().await;
        Mock::given(path_regex("/records/lookup$"))
            .respond_with(move |req: &Request| {
                let body: Value = serde_json::from_slice(&req.body).unwrap();
                let found: Vec<_> = records.iter().filter(|record| {
                    body["records"].as_array().unwrap().iter()
                        .any(|r| r["recordName"] == record["recordName"])
                }).collect();
                ResponseTemplate::new(200).set_body_json(json!({"records": found}))
            })
            .mount(&server).await;
        Mock::given(path_regex("/records/modify$"))
            .respond_with(|req: &Request| {
                let body: Value = serde_json::from_slice(&req.body).unwrap();
                let ops = body["operations"].as_array().unwrap();
                let conflict = ops.iter().any(|op| op["record"]["recordName"] == "Reminder/stale");
                let replies: Vec<_> = ops.iter().map(|op| {
                    let name = &op["record"]["recordName"];
                    if conflict {
                        json!({"recordName": name, "serverErrorCode": "CONFLICT"})
                    } else {
                        json!({"recordName": name, "deleted": true})
                    }
                }).collect();
                ResponseTemplate::new(200).set_body_json(json!({"records": replies}))
            })
            .mount(&server).await;
        server
    }

    fn deleted(name: &str) -> Value {
        json!({"recordName": name, "recordType": "Reminder", "recordChangeTag": "v1",
               "fields": {"Deleted": {"value": 1}}})
    }

    #[tokio::test]
    async fn purge_includes_only_verified_dependents_in_one_atomic_write() {
        let mut reminder = deleted("Reminder/r");
        reminder["fields"]["AlarmIDs"] = json!({"value": ["a", "Alarm/moved"]});
        reminder["fields"]["AttachmentIDs"] = json!({"value": ["file"]});
        let server = server(vec![
            reminder,
            json!({"recordName":"Alarm/a", "recordType":"Alarm", "recordChangeTag":"v2",
                   "fields":{"Reminder":{"value":{"recordName":"Reminder/r"}}, "TriggerID":{"value":"t"}}}),
            json!({"recordName":"Alarm/moved", "recordType":"Alarm", "recordChangeTag":"v3",
                   "fields":{"Reminder":{"value":{"recordName":"Reminder/other"}}}}),
            json!({"recordName":"AlarmTrigger/t", "recordType":"AlarmTrigger", "recordChangeTag":"v4",
                   "fields":{"Alarm":{"value":{"recordName":"Alarm/a"}}}}),
            json!({"recordName":"Attachment/file", "recordType":"Attachment", "recordChangeTag":"v5",
                   "fields":{"Reminder":{"value":{"recordName":"Reminder/r"}}}}),
        ]).await;
        let result = purge_batch_cloudkit(&reqwest::Client::new(), &server.uri(), vec![],
            &["Reminder/r".into()]).await.unwrap();
        assert_eq!(result, ["Reminder/r"]);
        let requests = server.received_requests().await.unwrap();
        assert_eq!(requests.len(), 4);
        let body: Value = serde_json::from_slice(&requests[3].body).unwrap();
        assert_eq!(body["atomic"], true);
        let writes: Vec<_> = body["operations"].as_array().unwrap().iter().map(|op| {
            assert_eq!(op["operationType"], "delete");
            (op["record"]["recordName"].as_str().unwrap(),
             op["record"]["recordChangeTag"].as_str().unwrap())
        }).collect();
        assert_eq!(writes, [("AlarmTrigger/t","v4"), ("Attachment/file","v5"),
                            ("Alarm/a","v2"), ("Reminder/r","v1")]);
    }

    #[tokio::test]
    async fn purge_isolates_conflicts_and_never_deletes_restored_or_unverified_records() {
        let mut live = deleted("Reminder/live");
        live["fields"]["Deleted"]["value"] = json!(0);
        let server = server(vec![
            live, deleted("Reminder/stale"), deleted("Reminder/ok"),
            json!({"recordName":"Reminder/gone","serverErrorCode":"UNKNOWN_ITEM"}),
            json!({"recordName":"Reminder/denied","serverErrorCode":"PERMISSION_FAILURE"}),
        ]).await;
        let requested = ["live","stale","ok","gone","missing","denied"].map(|id| format!("Reminder/{id}"));
        let result = purge_batch_cloudkit(&reqwest::Client::new(), &server.uri(), vec![], &requested)
            .await.unwrap();
        assert_eq!(result, ["Reminder/gone", "Reminder/ok"]);
        for req in server.received_requests().await.unwrap().iter().skip(1) {
            let body: Value = serde_json::from_slice(&req.body).unwrap();
            for op in body["operations"].as_array().unwrap() {
                assert!(matches!(op["record"]["recordName"].as_str(), Some("Reminder/stale" | "Reminder/ok")));
            }
        }
    }
}
