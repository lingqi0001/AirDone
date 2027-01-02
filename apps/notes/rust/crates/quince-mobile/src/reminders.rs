//! Reminders on the phone, as on the desktop: read from the phone's own library (instant, and
//! there offline), every change recorded and shown at once and sent behind through the same
//! queue, and each pass from Apple laid under what is still on its way. All of it is
//! `quince_sync::reminders`, the desktop's own code; this file only opens the library and says
//! it in the phone's terms.

use crate::{failed, runtime, Account, EngineError};
use quince_core::reminders::{Reminder, SmartList};
use quince_sync::library_lock::LibraryLock;
use quince_sync::reminders as shared;
use std::sync::Arc;
use tokio::sync::Mutex;

/// No endpoint for the sender in a read-only pass. The pull still uses the original root.
fn upload_root(root: Option<&str>, allow_upload: bool, adp_waiting: bool) -> Option<&str> {
    root.filter(|_| allow_upload && !adp_waiting)
}

#[derive(uniffi::Record)]
pub struct RUrgentStates {
    pub enabled: Vec<String>,
    pub unknown: Vec<String>,
}

/// One pass at a time over Reminders, sending or reading: a pass read just before a send and
/// stored just after would put the old state back with nothing left to lay over it.
static PASS: Mutex<()> = Mutex::const_new(());

// Kotlin cancellation cannot interrupt synchronous UniFFI. Drop the actual future
// and its pass lock when the owner cancels or the network exceeds its budget.
fn bounded_pass<T>(
    cancel: &tokio::sync::Notify,
    seconds: u64,
    work: impl std::future::Future<Output = Result<T, EngineError>>,
) -> Result<T, EngineError> {
    let cancelled = cancel.notified();
    runtime().block_on(async {
        tokio::select! {
            biased;
            _ = cancelled => Err(failed("Reminders sync cancelled")),
            _ = tokio::time::sleep(std::time::Duration::from_secs(seconds)) =>
                Err(failed("iCloud Reminders timed out. Sync again to refresh the results.")),
            result = work => result,
        }
    })
}

/// How many deleted reminders Undo can bring back, the latest first.
const DELETES_KEPT: usize = 20;

/// The reminders deleted here, as they were, with whose library they left, for Undo. In memory
/// only: Undo is for the moment after a delete, as on the iPhone; later, the reminder is in
/// Recently Deleted at Apple.
static DELETED: std::sync::Mutex<Vec<(String, shared::Delete)>> = std::sync::Mutex::new(Vec::new());

/// A reminder list, with how many are still open in it.
#[derive(uniffi::Record)]
pub struct RList {
    pub guid: String,
    pub title: String,
    /// `#rrggbb`, or none for Apple's default.
    pub colour: Option<String>,
    pub open: u32,
    /// Apple's `SortingStyle` (`manual`, `displayDate_asc`, `title_desc`, …).
    pub sorting: Option<String>,
    /// The folder/group this list lives in (`List/<UUID>`), if any.
    pub group_guid: Option<String>,
    /// Apple's `BadgeEmblem` icon name (`shopping1`, `fitness`, `bookmarks1`, …), if set.
    pub emblem: Option<String>,
    /// Whether this list is shared via CloudKit (`cloudkit.share`).
    pub is_shared: bool,
    /// Number of other participants invited/joined, if Apple reported it.
    pub shared_count: Option<u32>,
    /// Whether anyone with the link can access this list.
    pub shared_public: bool,
}

/// A custom smart list saved on iCloud (`SmartList/<UUID>`).
#[derive(uniffi::Record)]
pub struct RSmartList {
    pub guid: String,
    pub kind: String,
    pub title: Option<String>,
    pub colour: Option<String>,
    pub emblem: Option<String>,
    pub sorting: Option<String>,
    pub filter: Option<String>,
}

/// Input for batch-creating lists directly via CloudKit `records/modify`.
#[derive(Debug, Clone, uniffi::Record)]
pub struct RBatchListCreate {
    pub title: String,
    pub colour: Option<String>,
    pub emblem: Option<String>,
    pub is_grocery: bool,
}

/// Input for batch-creating reminders directly via CloudKit `records/modify`.
#[derive(Debug, Clone, uniffi::Record)]
pub struct RBatchCreate {
    pub list_guid: String,
    pub title: String,
    pub notes: Option<String>,
    pub due_at: Option<i64>,
    pub all_day: bool,
    pub flagged: bool,
    pub priority: i64,
    pub completed: bool,
    pub parent_guid: Option<String>,
}

/// Only the list names confirmed by Apple can be removed from the phone.
#[derive(uniffi::Record)]
pub struct RCleanupResult {
    pub confirmed_guids: Vec<String>,
    pub confirmed_reminders: u64,
}

/// A folder/group of reminder lists.
#[derive(uniffi::Record)]
pub struct RGroup {
    pub guid: String,
    pub title: String,
}

/// One reminder.
#[derive(uniffi::Record)]
pub struct RItem {
    pub guid: String,
    pub list_guid: String,
    pub title: String,
    pub notes: Option<String>,
    /// Unix seconds; an all-day one's is its day's midnight on the phone.
    pub due_at: Option<i64>,
    pub all_day: bool,
    pub flagged: bool,
    /// Apple's: 0 none, 1 high, 5 medium, 9 low.
    pub priority: i64,
    pub completed_at: Option<i64>,
    pub parent_guid: Option<String>,
    pub section_guid: Option<String>,
    pub repeats: bool,
    /// Original Apple `CreationDate` in Unix milliseconds, if known.
    pub created_at_ms: Option<i64>,
}

/// One soft-deleted reminder from Apple's Recently Deleted list.
#[derive(uniffi::Record)]
pub struct RDeletedItem {
    pub guid: String,
    pub list_guid: String,
    pub title: String,
    pub notes: Option<String>,
    /// Unix seconds; an all-day one's is its day's midnight on the phone.
    pub due_at: Option<i64>,
    pub all_day: bool,
    pub flagged: bool,
    /// Apple's: 0 none, 1 high, 5 medium, 9 low.
    pub priority: i64,
    pub completed_at: Option<i64>,
    pub parent_guid: Option<String>,
    /// Unix seconds when the reminder was deleted.
    pub deleted_at: i64,
    /// Original Apple `CreationDate` in Unix milliseconds, if known.
    pub created_at_ms: Option<i64>,
}

/// A heading/section inside a reminder list.
#[derive(uniffi::Record)]
pub struct RSection {
    pub guid: String,
    pub list_guid: String,
    pub title: String,
}

/// A reminder's full details (tags, URL, image attachments, section, repeat, early alert,
/// time zone, location alarm, and when-messaging handle).
#[derive(uniffi::Record)]
pub struct RDetail {
    pub guid: String,
    pub tags: Vec<String>,
    pub url: Option<String>,
    pub images: Vec<String>,
    pub section_guid: Option<String>,
    pub early_alert_minutes: Option<i64>,
    pub time_zone: Option<String>,
    pub repeat_frequency: Option<i64>,
    pub repeat_interval: Option<i64>,
    pub repeat_days: Vec<i64>,
    pub repeat_pattern: Option<String>,
    pub repeat_end_at: Option<i64>,
    pub location_title: Option<String>,
    pub location_proximity: Option<String>,
    pub location_kind: Option<String>,
    pub location_event: Option<i64>,
    pub location_lat: Option<f64>,
    pub location_lng: Option<f64>,
    pub messaging_handle: Option<String>,
}

