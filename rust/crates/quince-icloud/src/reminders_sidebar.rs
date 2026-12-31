//! Sidebar metadata is account-scoped, like the library. Keep it across delta pulls.
use super::{account_list_order, field, list_order_from, pinned_at, ZoneClient, CONTAINER, ZONE};
use crate::{Error, Result};
use base64::{engine::general_purpose::STANDARD as B64, Engine};
use serde_json::{json, Value};

pub const SIDEBAR: &str = "reminders.sidebar.v1";
const PINNED_HINT_TYPE: i64 = 4;
const PRIMARY_CONTAINER: &str = "PRIMARY-CLOUDKIT";
const HINT_FIELDS: [&str; 2] = [
    "HintDataIncludingRemindersInPrimaryAccountOnlyAsBytes",
    "HintDataExcludingRemindersInLocalAccountAsBytes",
];

pub(super) fn capture(lib: &mut quince_core::Library, records: &[Value], incremental: bool) -> Result<()> {
    let mut data: Value = if incremental {
        lib.state(SIDEBAR)?.and_then(|s| serde_json::from_str(&s).ok())
    } else { None }.unwrap_or_else(||json!({"pins":{}, "grocery":{}}));
    for r in records {
        let Some(id) = field::record_name(r) else { continue };
        let deleted = field::flag(r,"Deleted") || r["deleted"] == true;
        if deleted {
            for key in ["pins","grocery"] {
                if let Some(m) = data[key].as_object_mut() {m.remove(&id);}
            }
            if data.pointer("/pinnedHint/recordName").and_then(Value::as_str) == Some(id.as_str()) {
                if let Some(m) = data.as_object_mut() { m.remove("pinnedHint"); }
            }
            continue;
        }
        match field::record_type(r).as_deref() {
            Some("Account") => {
                let order = account_list_order(r);
                if !order.is_empty() { data["account"] = json!(id); data["order"] = json!(order); }
            }
            Some("List" | "SmartList") => {
                data["pins"][&id] = json!(pinned_at(r).unwrap_or(0));
                if !field::flag(r,"IsGroup") && id.starts_with("List/") {
                    data["grocery"][&id] = json!(field::flag(r,"ShouldCategorizeGroceryItems"));
                }
            }
            Some("ManualSortHint") => {
                let list_type = field::int(r, "ListType");
                let list_id = field::string(r, "ListID").unwrap_or_default();
                if list_type == Some(PINNED_HINT_TYPE) && list_id.is_empty() {
                    let order: Vec<String> = list_order_from(r)
                        .into_iter()
                        .map(|s| s.to_ascii_uppercase())
                        .collect();
                    if !order.is_empty() {
                        data["pinnedHint"] = json!({
                            "recordName": id,
                            "order": order,
                        });
                    }
                }
            }
            _ => {}
        }
    }
    lib.set_state(SIDEBAR,&data.to_string())?;
    Ok(())
}

pub fn needs_pinned_hint(lib: &quince_core::Library) -> bool {
    let Ok(Some(raw)) = lib.state(SIDEBAR) else { return true };
    let Ok(data) = serde_json::from_str::<Value>(&raw) else { return true };
    data.get("pinnedHint").is_none() && data.get("pinnedHintChecked") != Some(&json!(true))
}

pub fn save_pinned_hint(lib: &mut quince_core::Library, record: Option<&Value>) -> Result<()> {
    if let Some(r) = record {
        capture(lib, std::slice::from_ref(r), true)
    } else {
        let mut data: Value = lib
            .state(SIDEBAR)?
            .and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or_else(|| json!({"pins":{}, "grocery":{}}));
        if let Some(m) = data.as_object_mut() {
            m.insert("pinnedHintChecked".into(), json!(true));
        }
        lib.set_state(SIDEBAR, &data.to_string())?;
        Ok(())
    }
}

/// Fetch `ManualSortHint` (`ListType = 4`, empty `ListID`) once when upgrading an existing
/// library whose incremental sync cursor is already past the last reorder on Apple devices.
pub async fn fetch_pinned_hint(
    http: &reqwest::Client,
    root: &str,
    params: Vec<(String, String)>,
) -> Result<Option<Value>> {
    let c = ZoneClient::new(http, root, CONTAINER, params);
    let records = c
        .records_query(ZONE, json!({ "recordType": "ManualSortHint" }))
        .await?;
    Ok(records.into_iter().find(|r| {
        !field::flag(r, "Deleted")
            && r["deleted"] != true
            && field::int(r, "ListType") == Some(PINNED_HINT_TYPE)
            && field::string(r, "ListID").unwrap_or_default().is_empty()
    }))
}

pub async fn order(http:&reqwest::Client,root:&str,params:Vec<(String,String)>,account:&str,ids:&[String])->Result<()> {
    let c=ZoneClient::new(http,root,CONTAINER,params);
    let record=c.lookup_record(ZONE,account).await?.ok_or(Error::Conflict)?;
    let tag=record["recordChangeTag"].as_str().ok_or(Error::Conflict)?;
    let raw=field::string(&record,"ListIDsMergeableOrdering").ok_or(Error::Conflict)?;
    let bytes=B64.decode(raw.trim()).map_err(|_|Error::Conflict)?;
    let next=crate::mergeable::reorder_existing(&bytes,ids).ok_or_else(||Error::Refused("The sidebar changed. Refresh its order and retry.".into()))?;
    if bytes != next {
        c.update_record_exact(ZONE,account,"Account",tag,json!({
            "ListIDsMergeableOrdering":{"type":"BYTES","value":B64.encode(next)},
            "ResolutionTokenMap":super::details::stamp_only(&record,&["listIDsMergeableOrdering"],super::details::apple_now())
        })).await?;
    }
    Ok(())
}

fn rewrite_hint_bytes(raw_b64: &str, wanted: &[String], now_apple_secs: i64) -> Option<(String, bool)> {
    let bytes = B64.decode(raw_b64.trim()).ok()?;
    let mut val: Value = serde_json::from_slice(&bytes).ok()?;
    let obj = val.as_object_mut()?;
    let current: Vec<String> = obj
        .get("topLevelElementIDs")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| v.as_str().map(str::to_ascii_uppercase))
                .collect()
        })
        .unwrap_or_default();
    if current == wanted {
        return Some((raw_b64.to_string(), false));
    }
    let wanted_val = json!(wanted);
    obj.insert("topLevelElementIDs".into(), wanted_val.clone());
    let by_container = obj
        .entry("topLevelElementIDsByContainerID")
        .or_insert_with(|| json!({}));
    if let Some(m) = by_container.as_object_mut() {
        m.insert(PRIMARY_CONTAINER.into(), wanted_val);
    }
    let modified = obj
        .entry("lastModifiedByContainerID")
        .or_insert_with(|| json!({}));
    if let Some(m) = modified.as_object_mut() {
        m.insert(PRIMARY_CONTAINER.into(), json!(now_apple_secs));
    }
    let encoded = serde_json::to_vec(&val).ok()?;
    Some((B64.encode(encoded), true))
}

/// Update Apple's `ManualSortHint` (`ListType = 4`, empty `ListID`) that stores the unified
/// top-tile order across built-in Smart Lists (`Today`, `Scheduled`, `All`, `Flagged`, `Urgent`,
/// `Completed`, `Assigned`) and pinned user lists.
pub async fn pinned_order(
    http: &reqwest::Client,
    root: &str,
    params: Vec<(String, String)>,
    hint_guid: &str,
    ids: &[String],
) -> Result<()> {
    let mut wanted = Vec::with_capacity(ids.len());
    for raw in ids {
        let bare = raw.trim().rsplit('/').next().unwrap_or("").trim().to_ascii_uppercase();
        if !bare.is_empty() && !wanted.contains(&bare) {
            wanted.push(bare);
        }
    }
    if wanted.is_empty() {
        return Ok(());
    }
    let c = ZoneClient::new(http, root, CONTAINER, params);
    let now_apple_secs = super::details::apple_now().round() as i64;
    for _ in 0..3 {
        let record = c.lookup_record(ZONE, hint_guid).await?.ok_or(Error::Conflict)?;
        if field::int(&record, "ListType") != Some(PINNED_HINT_TYPE) {
            return Err(Error::Refused("Unexpected sort hint record type.".into()));
        }
        let tag = record["recordChangeTag"].as_str().ok_or(Error::Conflict)?;
        let mut fields = serde_json::Map::new();
        let mut changed = false;
        for key in HINT_FIELDS {
            if let Some(raw) = field::string(&record, key) {
                let (encoded, dirty) =
                    rewrite_hint_bytes(&raw, &wanted, now_apple_secs).ok_or(Error::Conflict)?;
                if dirty {
                    changed = true;
                    fields.insert(key.into(), json!({ "type": "BYTES", "value": encoded }));
                }
            }
        }
        if !changed {
            return Ok(());
        }
        if field::string(&record, "ETag").is_some() {
            fields.insert(
                "ETag".into(),
                json!({ "type": "STRING", "value": uuid::Uuid::new_v4().to_string().to_ascii_uppercase() }),
            );
        }
        match c
            .update_record_exact(ZONE, hint_guid, "ManualSortHint", tag, Value::Object(fields))
            .await
        {
            Err(Error::Conflict) => continue,
            other => return other.map(|_| ()),
        }
    }
    Err(Error::Conflict)
}