/// Which reminders: a list's, or one of Reminders' own lists.
#[derive(uniffi::Enum)]
pub enum RView {
    List { guid: String, completed: bool },
    Today,
    Scheduled,
    Flagged,
    All,
    Completed,
}

/// How many are in each of Reminders' own lists.
#[derive(uniffi::Record)]
pub struct RCounts {
    pub today: u32,
    pub scheduled: u32,
    pub flagged: u32,
    pub all: u32,
    pub completed: u32,
}

/// An edit: each field given is changed, each left out stays. `clear_notes` and `clear_due`
/// take the notes or the date away.
#[derive(uniffi::Record)]
pub struct REdit {
    pub title: Option<String>,
    pub notes: Option<String>,
    pub clear_notes: bool,
    pub due_at: Option<i64>,
    pub all_day: Option<bool>,
    pub clear_due: bool,
    pub time_zone: Option<String>,
    pub clear_time_zone: bool,
    pub flagged: Option<bool>,
    pub priority: Option<i64>,
    pub list_guid: Option<String>,
    pub parent_guid: Option<String>,
    pub clear_parent: bool,
}

/// What a sync of Reminders came to.
#[derive(uniffi::Record)]
pub struct RSync {
    pub lists: u32,
    /// Open reminders, in all the lists.
    pub reminders: u32,
    /// Changes made here still waiting for Apple (it couldn't be reached).
    pub waiting: u32,
    /// Changes Apple refused, each with its reason, for the person.
    pub refused: Vec<String>,
    /// Advanced Data Protection holds Reminders until the person approves on one of their
    /// devices: nothing was asked of Apple, and nothing is retried before then.
    pub paused: bool,
}

/// An all-day date as Apple keeps it (that day's midnight in UTC) as the phone has it: the same
/// day's midnight in `zone`. Read as a moment, it was the day before west of Greenwich, and
/// rang at half past two in the afternoon in India.
fn day_here(due: i64, zone: &jiff::tz::TimeZone) -> i64 {
    quince_core::calendar::instant_of(due, zone)
}

/// [`day_here`] turned back: any moment of a day in `zone`, as Apple keeps that day. Sent as it
/// was, the phone's midnight put an all-day reminder a day early on every device in India, and
/// closing one's details moved it.
fn day_at_apple(due: i64, zone: &jiff::tz::TimeZone) -> i64 {
    let wall = quince_core::calendar::wall_clock(due, zone);
    wall - wall.rem_euclid(86_400)
}

fn creation_ms_from_raw(raw: Option<&str>) -> Option<i64> {
    let val: serde_json::Value = serde_json::from_str(raw?).ok()?;
    val.pointer("/fields/CreationDate/value")
        .and_then(serde_json::Value::as_i64)
}

fn item(r: Reminder, created_at_ms: Option<i64>) -> RItem {
    let repeats = r.repeats();
    let due_at = if r.all_day {
        let zone = jiff::tz::TimeZone::system();
        r.due_at.map(|at| day_here(at, &zone))
    } else {
        r.due_at
    };
    RItem {
        guid: r.guid,
        list_guid: r.list_guid,
        title: r.title,
        notes: r.notes,
        due_at,
        all_day: r.all_day,
        flagged: r.flagged,
        priority: r.priority,
        completed_at: r.completed_at,
        parent_guid: r.parent_guid,
        section_guid: r.section_guid,
        repeats,
        created_at_ms,
    }
}

fn early_alert_to_minutes(alert: &quince_core::reminders::EarlyAlert) -> i64 {
    let mult = match alert.unit {
        1 => 60,
        2 => 1_440,
        3 => 10_080,
        4 => 43_200,
        _ => 1,
    };
    alert.count.saturating_mul(mult)
}

fn location_meta_from_parts(
    parts: &[quince_core::reminders::ReminderPart],
) -> (Option<f64>, Option<f64>, Option<i64>) {
    for part in parts {
        if part.kind != "AlarmTrigger" {
            continue;
        }
        let Ok(record) = serde_json::from_str::<serde_json::Value>(&part.raw) else {
            continue;
        };
        let kind = record
            .pointer("/fields/Type/value")
            .and_then(serde_json::Value::as_str);
        if kind == Some("Date") {
            continue;
        }
        let lat = record
            .pointer("/fields/Latitude/value")
            .and_then(serde_json::Value::as_f64);
        let lng = record
            .pointer("/fields/Longitude/value")
            .and_then(serde_json::Value::as_f64);
        let event = record
            .pointer("/fields/Event/value")
            .and_then(serde_json::Value::as_i64);
        if lat.is_some() || lng.is_some() || event.is_some() || kind == Some("Vehicle") {
            return (lat, lng, event);
        }
    }
    (None, None, None)
}

fn build_rdetail(l: &quince_core::Library, guid: &str) -> quince_core::Result<RDetail> {
    let d = l.reminder_detail(guid)?;
    let rem = l.reminder(guid)?;
    let deleted = if rem.is_none() {
        l.deleted_reminder(guid)?.map(|x| x.reminder)
    } else {
        None
    };
    let raw = if rem.is_some() {
        l.reminder_raw(guid)?
    } else {
        deleted.as_ref().and_then(|r| r.raw.clone())
    };
    let parts = l.reminder_parts(guid)?;
    let tz = rem
        .as_ref()
        .or(deleted.as_ref())
        .and_then(|r| r.timezone.as_deref());
    let more = quince_icloud::reminders::more::more_from(guid, raw.as_deref(), tz, &parts);
    let (location_lat, location_lng, location_event) = location_meta_from_parts(&parts);
    let early_alert_minutes = d.early_alerts.first().map(early_alert_to_minutes);
    Ok(RDetail {
        guid: d.guid,
        tags: d.tags,
        url: d.url,
        images: d.images,
        section_guid: rem.and_then(|r| r.section_guid).filter(|s| !s.is_empty()),
        early_alert_minutes,
        time_zone: more.time_zone,
        repeat_frequency: more.repeat.as_ref().map(|r| r.frequency),
        repeat_interval: more.repeat.as_ref().map(|r| r.interval),
        repeat_days: more.repeat.as_ref().map(|r| r.days_of_week.clone()).unwrap_or_default(),
        repeat_pattern: quince_icloud::reminders::more::read_pattern(raw.as_deref(), &parts),
        repeat_end_at: more.repeat.as_ref().and_then(|r| r.end_at),
        location_title: more.location.as_ref().and_then(|loc| loc.title.clone()),
        location_proximity: more.location.as_ref().and_then(|loc| loc.proximity.clone()),
        location_kind: more.location.as_ref().map(|loc| loc.kind.clone()),
        location_event,
        location_lat,
        location_lng,
        messaging_handle: more.messaging.and_then(|m| m.handles.into_iter().next()),
    })
}

fn count(n: usize) -> u32 {
    u32::try_from(n).unwrap_or(u32::MAX)
}

fn now() -> i64 {
    jiff::Timestamp::now().as_second()
}

/// The end of today on the phone's clock: where "Today" stops, as Reminders counts it.
fn end_of_today() -> i64 {
    let zone = jiff::tz::TimeZone::system();
    jiff::Timestamp::now()
        .to_zoned(zone)
        .date()
        .tomorrow()
        .ok()
        .and_then(|d| d.to_zoned(jiff::tz::TimeZone::system()).ok())
        .map_or_else(now, |z| z.timestamp().as_second())
}

impl Account {
    /// The signed-in account's library: its own folder, so two accounts' reminders never mix.
    /// Opened once, and again only for another account.
    pub(crate) fn library(&self) -> Result<(Arc<LibraryLock>, String), EngineError> {
        let account = {
            let c = self.client();
            quince_sync::queue::asked_as(&c.service_params())
                .ok_or_else(|| failed("Sign in to iCloud first."))?
        };
        Ok((self.library_for(&account)?, account))
    }