pub async fn group(http:&reqwest::Client,root:&str,params:Vec<(String,String)>,guid:&str,title:Option<&str>)->Result<()> {
    let c=ZoneClient::new(http,root,CONTAINER,params);
    if !guid.starts_with("List/") {return Err(Error::Conflict);}
    let current=c.lookup_record(ZONE,guid).await?;
    match current {
        None => if let Some(name)=title {
            c.create_record_signed(ZONE,guid,"List",json!({
                "IsGroup":{"type":"NUMBER_INT64","value":1},
                "IsLinkedToAccount":{"type":"NUMBER_INT64","value":1},
                "Name":{"type":"STRING","value":name,"isEncrypted":true},
                "Deleted":{"type":"NUMBER_INT64","value":0}
            })).await?;
        },
        Some(r) => {
            if !field::flag(&r,"IsGroup") {return Err(Error::Conflict);}
            let change=match title {
                Some(name)=>json!({"Name":{"type":"STRING","value":name,"isEncrypted":true}}),
                None=>json!({"Deleted":{"type":"NUMBER_INT64","value":1}})
            };
            c.update_record_signed(ZONE,guid,"List",r["recordChangeTag"].as_str(),change).await?;
        }
    }
    Ok(())
}

pub async fn placement(http:&reqwest::Client,root:&str,params:Vec<(String,String)>,guid:&str,parent:Option<&str>,pin:Option<i64>)->Result<()> {
    let c=ZoneClient::new(http,root,CONTAINER,params);
    let kind=if guid.starts_with("SmartList/") {"SmartList"} else {"List"};
    let change=if let Some(at)=pin {
        json!({"PinnedDate":{"type":"TIMESTAMP","value":if at>0 {at} else {-62_135_769_600_000_i64}}})
    } else {
        let reference=parent.map(|id|c.reference_to(ZONE,id)).unwrap_or(Value::Null);
        json!({"ParentList":reference})
    };
    c.update_record_signed(ZONE,guid,kind,None,change).await?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn rewrite_hint_bytes_updates_order_and_preserves_other_fields() {
        let orig = json!({
            "lastModifiedByContainerID": { "PRIMARY-CLOUDKIT": 100 },
            "secondaryLevelElementIDsByTopLevelElementID": { "X": ["Y"] },
            "topLevelElementIDs": ["AAA", "BBB", "CCC"],
            "topLevelElementIDsByContainerID": { "PRIMARY-CLOUDKIT": ["AAA", "BBB", "CCC"] }
        });
        let raw = B64.encode(serde_json::to_vec(&orig).unwrap());
        let (unchanged, dirty_same) =
            rewrite_hint_bytes(&raw, &["AAA".into(), "BBB".into(), "CCC".into()], 200).unwrap();
        assert!(!dirty_same);
        assert_eq!(unchanged, raw);

        let wanted = vec!["CCC".into(), "AAA".into(), "BBB".into()];
        let (next_b64, dirty) = rewrite_hint_bytes(&raw, &wanted, 820274900).unwrap();
        assert!(dirty);
        let decoded: Value = serde_json::from_slice(&B64.decode(next_b64).unwrap()).unwrap();
        assert_eq!(decoded["topLevelElementIDs"], json!(["CCC", "AAA", "BBB"]));
        assert_eq!(
            decoded["topLevelElementIDsByContainerID"]["PRIMARY-CLOUDKIT"],
            json!(["CCC", "AAA", "BBB"])
        );
        assert_eq!(decoded["lastModifiedByContainerID"]["PRIMARY-CLOUDKIT"], 820274900);
        assert_eq!(
            decoded["secondaryLevelElementIDsByTopLevelElementID"],
            json!({ "X": ["Y"] })
        );
    }
}