    /// `account`'s library (as the library names accounts), opened once and again only for
    /// another account. A sync passes the account its session asks as, read in the same look
    /// as the rest of what the pass needs (`pass::Apple`), never in a second one.
    pub(crate) fn library_for(&self, account: &str) -> Result<Arc<LibraryLock>, EngineError> {
        let account = account.to_string();
        let mut open = self
            .library
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        if let Some((who, lock)) = open.as_ref() {
            if *who == account {
                return Ok(Arc::clone(lock));
            }
        }
        let dir = self.dir.join("libraries").join(&account);
        std::fs::create_dir_all(&dir).map_err(failed)?;
        let library = quince_core::Library::open(&dir).map_err(failed)?;
        let lock = Arc::new(LibraryLock::new(library, Some(dir)));
        runtime().block_on(async {
            let mut l = lock.lock().await;
            if l.state(quince_sync::queue::ACCOUNT_KEY)
                .map_err(failed)?
                .is_none()
            {
                l.set_state(quince_sync::queue::ACCOUNT_KEY, &account)
                    .map_err(failed)?;
            }
            // Keep one stable CRDT writer UUID per installation/account across restarts.
            let writer_id = match l
                .state("documents.writer")
                .map_err(failed)?
                .and_then(|s| uuid::Uuid::parse_str(s.trim()).ok())
            {
                Some(existing) => existing,
                None => {
                    let fresh = uuid::Uuid::new_v4();
                    l.set_state("documents.writer", &fresh.to_string().to_uppercase())
                        .map_err(failed)?;
                    fresh
                }
            };
            quince_icloud::topotext::set_writer(*writer_id.as_bytes());
            Ok::<_, EngineError>(())
        })?;
        *open = Some((account, Arc::clone(&lock)));
        Ok(lock)
    }

    fn with_library<T>(
        &self,
        f: impl FnOnce(&mut quince_core::Library) -> quince_core::Result<T>,
    ) -> Result<T, EngineError> {
        let (lock, _) = self.library()?;
        runtime().block_on(async {
            let mut l = lock.lock().await;
            f(&mut l).map_err(failed)
        })
    }

    fn stored(l: &quince_core::Library, guid: &str) -> quince_core::Result<Reminder> {
        l.reminder(guid)?.ok_or_else(|| {
            quince_core::Error::Io(std::io::Error::other(
                "This reminder isn't here any more: it was deleted, here or on another device.",
            ))
        })
    }
}

#[uniffi::export]
impl Account {
    /// Changes made on the phone not yet at Apple, said before signing out so nothing unsent goes
    /// without the person knowing: every one waiting or refused in the engine's queue, except
    /// Contacts' and Calendar's still waiting — their rows are still marked changed in Android's
    /// providers, and the app counts those itself (counted here too, each would be said twice).
    pub fn unsent_changes(&self) -> Result<u32, EngineError> {
        use quince_sync::{calendar::CALENDAR, contacts::CONTACTS};
        self.with_library(|l| {
            let in_rows = l.outbox_pending(CONTACTS)?.len() + l.outbox_pending(CALENDAR)?.len();
            Ok(l.outbox_count()?.saturating_sub(in_rows))
        })
        .map(|n| u32::try_from(n).unwrap_or(u32::MAX))
    }

    /// The reminder lists, in Apple's order, with how many are open in each.
    pub fn reminder_lists(&self) -> Result<Vec<RList>, EngineError> {
        self.with_library(|l| {
            let open = l.reminder_counts(end_of_today())?.lists;
            let mut out = Vec::new();
            for list in l.reminder_lists()?.into_iter().filter(|list| list.enabled) {
                let sharing = l.sharing(quince_core::sharing::Place::ReminderList, &list.guid)?;
                let (is_shared, shared_count, shared_public) = match sharing {
                    Some(quince_core::sharing::Sharing::People { count }) => (true, count, false),
                    Some(quince_core::sharing::Sharing::Public) => (true, None, true),
                    _ => (false, None, false),
                };
                out.push(RList {
                    open: count(
                        open.iter()
                            .find(|(g, _)| *g == list.guid)
                            .map_or(0, |(_, n)| *n),
                    ),
                    is_shared,
                    shared_count,
                    shared_public,
                    guid: list.guid,
                    title: list.title,
                    colour: list.colour,
                    sorting: list.sorting,
                    group_guid: list.group_guid,
                    emblem: list.emblem,
                });
            }
            Ok(out)
        })
    }

    /// How many are in Today, Scheduled, Flagged, All and Completed.
    pub fn reminder_counts(&self) -> Result<RCounts, EngineError> {
        self.with_library(|l| {
            let c = l.reminder_counts(end_of_today())?;
            Ok(RCounts {
                today: count(c.today),
                scheduled: count(c.scheduled),
                flagged: count(c.flagged),
                all: count(c.all),
                completed: count(c.completed),
            })
        })
    }

    /// One reminder's full details from the local library.
    pub fn reminder_detail(&self, guid: String) -> Result<RDetail, EngineError> {
        self.with_library(|l| build_rdetail(l, &guid))
    }

    /// Full details (tags, URL, image attachments, section, repeat, early alert, timezone,
    /// location alarm, when-messaging) for every reminder that carries any of them.
    pub fn reminder_details_all(&self) -> Result<Vec<RDetail>, EngineError> {
        self.with_library(|l| {
            let guids = l.reminder_extra_guids()?;
            let mut out = Vec::with_capacity(guids.len());
            for g in guids {
                let d = build_rdetail(l, &g)?;
                if !d.tags.is_empty()
                    || d.url.is_some()
                    || !d.images.is_empty()
                    || d.section_guid.is_some()
                    || d.early_alert_minutes.is_some()
                    || d.time_zone.is_some()
                    || d.repeat_frequency.is_some()
                    || d.location_title.is_some()
                    || d.location_kind.is_some()
                    || d.location_lat.is_some()
                    || d.messaging_handle.is_some()
                {
                    out.push(d);
                }
            }
            Ok(out)
        })
    }

    /// Sections inside a reminder list, in Apple's order.
    pub fn reminder_sections(&self, list_guid: String) -> Result<Vec<RSection>, EngineError> {
        self.with_library(|l| {
            Ok(l.reminder_sections(&list_guid)?
                .into_iter()
                .map(|s| RSection {
                    guid: s.guid,
                    list_guid: s.list_guid,
                    title: s.title,
                })
                .collect())
        })
    }

    /// Create a section in a list at Apple and re-read.
    pub fn reminder_section_create(
        &self,
        list_guid: String,
        title: String,
    ) -> Result<RSection, EngineError> {
        let (http, root, params) = self.reminders_context()?;
        let made = bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::create_section_cloudkit(
                &http, &root, params, &list_guid, &title,
            )
            .await
            .map_err(failed)
        })?;
        let _ = self.reminders_reread();
        Ok(RSection {
            guid: made.guid,
            list_guid: made.list_guid,
            title: made.title,
        })
    }

    /// Rename a section at Apple and re-read.
    pub fn reminder_section_rename(
        &self,
        section_guid: String,
        title: String,
    ) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::rename_section_cloudkit(
                &http,
                &root,
                params,
                &section_guid,
                &title,
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Delete a section (and its reminders, as Apple does) at Apple and re-read.
    pub fn reminder_section_delete(
        &self,
        list_guid: String,
        section_guid: String,
    ) -> Result<(), EngineError> {
        let known = self
            .with_library(|l| l.reminder_guids_in_section(&section_guid))
            .unwrap_or_default();
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::delete_section_cloudkit(
                &http,
                &root,
                params,
                &list_guid,
                &section_guid,
                &known,
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Move a reminder into a section of its list (or out of every section with `None`).
    pub fn reminder_section_move(
        &self,
        list_guid: String,
        reminder_guid: String,
        section_guid: Option<String>,
    ) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::move_to_section_cloudkit(
                &http,
                &root,
                params,
                &list_guid,
                &reminder_guid,
                section_guid.as_deref(),
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Reorder a list's sections at Apple and re-read.
    pub fn reminder_sections_order(
        &self,
        list_guid: String,
        section_guids: Vec<String>,
    ) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::order_sections_cloudkit(
                &http,
                &root,
                params,
                &list_guid,
                &section_guids,
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Download a reminder image attachment (`Attachment/<UUID>`) to `path` once.
    /// Returns `true` if the file is available at `path`, `false` if Apple has no such file.
    pub fn reminder_attachment_file(
        &self,
        attachment_guid: String,
        path: String,
    ) -> Result<bool, EngineError> {
        let target = std::path::PathBuf::from(&path);
        if target.exists() {
            return Ok(true);
        }
        let (http, root, params) = self.reminders_context()?;
        let Some(bytes) = bounded_pass(&self.reminders_cancel, 15, async {
            quince_icloud::reminders::more::attachment_file(&http, &root, params, &attachment_guid)
                .await
                .map_err(failed)
        })?
        else {
            return Ok(false);
        };
        if let Some(parent) = target.parent() {
            std::fs::create_dir_all(parent).map_err(failed)?;
        }
        let partial = target.with_extension("part");
        std::fs::write(&partial, &bytes).map_err(failed)?;
        std::fs::rename(&partial, &target).map_err(failed)?;
        Ok(true)
    }

    /// Add a tag (`#` optional) to a reminder at Apple and re-read.
    pub fn reminder_tag_add(&self, guid: String, name: String) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::add_tag_cloudkit(&http, &root, params, &guid, &name)
                .await
                .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Remove a tag (`#` optional) from a reminder at Apple and re-read.
    pub fn reminder_tag_remove(&self, guid: String, name: String) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::remove_tag_cloudkit(
                &http, &root, params, &guid, &name,
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Folder/group records, in Apple's order.
    pub fn reminder_groups(&self) -> Result<Vec<RGroup>, EngineError> {
        self.with_library(|l| {
            Ok(l.reminder_groups()?
                .into_iter()
                .map(|g| RGroup {
                    guid: g.guid,
                    title: g.title,
                })
                .collect())
        })
    }

    /// Set a list's Apple icon (`BadgeEmblem`, e.g. `shopping1`, `bookmarks1`, `fitness`, or `None` for default).
    pub fn reminder_list_emblem(
        &self,
        list_guid: String,
        emblem: Option<String>,
    ) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::set_list_emblem_cloudkit(
                &http,
                &root,
                params,
                &list_guid,
                emblem.as_deref(),
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Mark a list as a Groceries list (`ShouldCategorizeGroceryItems` = 1) or standard list (0).
    pub fn reminder_list_grocery(
        &self,
        list_guid: String,
        is_grocery: bool,
    ) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::set_list_grocery_cloudkit(
                &http, &root, params, &list_guid, is_grocery,
            )
            .await
            .map_err(failed)
        })
    }

    /// Set or clear a reminder's repeat rule (`RecurrenceRule` record) at Apple and re-read.
    pub fn reminder_repeat_set(
        &self,
        guid: String,
        frequency: Option<i64>,
        interval: i64,
        end_at: Option<i64>,
        days: Vec<i64>,
        pattern: Option<String>,
    ) -> Result<(), EngineError> {
        let stored = self.with_library(|l| Self::stored(l, &guid))?;
        let repeat = frequency.map(|f| quince_icloud::reminders::Repeat {
            frequency: f,
            interval: interval.max(1),
        });
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::set_repeat_pattern_cloudkit(
                &http,
                &root,
                params,
                &stored,
                repeat,
                end_at,
                &days,
                pattern.as_deref(),
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// All smart lists stored in the library (custom ones have `kind == "custom"`).
    pub fn reminder_smart_lists(&self) -> Result<Vec<RSmartList>, EngineError> {
        self.with_library(|l| {
            Ok(l.reminder_smart_lists()?
                .into_iter()
                .map(|s| RSmartList {
                    guid: s.guid,
                    kind: s.kind,
                    title: s.title,
                    colour: s.colour,
                    emblem: s.emblem,
                    sorting: s.sorting,
                    filter: s.filter,
                })
                .collect())
        })
    }

    /// Create or update a custom smart list (`SmartList/<UUID>`) at Apple and re-read.
    pub fn reminder_smart_list_save(
        &self,
        guid: Option<String>,
        title: String,
        filter_json: String,
        colour: Option<String>,
        emblem: Option<String>,
        sorting: Option<String>,
    ) -> Result<String, EngineError> {
        let target = guid.unwrap_or_else(quince_icloud::reminders::details::new_smart_list_name);
        let save = quince_icloud::reminders::details::SmartListSave {
            title,
            filter: filter_json,
            colour,
            emblem,
            sorting,
        };
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::save_smart_list_cloudkit(
                &http, &root, params, &target, &save,
            )
            .await
            .map_err(failed)
        })?;
        let _ = self.reminders_reread();
        Ok(target)
    }

    /// Delete a custom smart list at Apple and re-read.
    pub fn reminder_smart_list_delete(&self, guid: String) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::delete_smart_list_cloudkit(
                &http, &root, params, &guid,
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Set or clear a reminder's early alert (in minutes before due date) at Apple and re-read.
    pub fn reminder_early_alert_set(
        &self,
        guid: String,
        minutes: Option<i64>,
    ) -> Result<(), EngineError> {
        let alert = minutes.and_then(|m| {
            if m <= 0 {
                None
            } else if m % 43_200 == 0 {
                Some((m / 43_200, 4)) // months
            } else if m % 10_080 == 0 {
                Some((m / 10_080, 3)) // weeks
            } else if m % 1_440 == 0 {
                Some((m / 1_440, 2)) // days
            } else if m % 60 == 0 {
                Some((m / 60, 1)) // hours
            } else {
                Some((m, 0)) // minutes
            }
        });
        let account = self
            .with_library(|l| l.early_alert_account())
            .ok()
            .flatten();
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::set_early_alert_cloudkit(
                &http,
                &root,
                params,
                &guid,
                alert,
                account.as_deref(),
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// A missing response or an asset still in backoff is not an explicit "off".
    pub fn reminder_urgent_states(&self) -> Result<RUrgentStates, EngineError> {
        let candidates: Vec<(String, String)> = self.with_library(|l| {
            let open = l.reminders_smart(SmartList::All, end_of_today())?;
            let mut out = Vec::new();
            for r in open {
                if let Some(raw) = l.reminder_raw(&r.guid)? {
                    if raw.contains("UrgentPresentationAlarmsAsData") {
                        out.push((r.guid, raw));
                    }
                }
            }
            Ok(out)
        })?;
        let mut urgent = Vec::new();
        let mut to_fetch = Vec::new();
        for (guid, raw) in candidates {
            match quince_icloud::reminders::more::urgent_known(Some(&raw)) {
                Some(true) => urgent.push(guid),
                Some(false) => {}
                None => to_fetch.push((guid, raw)),
            }
        }
        let mut unknown = Vec::new();
        if !to_fetch.is_empty() {
            let mut resolved = std::collections::HashMap::new();
            if let Ok((http, root, params)) = self.reminders_context() {
                // On timeout retain the answers obtained before the deadline.
                let _ = bounded_pass(&self.reminders_cancel, 30, async {
                    for (guid, raw) in &to_fetch {
                        if quince_icloud::reminders::more::urgent_failed_lately(guid, raw) {
                            continue;
                        }
                        if let Some(on) = quince_icloud::reminders::more::urgent_for(
                            &http, &root, params.clone(), guid, raw,
                        ).await {
                            resolved.insert(guid.clone(), on);
                        }
                    }
                    Ok(())
                });
            }
            for (guid, _) in to_fetch {
                match resolved.get(&guid) {
                    Some(true) => urgent.push(guid),
                    Some(false) => {}
                    None => unknown.push(guid),
                }
            }
        }
        Ok(RUrgentStates { enabled: urgent, unknown })
    }

    /// Set or clear a Location/Vehicle alarm on a reminder at Apple and re-read.
    /// `mode`: `"location"`, `"vehicle_in"`, `"vehicle_out"`, or `None` to clear.
    pub fn reminder_place_set(
        &self,
        guid: String,
        mode: Option<String>,
        title: Option<String>,
        leaving: bool,
        latitude: Option<f64>,
        longitude: Option<f64>,
    ) -> Result<(), EngineError> {
        let place = match mode.as_deref() {
            None | Some("") => None,
            Some("vehicle_in") => Some(quince_icloud::reminders::PlaceWrite::Vehicle { event: 1 }),
            Some("vehicle_out") => Some(quince_icloud::reminders::PlaceWrite::Vehicle { event: 2 }),
            Some("location") => {
                let (Some(lat), Some(lng)) = (latitude, longitude) else {
                    return Err(failed("Location needs latitude and longitude."));
                };
                Some(quince_icloud::reminders::PlaceWrite::Location {
                    title: title.unwrap_or_default(),
                    proximity: if leaving { 2 } else { 1 },
                    latitude: lat,
                    longitude: lng,
                    radius: 100.0,
                })
            }
            Some(other) => return Err(failed(format!("Unknown place mode: {other}"))),
        };
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::set_place_alarm_cloudkit(&http, &root, params, &guid, place)
                .await
                .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Set or clear a reminder's When Messaging contact handle at Apple and re-read.
    pub fn reminder_messaging_set(
        &self,
        guid: String,
        handle: Option<String>,
    ) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::set_messaging_cloudkit(
                &http,
                &root,
                params,
                &guid,
                handle.as_deref(),
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Upload a local image file as an iCloud `Attachment` (`Type = "Image"`) and attach it
    /// to `guid`. Returns the new `Attachment/<UUID>` guid.
    pub fn reminder_image_upload(
        &self,
        guid: String,
        path: String,
        file_name: String,
        uti: String,
        width: i64,
        height: i64,
    ) -> Result<String, EngineError> {
        let bytes = std::fs::read(&path).map_err(failed)?;
        let (http, root, params) = self.reminders_context()?;
        let att_guid = bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::add_image_attachment_cloudkit(
                &http, &root, params, &guid, &file_name, &uti, width, height, bytes,
            )
            .await
            .map_err(failed)
        })?;
        let _ = self.reminders_reread();
        Ok(att_guid)
    }

    /// Inspect field names and types (no values) of any CloudKit record in the Reminders zone.
    pub fn reminder_inspect_schema(&self, record_name: String) -> Result<String, EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 30, async {
            quince_icloud::reminders::inspect_record_schema_cloudkit(
                &http,
                &root,
                params,
                &record_name,
            )
            .await
            .map_err(failed)
        })
    }

    /// Set or clear a reminder's URL attachment at Apple and re-read.
    pub fn reminder_url_set(&self, guid: String, url: Option<String>) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::set_url_cloudkit(
                &http,
                &root,
                params,
                &guid,
                url.as_deref(),
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// The reminders a list or one of Reminders' own lists shows.
    pub fn reminders(&self, view: RView) -> Result<Vec<RItem>, EngineError> {
        self.with_library(|l| {
            let found = match view {
                RView::List { guid, completed } => l.reminders_in(&guid, completed)?,
                RView::Today => l.reminders_smart(SmartList::Today, end_of_today())?,
                RView::Scheduled => l.reminders_smart(SmartList::Scheduled, end_of_today())?,
                RView::Flagged => l.reminders_smart(SmartList::Flagged, end_of_today())?,
                RView::All => l.reminders_smart(SmartList::All, end_of_today())?,
                RView::Completed => l.reminders_smart(SmartList::Completed, end_of_today())?,
            };
            let created = l.reminders_created_ms()?;
            Ok(found
                .into_iter()
                .map(|r| {
                    let ms = created.get(&r.guid).copied();
                    item(r, ms)
                })
                .collect())
        })
    }

    /// The reminders due from `from` up to `to` (Unix seconds), done ones among them: what the
    /// phone sets alerts for, and what Calendar draws.
    pub fn reminders_due_between(&self, from: i64, to: i64) -> Result<Vec<RItem>, EngineError> {
        self.with_library(|l| {
            let created = l.reminders_created_ms()?;
            Ok(l.reminders_due_between(from, to)?
                .into_iter()
                .map(|r| {
                    let ms = created.get(&r.guid).copied();
                    item(r, ms)
                })
                .collect())
        })
    }

    /// A reminder made here: in the list at once, sent behind ([`Self::reminders_sync`]).
    pub fn reminder_create(
        &self,
        list_guid: String,
        title: String,
        due_at: Option<i64>,
        all_day: bool,
    ) -> Result<String, EngineError> {
        let due_at = if all_day {
            due_at.map(|at| day_at_apple(at, &jiff::tz::TimeZone::system()))
        } else {
            due_at
        };
        self.with_library(|l| {
            shared::record_reminder_create(
                l,
                &shared::Create {
                    list_guid,
                    title,
                    due_at,
                    all_day: due_at.map(|_| all_day),
                    flagged: None,
                },
            )
        })
    }

    /// Append newly created bare reminder IDs to a list's `ReminderIDs` once.
    pub fn reminder_list_append_ids(
        &self,
        list_guid: String,
        new_ids: Vec<String>,
    ) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::append_list_reminder_ids_cloudkit(
                &http, &root, params, &list_guid, &new_ids,
            )
            .await
            .map_err(failed)
        })
    }

    /// Batch-create reminders directly via CloudKit `records/modify` (100 ops per HTTP request),
    /// returning created `Reminder/<UUID>` guids (empty string for any entry that failed).
    pub fn reminder_create_batch(
        &self,
        items: Vec<RBatchCreate>,
        update_order: bool,
    ) -> Result<Vec<String>, EngineError> {
        let (http, root, params) = self.reminders_context()?;
        let converted: Vec<quince_icloud::reminders::BatchReminderCreate> = items
            .into_iter()
            .map(|i| {
                let due_at = if i.all_day {
                    i.due_at.map(|at| day_at_apple(at, &jiff::tz::TimeZone::system()))
                } else {
                    i.due_at
                };
                quince_icloud::reminders::BatchReminderCreate {
                    list_guid: i.list_guid,
                    title: i.title,
                    notes: i.notes,
                    due_at,
                    all_day: i.all_day,
                    flagged: i.flagged,
                    priority: i.priority,
                    completed: i.completed,
                    parent_guid: i.parent_guid,
                }
            })
            .collect();
        bounded_pass(&self.reminders_cancel, 90, async {
            quince_icloud::reminders::create_reminders_batch_cloudkit(
                &http,
                &root,
                params,
                &converted,
                update_order,
            )
            .await
            .map_err(failed)
        })
    }

    /// A reminder changed here: shown at once, sent behind.
    pub fn reminder_edit(&self, guid: String, edit: REdit) -> Result<(), EngineError> {
        let mut apple = quince_icloud::reminders::ReminderEdit {
            title: edit.title,
            notes: if edit.clear_notes {
                Some(None)
            } else {
                edit.notes.map(Some)
            },
            due_at: if edit.clear_due {
                Some(None)
            } else {
                edit.due_at.map(Some)
            },
            all_day: edit.all_day,
            time_zone: if edit.clear_time_zone {
                Some(None)
            } else {
                edit.time_zone
                    .map(|z| z.trim().to_string())
                    .filter(|z| !z.is_empty())
                    .map(Some)
            },
            flagged: edit.flagged,
            priority: edit.priority,
            list_guid: edit.list_guid,
            parent_guid: if edit.clear_parent {
                Some(None)
            } else {
                edit.parent_guid.map(Some)
            },
            ..Default::default()
        };
        self.with_library(|l| {
            let r = Self::stored(l, &guid)?;
            if apple.all_day.unwrap_or(r.all_day) {
                let zone = jiff::tz::TimeZone::system();
                apple.due_at = apple.due_at.map(|d| d.map(|at| day_at_apple(at, &zone)));
            }
            shared::record_reminder_edit(l, &r, &apple)
        })
    }

    /// Ticked or unticked here. A repeating one ticked moves on to its next date.
    pub fn reminder_tick(&self, guid: String, done: bool) -> Result<(), EngineError> {
        self.with_library(|l| {
            let r = Self::stored(l, &guid)?;
            shared::record_reminder_tick(l, &r, done, now())
        })
    }

    /// Deleted here, with its subtasks; kept as it was for a moment, for Undo
    /// ([`Self::reminder_undelete`]).
    pub fn reminder_delete(&self, guid: String) -> Result<(), EngineError> {
        let (lock, account) = self.library()?;
        let gone = runtime().block_on(async {
            let mut l = lock.lock().await;
            let r = Self::stored(&l, &guid).map_err(failed)?;
            shared::record_reminder_delete_kept(&mut l, &r).map_err(failed)
        })?;
        let mut kept = DELETED
            .lock()
            .unwrap_or_else(std::sync::PoisonError::into_inner);
        kept.retain(|(_, d)| d.reminder.guid != guid);
        kept.push((account, gone));
        let over = kept.len().saturating_sub(DELETES_KEPT);
        kept.drain(..over);
        Ok(())
    }

    /// Undo a delete made here: the reminder back in its list at once, its subtasks with it,
    /// as they were. Not sent yet, the delete is taken off the queue and Apple never hears of
    /// it; sent, a restore follows it to Apple. Only a delete of this account's, made in this
    /// run of the app.
    pub fn reminder_undelete(&self, guid: String) -> Result<(), EngineError> {
        let (lock, account) = self.library()?;
        let deleted = {
            let mut kept = DELETED
                .lock()
                .unwrap_or_else(std::sync::PoisonError::into_inner);
            let at = kept
                .iter()
                .rposition(|(who, d)| *who == account && d.reminder.guid == guid)
                .ok_or_else(|| failed("That reminder can’t be brought back from here any more."))?;
            kept.remove(at).1
        };
        runtime().block_on(async {
            let mut l = lock.lock().await;
            shared::record_reminder_restore(&mut l, &deleted).map_err(failed)
        })
    }

    /// Soft-deleted reminders synced from Apple's Recently Deleted list (within 30 days).
    pub fn reminders_recently_deleted(&self) -> Result<Vec<RDeletedItem>, EngineError> {
        let (lock, _) = self.library()?;
        let rows = runtime().block_on(async {
            let l = lock.lock().await;
            l.deleted_reminders().map_err(failed)
        })?;
        let zone = jiff::tz::TimeZone::system();
        Ok(rows
            .into_iter()
            .map(|d| {
                let r = d.reminder;
                let due_at = r
                    .due_at
                    .map(|at| if r.all_day { day_here(at, &zone) } else { at });
                let created_at_ms = creation_ms_from_raw(r.raw.as_deref());
                RDeletedItem {
                    guid: r.guid,
                    list_guid: r.list_guid,
                    title: r.title,
                    notes: r.notes,
                    due_at,
                    all_day: r.all_day,
                    flagged: r.flagged,
                    priority: r.priority,
                    completed_at: r.completed_at,
                    parent_guid: r.parent_guid,
                    deleted_at: d.deleted_at,
                    created_at_ms,
                }
            })
            .collect())
    }

    /// Recover a soft-deleted reminder from iCloud's Recently Deleted list (`Deleted = 0`),
    /// optionally placing it in `target_list_guid`.
    pub fn reminder_recover(
        &self,
        guid: String,
        target_list_guid: Option<String>,
    ) -> Result<(), EngineError> {
        let (lock, _) = self.library()?;
        let stored = runtime().block_on(async {
            let l = lock.lock().await;
            l.deleted_reminder(&guid).map_err(failed)
        })?;
        let original_list_guid = stored
            .as_ref()
            .map(|d| d.reminder.list_guid.clone())
            .filter(|s| !s.is_empty());
        let (http, root, params) = self.reminders_context()?;
        runtime().block_on(async {
            let _pass = PASS.lock().await;
            quince_icloud::reminders::restore_to_list_cloudkit(
                &http,
                &root,
                params,
                &guid,
                original_list_guid.as_deref(),
                target_list_guid.as_deref(),
            )
            .await
            .map_err(failed)?;
            let mut l = lock.lock().await;
            l.forget_deleted_reminders(std::slice::from_ref(&guid))
                .map_err(failed)?;
            if let Some(mut deleted) = stored {
                let chosen = target_list_guid
                    .as_deref()
                    .filter(|s| !s.is_empty())
                    .unwrap_or(&deleted.reminder.list_guid)
                    .to_string();
                if !chosen.is_empty() {
                    let list_exists = l
                        .reminder_lists()
                        .map_err(failed)?
                        .iter()
                        .any(|list| list.guid == chosen);
                    if list_exists {
                        deleted.reminder.list_guid = chosen;
                        let _ = l.put_reminder_local(&deleted.reminder);
                    }
                }
            }
            Ok(())
        })
    }

    /// Remove only the records whose permanent deletion Apple confirmed.
    pub fn reminder_purge_batch(&self, guids: Vec<String>) -> Result<Vec<String>, EngineError> {
        let apple = self.apple("reminders")?;
        let root = apple.cloudkit.as_deref().ok_or_else(|| failed("Reminders unavailable"))?;
        let library = self.library_of(&apple)?;
        bounded_pass(&self.reminders_cancel, 90, async {
            let _pass = PASS.lock().await;
            let confirmed = quince_icloud::reminders::purge_batch_cloudkit(
                &apple.http, root, apple.params, &guids,
            ).await.map_err(failed)?;
            let mut l = library.lock().await;
            l.forget_deleted_reminders(&confirmed).map_err(failed)?;
            l.forget_reminders(&confirmed, &[]).map_err(failed)?;
            Ok(confirmed)
        })
    }

    /// A new list, called `title`, made at Apple and read back, as the desktop makes one.
    pub fn reminder_list_create(&self, title: String) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::create_list_cloudkit(&http, &root, params, &title)
                .await
                .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Batch-create lists directly via CloudKit `records/modify` (100 ops per HTTP POST),
    /// returning created `List/<UUID>` guids (empty string for any entry that failed).
    pub fn reminder_list_create_batch(
        &self,
        items: Vec<RBatchListCreate>,
    ) -> Result<Vec<String>, EngineError> {
        let (http, root, params) = self.reminders_context()?;
        let converted: Vec<quince_icloud::reminders::BatchListCreate> = items
            .into_iter()
            .map(|i| quince_icloud::reminders::BatchListCreate {
                title: i.title,
                colour: i.colour,
                emblem: i.emblem,
                is_grocery: i.is_grocery,
            })
            .collect();
        bounded_pass(&self.reminders_cancel, 90, async {
            quince_icloud::reminders::create_lists_batch_cloudkit(&http, &root, params, &converted)
                .await
                .map_err(failed)
        })
    }

    /// Create a list with colour, emblem, and grocery flag in one CloudKit write and return its
    /// `List/<UUID>` guid without doing a full account re-read (for fast batch promotion).
    pub fn reminder_list_create_fast(
        &self,
        title: String,
        colour: Option<String>,
        emblem: Option<String>,
        is_grocery: bool,
    ) -> Result<String, EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::create_list_with_meta_cloudkit(
                &http,
                &root,
                params,
                &title,
                colour.as_deref(),
                emblem.as_deref(),
                is_grocery,
            )
            .await
            .map_err(failed)
        })
    }

    /// A list renamed at Apple and read back.
    pub fn reminder_list_rename(&self, guid: String, title: String) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::rename_list_cloudkit(&http, &root, params, &guid, &title)
                .await
                .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// A list's colour, by Apple's name for it (red, orange, yellow, green, lightBlue, blue,
    /// indigo, pink, purple, brown, gray, rose), set at Apple and read back.
    pub fn reminder_list_colour(&self, guid: String, colour: String) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::set_list_colour_cloudkit(
                &http, &root, params, &guid, &colour,
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Set a list's Sort By (`manual`, `displayDate_asc`, `priority_desc`, …) at Apple and re-read.
    pub fn reminder_list_sort(&self, list_guid: String, sorting: String) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::set_list_sorting_cloudkit(
                &http, &root, params, &list_guid, &sorting,
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Set a list's manual reminder order (`ReminderIDs`) at Apple in one write and re-read.
    pub fn reminder_list_order(
        &self,
        list_guid: String,
        ordered_reminder_guids: Vec<String>,
    ) -> Result<(), EngineError> {
        let (http, root, params) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::set_list_order_cloudkit(
                &http,
                &root,
                params,
                &list_guid,
                &ordered_reminder_guids,
            )
            .await
            .map_err(failed)
        })?;
        self.reminders_reread()
    }

    /// Cancel only operations already running. No permit is left for the next pass.
    pub fn cancel_reminders_pass(&self) {
        self.reminders_cancel.notify_waiters();
    }

    /// Batch soft-delete lists and their live reminders at Apple (`Deleted = 1`, recoverable in
    /// Recently Deleted). Already absent records count as confirmed.
    pub fn reminder_list_delete_batch(
        &self,
        list_guids: Vec<String>,
    ) -> Result<RCleanupResult, EngineError> {
        let apple = self.apple("reminders")?;
        let root = apple.cloudkit.as_deref().ok_or_else(|| failed("Reminders unavailable"))?;
        let library = self.library_of(&apple)?;
        bounded_pass(&self.reminders_cancel, 90, async {
            let _pass = PASS.lock().await;
            let (known, since) = {
                let l = library.lock().await;
                let mut known = Vec::new();
                for guid in &list_guids {
                    known.extend(l.reminder_guids_in(guid).map_err(failed)?
                        .into_iter().map(|id| (id, guid.clone())));
                }
                (known, l.sync_token(shared::REMINDERS).map_err(failed)?)
            };
            let (confirmed_guids, confirmed_reminders) =
                quince_icloud::reminders::delete_lists_batch_cloudkit(
                    &apple.http, root, apple.params, &list_guids, &known, since.as_deref(),
                ).await.map_err(failed)?;
            library.lock().await.forget_reminders(&[], &confirmed_guids).map_err(failed)?;
            Ok(RCleanupResult { confirmed_guids, confirmed_reminders })
        })
    }

    /// A list deleted, its reminders with it: gone here at once, deleted at Apple by the next
    /// sync, as the desktop does it.
    pub fn reminder_list_delete(&self, guid: String) -> Result<(), EngineError> {
        self.with_library(|l| shared::record_list_delete(l, &guid))
    }

    /// Only a writable pass may drain the outbox. Read-only refreshes still replay
    /// outstanding changes locally over the downloaded records.
    pub fn reminders_sync(&self, allow_upload: bool) -> Result<RSync, EngineError> {
        // The session and whose library it is, read in one look: an account switched between
        // two looks once stored one account's reminders in the other's library.
        let apple = self.apple("reminders")?;
        let lock = self.library_of(&apple)?;
        bounded_pass(&self.reminders_cancel, 90, async {
            let waits = apple.waiting.contains(&shared::REMINDERS);
            // Held by Advanced Data Protection: nothing is sent (Apple would only refuse it, and
            // the queue would try again and again); it waits, kept, for the approval.
            let report = match upload_root(apple.cloudkit.as_deref(), allow_upload, waits) {
                Some(root) => {
                    quince_sync::queue::drain_as(
                        &lock,
                        shared::REMINDERS,
                        &PASS,
                        &apple.account,
                        |p| shared::send(&lock, &apple.http, root, apple.params.clone(), p),
                    )
                    .await
                }
                _ => quince_sync::queue::Report {
                    outcome: quince_sync::queue::Outcome::Later,
                    sent: false,
                    refused: Vec::new(),
                },
            };
            // Whose library, a whole walk once a day, a panic kept to it: the desktop's pass.
            let pass = self
                .pass(quince_sync::pass::REMINDERS, &apple, &lock, &PASS)
                .await;
            let paused =
                crate::pass::settled(&pass, "Apple hasn't offered Reminders for this account.")?;
            if !paused {
                if let Some(root) = apple.cloudkit.as_deref() {
                    let missing_hint = {
                        let l = lock.lock().await;
                        quince_icloud::reminders::sidebar::needs_pinned_hint(&l)
                    };
                    if missing_hint {
                        if let Ok(found) = quince_icloud::reminders::sidebar::fetch_pinned_hint(
                            &apple.http,
                            root,
                            apple.params.clone(),
                        )
                        .await
                        {
                            let mut l = lock.lock().await;
                            let _ = quince_icloud::reminders::sidebar::save_pinned_hint(
                                &mut l,
                                found.as_ref(),
                            );
                        }
                    }
                }
            }
            // What the library holds now, not what this pass changed: a pass from a token
            // brings only what changed ("1 reminders in 1 lists", it once said).
            let l = lock.lock().await;
            let lists = l
                .reminder_lists()
                .map_err(failed)?
                .into_iter()
                .filter(|x| x.enabled)
                .count();
            let open = l.reminder_counts(end_of_today()).map_err(failed)?.all;
            let waiting = l.outbox_pending(shared::REMINDERS).map_err(failed)?.len();
            Ok(RSync {
                lists: count(lists),
                reminders: count(open),
                waiting: count(waiting),
                refused: report.refused.into_iter().map(|(_, why)| why).collect(),
                paused,
            })
        })
    }
}

/// What a call to Apple's Reminders needs: the client, CloudKit's address, the session's parameters.
type Apple = (reqwest::Client, String, Vec<(String, String)>);

impl Account {
    fn reminders_context(&self) -> Result<Apple, EngineError> {
        let c = self.client();
        let root = c
            .session()
            .service_url("ckdatabasews")
            .ok_or_else(|| failed("Apple hasn't offered Reminders for this account."))?;
        Ok((c.http().clone(), root, c.service_params()))
    }

    /// Apple's Reminders read again after a list change that reached Apple. Failing, it is not
    /// the change failing (it is made): the next sync brings the screen up to date.
    fn reminders_reread(&self) -> Result<(), EngineError> {
        let apple = self.apple("reminders")?;
        let lock = self.library_of(&apple)?;
        bounded_pass(&self.reminders_cancel, 90, async {
            self.pass(quince_sync::pass::REMINDERS, &apple, &lock, &PASS).await;
            Ok(())
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn download_only_cannot_dispatch_queued_writes() {
        let root = Some("https://example.invalid");
        assert_eq!(upload_root(root, false, false), None);
        assert_eq!(upload_root(root, false, true), None);
        assert_eq!(upload_root(root, true, true), None);
        assert_eq!(upload_root(root, true, false), root);
    }

    #[test]
    fn creation_ms_is_extracted_from_raw_apple_record() {
        let raw = r#"{"fields":{"CreationDate":{"type":"TIMESTAMP","value":1798416000123}}}"#;
        assert_eq!(creation_ms_from_raw(Some(raw)), Some(1_798_416_000_123));
        assert_eq!(creation_ms_from_raw(Some("{}")), None);
        assert_eq!(creation_ms_from_raw(None), None);
    }

    #[test]
    fn cancelled_and_timed_out_passes_release_the_lock_for_retry() {
        let cancel = tokio::sync::Notify::new();
        let lock = Mutex::new(());
        let result: Result<(), EngineError> = bounded_pass(&cancel, 5, async {
            let _guard = lock.lock().await;
            cancel.notify_waiters();
            std::future::pending().await
        });
        assert!(matches!(result, Err(EngineError::Failed { reason }) if reason.contains("cancelled")));
        assert!(lock.try_lock().is_ok());
        let timeout: Result<(), EngineError> =
            bounded_pass(&cancel, 0, std::future::pending());
        assert!(matches!(timeout, Err(EngineError::Failed { reason }) if reason.contains("timed out")));
        assert!(bounded_pass(&cancel, 5, async { Ok(()) }).is_ok());
    }

    /// An all-day date is the same day on the phone as on the iPhone, east and west of
    /// Greenwich and over a change of clocks, and opening and closing it changes nothing.
    #[test]
    fn an_all_day_date_is_the_same_day_both_ways() {
        // 28 December 2026 and 14 March 2027 (clocks change in the United States), as Apple
        // keeps them.
        for apple in [1_798_416_000_i64, 1_804_982_400] {
            for name in [
                "Asia/Kolkata",
                "America/Los_Angeles",
                "UTC",
                "Pacific/Kiritimati",
            ] {
                let zone = jiff::tz::TimeZone::get(name).unwrap();
                let here = day_here(apple, &zone);
                let shown = jiff::Timestamp::from_second(here)
                    .unwrap()
                    .to_zoned(zone.clone());
                let day = jiff::Timestamp::from_second(apple)
                    .unwrap()
                    .to_zoned(jiff::tz::TimeZone::UTC)
                    .date();
                assert_eq!(shown.date(), day, "{name}");
                assert_eq!(shown.hour(), 0, "{name}");
                assert_eq!(day_at_apple(here, &zone), apple, "{name}");
                assert_eq!(day_at_apple(here + 9 * 3600, &zone), apple, "{name}");
            }
        }
    }
}

#[uniffi::export]
impl Account {
    pub fn reminder_sidebar(&self) -> Result<String, EngineError> {
        self.with_library(|l| {
            Ok(l.state(quince_icloud::reminders::sidebar::SIDEBAR)?
                .unwrap_or_else(|| "{}".into()))
        })
    }
    pub fn reminder_sidebar_order(&self, ids: Vec<String>) -> Result<(), EngineError> {
        let state: serde_json::Value =
            serde_json::from_str(&self.reminder_sidebar()?).map_err(failed)?;
        let name = state["account"]
            .as_str()
            .ok_or_else(|| failed("Waiting for Apple's list order."))?
            .to_string();
        let (http, root, p) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::sidebar::order(&http, &root, p, &name, &ids)
                .await
                .map_err(failed)
        })
    }
    pub fn reminder_group_save(
        &self,
        guid: String,
        title: Option<String>,
    ) -> Result<(), EngineError> {
        let (http, root, p) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::sidebar::group(&http, &root, p, &guid, title.as_deref())
                .await
                .map_err(failed)
        })
    }
    pub fn reminder_placement(
        &self,
        guid: String,
        parent: Option<String>,
        pin: Option<i64>,
    ) -> Result<(), EngineError> {
        let (http, root, p) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::sidebar::placement(
                &http,
                &root,
                p,
                &guid,
                parent.as_deref(),
                pin,
            )
            .await
            .map_err(failed)
        })
    }
    pub fn reminder_pinned_order(&self, ids: Vec<String>) -> Result<(), EngineError> {
        let hint_guid = self.with_library(|l| {
            let raw = l
                .state(quince_icloud::reminders::sidebar::SIDEBAR)?
                .unwrap_or_default();
            let data: serde_json::Value =
                serde_json::from_str(&raw).unwrap_or(serde_json::Value::Null);
            Ok(data
                .pointer("/pinnedHint/recordName")
                .and_then(serde_json::Value::as_str)
                .map(String::from))
        })?;
        let Some(hint_guid) = hint_guid else {
            return Err(EngineError::Failed {
                reason: "Pinned tile sort hint not synced yet.".into(),
            });
        };
        let (http, root, p) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::sidebar::pinned_order(&http, &root, p, &hint_guid, &ids)
                .await
                .map_err(failed)
        })
    }
    pub fn reminder_image_remove(
        &self,
        guid: String,
        attachment: String,
    ) -> Result<(), EngineError> {
        let (http, root, p) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::remove_image_cloudkit(
                &http,
                &root,
                p,
                &guid,
                &attachment,
            )
            .await
            .map_err(failed)
        })
    }
    pub fn reminder_urgent_set(&self, guid: String, on: bool) -> Result<(), EngineError> {
        let (http, root, p) = self.reminders_context()?;
        bounded_pass(&self.reminders_cancel, 60, async {
            quince_icloud::reminders::details::set_urgent_cloudkit(&http, &root, p, &guid, on)
                .await
                .map_err(failed)
        })
    }
    pub fn reminder_unsent(&self) -> Result<Vec<String>, EngineError> {
        self.with_library(|l| {
            let mut rows = Vec::new();
            for p in l.outbox_pending(shared::REMINDERS)? {
                rows.push(serde_json::json!({"id": p.record, "kind": p.kind}).to_string());
            }
            for item in l
                .outbox_refused()?
                .into_iter()
                .filter(|r| r.change.service == shared::REMINDERS)
            {
                rows.push(
                    serde_json::json!({
                        "id": item.change.record,
                        "kind": item.change.kind,
                        "error": item.reason,
                        "retry": item.change.id
                    })
                    .to_string(),
                );
            }
            Ok(rows)
        })
    }
    pub fn reminder_retry_refused(&self, id: i64) -> Result<(), EngineError> {
        self.with_library(|l| {
            if l.outbox_refused_one(id)?
                .is_some_and(|r| r.change.service == shared::REMINDERS)
            {
                l.outbox_resend(id)?;
            }
            Ok(())
        })
    }
}
