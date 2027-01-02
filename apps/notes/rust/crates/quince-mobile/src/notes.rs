//! Notes on the phone, as on the desktop: read from the phone's own library (instant, and there
//! offline), every change recorded and shown at once and sent behind through the same queue,
//! each pass from Apple laid under what is still on its way. All of it is
//! `quince_sync::notes`, the desktop's own code; this file says it in the phone's terms.
//!
//! The phone edits a note's text; its formatting (headings, lists, checklists, links, colours,
//! attachments) is carried from the text it was to the text it is by the engine
//! (`ckdocument::carry_runs`), so editing never loses what the phone doesn't draw.

use crate::{failed, runtime, Account, EngineError};
use quince_icloud::ckdocument::{carry_runs, Run};
use quince_icloud::note_style::{restyle, Format, Mark, MAX_INDENT, NUMBERED};
use quince_sync::notes as shared;
use tokio::sync::Mutex;

/// One pass at a time over Notes, sending or reading (see reminders.rs).
static PASS: Mutex<()> = Mutex::const_new(());

/// A folder, with how many notes are in it.
#[derive(uniffi::Record)]
pub struct NFolder {
    pub guid: String,
    pub title: String,
    pub parent_guid: Option<String>,
    pub count: u32,
    /// Recently Deleted: notes waiting to be purged, shown on their own.
    pub trash: bool,
    /// True when shared with or by other people (including public link shares).
    pub shared: bool,
    /// Name of the owner who shared this folder with the user, if incoming.
    pub shared_by: Option<String>,
    /// Number of invited people when shared by the user, if known.
    pub shared_count: Option<u32>,
    /// True when anyone with the link can access this folder.
    pub shared_public: bool,
}

/// A note in a list.
#[derive(uniffi::Record)]
pub struct NItem {
    pub guid: String,
    pub folder_guid: Option<String>,
    pub title: String,
    pub snippet: Option<String>,
    /// Unix seconds.
    pub modified_at: Option<i64>,
    pub pinned: bool,
    pub locked: bool,
    /// True when this note or an ancestor folder is shared.
    pub shared: bool,
    /// Name of the owner who shared this note with the user, if incoming.
    pub shared_by: Option<String>,
    /// Number of invited people when shared by the user, if known.
    pub shared_count: Option<u32>,
    /// True when anyone with the link can access this note.
    pub shared_public: bool,
}

/// How a stretch of a note's text is set. `start` and `length` are in UTF-16 units, as Kotlin
/// counts a string. `style`: 0 title, 1 heading, 2 subheading, 4 monospaced, 100 bulleted,
/// 101 dashed, 102 numbered, 103 checklist; none is body.
#[derive(uniffi::Record)]
pub struct NSpan {
    pub start: u32,
    pub length: u32,
    pub style: Option<u32>,
    pub indent: u32,
    /// A checklist item: ticked or not.
    pub checked: Option<bool>,
    pub bold: bool,
    pub italic: bool,
    pub underline: bool,
    pub strike: bool,
    pub link: Option<String>,
    /// A table, picture or other attachment this one character stands for, by id.
    pub attachment: Option<String>,
    pub quote: bool,
    /// Notes' text colour: 1 purple, 2 pink, 3 orange, 4 mint, 5 blue.
    pub emphasis: Option<u32>,
}

/// A note opened: its text and how it is set.
#[derive(uniffi::Record)]
pub struct NDoc {
    pub guid: String,
    pub folder_guid: Option<String>,
    pub title: String,
    pub text: String,
    pub spans: Vec<NSpan>,
    pub pinned: bool,
    pub locked: bool,
    /// False for a note this app can show but not yet change safely; shown read only.
    pub editable: bool,
    /// When it last changed (Unix seconds), shown above it.
    pub modified_at: Option<i64>,
    /// True when this note or an ancestor folder is shared.
    pub shared: bool,
    /// Name of the owner who shared this note with the user, if incoming.
    pub shared_by: Option<String>,
    /// Number of invited people when shared by the user, if known.
    pub shared_count: Option<u32>,
    /// True when anyone with the link can access this note.
    pub shared_public: bool,
}

/// What a sync of Notes came to.
#[derive(uniffi::Record)]
pub struct NSync {
    pub folders: u32,
    pub notes: u32,
    pub waiting: u32,
    pub refused: Vec<String>,
    /// Advanced Data Protection holds Notes until the person approves on one of their
    /// devices: nothing was asked of Apple, and nothing is retried before then.
    pub paused: bool,
}

/// A styled UTF-16 run inside a table cell (`bits`: 1=bold, 2=italic, 4=underline, 8=strike).
#[derive(uniffi::Record)]
pub struct NTableFormatRun {
    pub row: u32,
    pub col: u32,
    pub start: u32,
    pub length: u32,
    pub bits: u32,
}

fn to_table_format_runs(runs: Vec<quince_icloud::table::CellFormatRun>) -> Vec<NTableFormatRun> {
    runs.into_iter()
        .map(|r| NTableFormatRun {
            row: count(r.row),
            col: count(r.col),
            start: count(r.start),
            length: count(r.length),
            bits: r.bits,
        })
        .collect()
}

fn count(n: impl TryInto<u32>) -> u32 {
    n.try_into().unwrap_or(u32::MAX)
}

fn spans(runs: &[Run]) -> Vec<NSpan> {
    let mut at = 0u64;
    runs.iter()
        .map(|r| {
            let span = NSpan {
                start: count(at),
                length: count(r.length),
                style: r.style.map(count),
                indent: count(r.indent),
                checked: r.checked,
                bold: r.bold,
                italic: r.italic,
                underline: r.underline,
                strike: r.strike,
                link: r.link.clone(),
                attachment: r.attachment.clone(),
                quote: r.quote,
                emphasis: r.emphasis.map(count),
            };
            at += r.length;
            span
        })
        .collect()
}

fn share_meta(
    l: &quince_core::Library,
    place: quince_core::sharing::Place,
    guid: &str,
    shared_by: Option<String>,
) -> (bool, Option<String>, Option<u32>, bool) {
    use quince_core::sharing::Sharing;
    let shared_by = shared_by.filter(|s| !s.trim().is_empty());
    match l.sharing(place, guid).ok().flatten() {
        Some(Sharing::Public) => (true, shared_by, None, true),
        Some(Sharing::People { count }) => (true, shared_by, count, false),
        Some(Sharing::Private) | None => (shared_by.is_some(), shared_by, None, false),
    }
}

fn item(l: &quince_core::Library, n: quince_core::notes::Note) -> NItem {
    let (shared, shared_by, shared_count, shared_public) =
        share_meta(l, quince_core::sharing::Place::Note, &n.guid, n.shared_by);
    NItem {
        guid: n.guid,
        folder_guid: n.folder_guid,
        title: n.title,
        snippet: n.snippet,
        modified_at: n.modified_at,
        pinned: n.pinned,
        locked: n.locked,
        shared,
        shared_by,
        shared_count,
        shared_public,
    }
}

fn stored_runs(l: &quince_core::Library, guid: &str) -> quince_core::Result<Option<Vec<Run>>> {
    Ok(l.note_runs(guid)?
        .and_then(|r| serde_json::from_str(&r).ok()))
}

/// `runs` with the checklist item on the line holding UTF-16 position `at` ticked or not. The
/// whole line: an item can be several runs (a bold word in it), and every one carries the tick.
fn tick(text: &str, runs: &[Run], at: u32, checked: bool) -> Vec<Run> {
    let units: Vec<u16> = text.encode_utf16().collect();
    let at = usize::try_from(at).unwrap_or(usize::MAX).min(units.len());
    let newline = u16::from(b'\n');
    let line_start = units[..at]
        .iter()
        .rposition(|&u| u == newline)
        .map_or(0, |i| i + 1);
    let line_end = units[at..]
        .iter()
        .position(|&u| u == newline)
        .map_or(units.len(), |i| at + i);
    let mut runs = runs.to_vec();
    let mut start = 0usize;
    for r in &mut runs {
        let end = start + usize::try_from(r.length).unwrap_or(0);
        if start <= line_end && end > line_start && r.checked.is_some() {
            r.checked = Some(checked);
        }
        start = end;
    }
    runs
}

/// Character formatting the phone sets, as Notes' B, I, U and S.
#[derive(uniffi::Enum, Clone, Copy, PartialEq, Eq, Debug, Hash)]
pub enum NMark {
    Bold,
    Italic,
    Underline,
    Strike,
}

/// A change of formatting, as Notes' Aa panel and checklist button make it.
#[derive(uniffi::Enum, Clone, PartialEq, Eq, Debug)]
pub enum NFormat {
    /// The lines touched set in one of [`NSpan`]'s styles; none is body.
    Style { style: Option<u32> },
    /// A mark on or off over the letters.
    Mark { mark: NMark, on: bool },
    /// The lines touched indented (`by` > 0) or outdented.
    Indent { by: i32 },
}

impl From<&NFormat> for Format {
    fn from(f: &NFormat) -> Self {
        match *f {
            NFormat::Style { style } => Format::Style(style.map(u64::from)),
            NFormat::Mark { mark, on } => Format::Mark(
                match mark {
                    NMark::Bold => Mark::Bold,
                    NMark::Italic => Mark::Italic,
                    NMark::Underline => Mark::Underline,
                    NMark::Strike => Mark::Strike,
                },
                on,
            ),
            NFormat::Indent { by } => Format::Indent(i64::from(by)),
        }
    }
}

/// `text`, typed over `base`, saved: see [`Account::note_save`].
fn save_note(
    l: &mut quince_core::Library,
    guid: &str,
    base: Option<&str>,
    text: &str,
) -> quince_core::Result<()> {
    let before = l.note_body(guid)?.ok_or_else(gone)?;
    let base_runs = stored_runs(l, guid)?;
    let (whole, runs) = match &base_runs {
        // Carried from the merged text's own past, so the other device's formatting stays.
        Some(r) => {
            let (whole, _) = with_theirs(base, text, &before, Vec::new());
            let runs = carry_runs(&before, r, &whole);
            (whole, Some(runs))
        }
        None => (with_theirs(base, text, &before, Vec::new()).0, None),
    };
    shared::record_note_save(l, guid, &whole, Some(before), runs, base_runs)
}

/// `text`, as typed over the note the library holds, saved with `formats` set over UTF-16
/// units `start..end`: one change, recorded and sent behind as a save is, in the same runs
/// the desktop writes. Its formatting before is carried to `text` first, as a save carries it,
/// so nothing set before (links, colours, attachments) is lost. Answers the runs as saved.
fn format_note(
    l: &mut quince_core::Library,
    guid: &str,
    base: Option<&str>,
    text: &str,
    start: u32,
    end: u32,
    formats: &[NFormat],
) -> quince_core::Result<Vec<Run>> {
    let n = l.note(guid)?.ok_or_else(gone)?;
    if n.locked || !n.editable {
        return Err(quince_core::Error::Io(std::io::Error::other(
            "This note holds formatting Skykeep can't rewrite safely, so it stays read-only.",
        )));
    }
    let before = l.note_body(guid)?.ok_or_else(gone)?;
    let base_runs = stored_runs(l, guid)?;
    let carried = carry_runs(&before, base_runs.as_deref().unwrap_or_default(), text);
    let formats: Vec<Format> = formats.iter().map(Format::from).collect();
    let at = |n: u32| usize::try_from(n).unwrap_or(usize::MAX);
    let runs = restyle(text, &carried, at(start), at(end), &formats).ok_or_else(|| {
        quince_core::Error::Io(std::io::Error::other(
            "This note's formatting couldn't be changed here.",
        ))
    })?;
    let (whole, laid) = with_theirs(base, text, &before, runs.clone());
    shared::record_note_save(l, guid, &whole, Some(before), Some(laid), base_runs)?;
    Ok(runs)
}

const NEWLINE: u16 = b'\n' as u16;
const LINE_BREAK: u16 = 0x2028;
const ATTACHMENT_CHAR: u16 = 0xFFFC;
const CHECKLIST_STYLE: u64 = 103;

/// Projects `desired` spans from the phone editor onto `carried` runs over `text`, preserving
/// attachment runs, Apple's numbered-list starting numbers, and paragraph newline semantics.
fn apply_desired_spans(text: &str, carried: &[Run], desired: &[NSpan]) -> Option<Vec<Run>> {
    let units: Vec<u16> = text.encode_utf16().collect();
    let total = units.len();
    if total == 0 {
        return Some(Vec::new());
    }
    if carried.iter().map(|r| r.length).sum::<u64>() != total as u64 {
        return None;
    }

    let mut each: Vec<Run> = Vec::with_capacity(total);
    for r in carried {
        let n = usize::try_from(r.length).ok()?;
        each.extend(std::iter::repeat_n(
            Run {
                length: 1,
                ..r.clone()
            },
            n,
        ));
    }

    let mut target: Vec<Option<&NSpan>> = vec![None; total];
    for sp in desired {
        if sp.length == 0 {
            continue;
        }
        let s = usize::try_from(sp.start).ok()?.min(total);
        let e = s.saturating_add(usize::try_from(sp.length).ok()?).min(total);
        for slot in &mut target[s..e] {
            *slot = Some(sp);
        }
    }

    let mut from = 0usize;
    while from < total {
        let to = units[from..]
            .iter()
            .position(|&u| u == NEWLINE)
            .map_or(total, |i| from + i + 1);
        // Match the line start's paragraph setting (consistent with the editor's line rule)
        // instead of scanning the whole line, so merging a plain line with a formatted one never
        // leaks checklist or quote styling backward onto the plain line.
        let para_src = target[from];

        let style = para_src.and_then(|sp| sp.style.map(u64::from));
        let indent = para_src.map_or(0, |sp| u64::from(sp.indent).min(MAX_INDENT));
        let quote = para_src.is_some_and(|sp| sp.quote);
        let checked = if style == Some(CHECKLIST_STYLE) {
            Some(para_src.and_then(|sp| sp.checked).unwrap_or(false))
        } else {
            None
        };
        let start = if style == Some(NUMBERED) {
            each[to - 1].start.filter(|&n| n != 1)
        } else {
            None
        };

        for (i, unit) in each.iter_mut().enumerate().take(to).skip(from) {
            unit.style = style;
            unit.indent = indent;
            unit.checked = checked;
            unit.start = start;
            unit.quote = quote;

            if unit.attachment.is_some()
                || matches!(units[i], NEWLINE | LINE_BREAK | ATTACHMENT_CHAR)
            {
                continue;
            }
            if let Some(sp) = target[i] {
                unit.bold = sp.bold;
                unit.italic = sp.italic;
                unit.underline = sp.underline;
                unit.strike = sp.strike;
                unit.emphasis = sp.emphasis.map(u64::from).filter(|&e| (1..=5).contains(&e));
                unit.link = sp
                    .link
                    .as_deref()
                    .map(str::trim)
                    .filter(|l| !l.is_empty())
                    .map(ToString::to_string);
            } else {
                unit.bold = false;
                unit.italic = false;
                unit.underline = false;
                unit.strike = false;
                unit.emphasis = None;
                unit.link = None;
            }
        }
        from = to;
    }

    let mut out: Vec<Run> = Vec::new();
    for unit in each {
        match out.last_mut() {
            Some(last)
                if last.attachment.is_none()
                    && unit.attachment.is_none()
                    && *last
                        == Run {
                            length: last.length,
                            ..unit.clone()
                        } =>
            {
                last.length += 1
            }
            _ => out.push(unit),
        }
    }
    Some(out)
}

/// Saves `text` with full editor formatting (`style`, `indent`, `checked`, `quote`, `bold`,
/// `italic`, `underline`, `strike`, `emphasis`, `link`) while preserving attachments and Apple
/// metadata on untouched runs.
fn save_rich_note(
    l: &mut quince_core::Library,
    guid: &str,
    base: Option<&str>,
    text: &str,
    desired: &[NSpan],
) -> quince_core::Result<Vec<Run>> {
    let n = l.note(guid)?.ok_or_else(gone)?;
    if n.locked || !n.editable {
        return Err(quince_core::Error::Io(std::io::Error::other(
            "This note holds formatting Skykeep can't rewrite safely, so it stays read-only.",
        )));
    }
    let before = l.note_body(guid)?.ok_or_else(gone)?;
    let base_runs = stored_runs(l, guid)?;
    let carried = carry_runs(&before, base_runs.as_deref().unwrap_or_default(), text);
    let runs = apply_desired_spans(text, &carried, desired).ok_or_else(|| {
        quince_core::Error::Io(std::io::Error::other(
            "This note's formatting couldn't be saved here.",
        ))
    })?;
    let (whole, laid) = with_theirs(base, text, &before, runs.clone());
    shared::record_note_save(l, guid, &whole, Some(before), Some(laid), base_runs)?;
    Ok(runs)
}

/// `text`, typed over `base`, with what another device changed meanwhile kept: `before` is what
/// the library holds now, and where it is not what the typing began from, both edits stay, as
/// Notes merges them. `runs`, over `text`, are laid over the outcome. Saved as typed, a note left
/// open on the phone took back what had been written on the Mac since, on every device.
fn with_theirs(base: Option<&str>, text: &str, before: &str, runs: Vec<Run>) -> (String, Vec<Run>) {
    let merged = base
        .filter(|b| *b != before)
        .and_then(|b| quince_icloud::notes::merge_edits(b, text, before));
    match merged {
        Some(whole) if whole != text => {
            let laid = carry_runs(text, &runs, &whole);
            (whole, laid)
        }
        _ => (text.to_string(), runs),
    }
}

impl Account {
    fn with_notes<T>(
        &self,
        f: impl FnOnce(&mut quince_core::Library) -> quince_core::Result<T>,
    ) -> Result<T, EngineError> {
        let (lock, _) = self.library()?;
        runtime().block_on(async {
            let mut l = lock.lock().await;
            f(&mut l).map_err(failed)
        })
    }
}

fn gone() -> quince_core::Error {
    quince_core::Error::Io(std::io::Error::other(
        "This note isn't here any more: it was deleted, here or on another device.",
    ))
}

/// An attachment in a note, as the phone shows it: a picture drawn in the note, anything else
/// (a PDF, a scan, a file) a card that opens in the app the phone uses for it.
#[derive(uniffi::Record)]
pub struct NAttachment {
    pub id: String,
    /// `image`, `drawing`, `table`, `document`, `audio`, `video`, `inline`, `link` or `file`.
    pub kind: String,
    /// Its own name, made a plain file name (never a path); one from its id when it has none.
    pub name: String,
    /// Apple's type identifier (`com.adobe.pdf`), for the app that opens it.
    pub uti: String,
    pub size: Option<i64>,
    /// Whether Apple keeps a picture of it to draw in its place.
    pub has_preview: bool,
    /// A tag or a mention: the words it stands for, drawn as text. A link: its page's title.
    pub title: Option<String>,
    /// A link's web address (`http` or `https`), opened in the phone's browser.
    pub url: Option<String>,
}

/// Result of uploading and attaching a file/photo/PDF/audio to an iCloud note.
#[derive(uniffi::Record)]
pub struct NAttached {
    pub attachment: String,
    pub media: String,
    pub uti: String,
    pub offset: u64,
    pub body: String,
    pub spans: Vec<NSpan>,
}

/// Which of an attachment's files is wanted.
#[derive(uniffi::Enum, Clone, Copy, PartialEq, Eq)]
pub enum NPart {
    /// The file itself, to open.
    File,
    /// Apple's picture of it, to draw in the note (a drawing: its rendering).
    Picture,
}

#[uniffi::export]
impl Account {
    /// What the attachment `id` in a note is. Kept in the library once known: an attachment
    /// never changes under its id, so a note opens on its pictures and cards at once, offline
    /// too, as the desktop's do.
    pub fn note_attachment(&self, id: String) -> Result<NAttachment, EngineError> {
        let key = format!("notes.attachment.{id}");
        let kept = self.with_notes(|l| l.state(&key))?;
        // As the desktop keeps it: Apple's answer as JSON (note_media::AttachmentInfo).
        // One this version reads differently (a link kept as a file) is asked again.
        let info: serde_json::Value = match kept.and_then(|k| quince_icloud::note_media::kept(&k)) {
            Some(info) => info,
            None => {
                let (http, root, params) = self.notes_context()?;
                let info = runtime()
                    .block_on(quince_icloud::note_media::info(&http, &root, params, &id))
                    .map_err(failed)?;
                let info = serde_json::to_value(&info).map_err(failed)?;
                let _ = self.with_notes(|l| l.set_state(&key, &info.to_string()));
                info
            }
        };
        let text = |k: &str| info.get(k).and_then(serde_json::Value::as_str);
        Ok(NAttachment {
            name: attachment_name(text("filename"), &id),
            kind: text("kind").unwrap_or("file").to_string(),
            uti: text("uti").unwrap_or_default().to_string(),
            size: info.get("size").and_then(serde_json::Value::as_i64),
            has_preview: info
                .get("hasPreview")
                .and_then(serde_json::Value::as_bool)
                .unwrap_or(false),
            title: text("title").map(str::to_string),
            url: text("url").map(str::to_string),
            id,
        })
    }

    /// An attachment's file or picture fetched to `path` (the app's cache), once: a path that
    /// has it already is left as it is.
    pub fn note_attachment_file(
        &self,
        id: String,
        part: NPart,
        path: String,
    ) -> Result<(), EngineError> {
        let target = std::path::PathBuf::from(&path);
        if target.exists() {
            return Ok(());
        }
        let kind = self.note_attachment(id.clone())?.kind;
        let part = match part {
            NPart::File => quince_icloud::note_media::Part::File,
            NPart::Picture if kind == "drawing" => quince_icloud::note_media::Part::Drawing,
            NPart::Picture => quince_icloud::note_media::Part::Preview,
        };
        let (http, root, params) = self.notes_context()?;
        let bytes = runtime()
            .block_on(quince_icloud::note_media::bytes(
                &http, &root, params, &id, part,
            ))
            .map_err(failed)?;
        if let Some(parent) = target.parent() {
            std::fs::create_dir_all(parent).map_err(failed)?;
        }
        // Written beside it and moved into place whole, so a half-written file is never read.
        let partial = target.with_extension("part");
        std::fs::write(&partial, &bytes).map_err(failed)?;
        std::fs::rename(&partial, &target).map_err(failed)
    }

    /// Uploads the local file at `path` to iCloud and attaches it to note `guid` atomically
    /// (`Media` + `Attachment` + `Note` update). Updates the local library immediately after.
    pub fn note_attach_file(
        &self,
        guid: String,
        base: Option<String>,
        at: u64,
        path: String,
    ) -> Result<NAttached, EngineError> {
        let (http, uploads, root, params) = {
            let c = self.client();
            let root = c
                .session()
                .service_url("ckdatabasews")
                .ok_or_else(|| failed("Apple hasn't offered Notes for this account."))?;
            (
                c.http().clone(),
                c.uploads().clone(),
                root,
                c.service_params(),
            )
        };
        let attached = runtime()
            .block_on(quince_icloud::notes::attach::attach_file_cloudkit(
                &http,
                &uploads,
                &root,
                params,
                &guid,
                std::path::Path::new(&path),
                base.as_deref(),
                at,
            ))
            .map_err(failed)?;
        let out_spans = spans(&attached.runs);
        let _ = self.with_notes(|l| {
            let (title, snippet) = quince_icloud::notes::title_and_snippet(&attached.body);
            let _ = l.set_note_text(
                &guid,
                &attached.body,
                &title,
                Some(snippet.as_str()).filter(|s| !s.is_empty()),
            );
            if let Ok(runs_json) = serde_json::to_string(&attached.runs) {
                let _ = l.set_note_runs(&guid, &runs_json);
            }
            let now_sec = std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .map_or(0, |d| d.as_secs() as i64);
            let _ = l.touch_note(&guid, now_sec);
            Ok(())
        });
        let _ = self.notes_reread();
        Ok(NAttached {
            attachment: attached.attachment,
            media: attached.media,
            uti: attached.uti,
            offset: attached.offset,
            body: attached.body,
            spans: out_spans,
        })
    }

    /// Reads an Apple Notes table's cells (`Vec<Vec<String>>`) from the local cache or CloudKit.
    pub fn note_table(&self, id: String) -> Result<Vec<Vec<String>>, EngineError> {
        let cached = self.with_notes(|l| Ok(quince_icloud::table::stored(l, &id)))?;
        if let Some(cells) = cached {
            return Ok(cells);
        }
        let (http, root, params) = self.notes_context()?;
        let data = runtime()
            .block_on(async {
                let client =
                    quince_icloud::cloudkit::ZoneClient::new(&http, &root, "com.apple.notes", params);
                client
                    .lookup_record("Notes", &id)
                    .await
                    .map_err(failed)?
                    .and_then(|r| {
                        r.pointer("/fields/MergeableDataEncrypted/value")
                            .and_then(serde_json::Value::as_str)
                            .map(str::to_owned)
                    })
                    .ok_or_else(|| failed("Apple kept a table this cannot read."))
            })?;
        let cells = quince_icloud::notes::cells_of(&data).map_err(failed)?;
        let _ = self.with_notes(|l| l.set_state(&quince_icloud::table::state_key(&id), &data));
        Ok(cells)
    }

    /// Reads cached BIU/S bitmasks (`1=bold, 2=italic, 4=underline, 8=strike`) for a table.
    pub fn note_table_formats(&self, id: String) -> Result<Vec<Vec<u32>>, EngineError> {
        self.with_notes(|l| {
            Ok(l.state(&quince_icloud::table::state_key(&id))?
                .filter(|s| !s.is_empty())
                .map(|s| quince_icloud::notes::formats_of(&s))
                .unwrap_or_default())
        })
    }

    /// Reads cached per-run BIU/S styling for a table (preserving partial bold/italic runs).
    pub fn note_table_format_runs(&self, id: String) -> Result<Vec<NTableFormatRun>, EngineError> {
        self.with_notes(|l| {
            Ok(l.state(&quince_icloud::table::state_key(&id))?
                .filter(|s| !s.is_empty())
                .map(|s| to_table_format_runs(quince_icloud::notes::format_runs_of(&s)))
                .unwrap_or_default())
        })
    }

    /// Updates one cell in an Apple Notes table on CloudKit and updates the local table cache.
    pub fn note_table_set_cell(
        &self,
        attachment_id: String,
        row: u32,
        col: u32,
        text: String,
    ) -> Result<Vec<Vec<String>>, EngineError> {
        let (http, root, params) = self.notes_context()?;
        let updated = runtime()
            .block_on(quince_icloud::notes::set_table_cell_cloudkit_raw(
                &http,
                &root,
                params,
                &attachment_id,
                row as usize,
                col as usize,
                &text,
            ))
            .map_err(failed)?;
        let cells = quince_icloud::notes::cells_of(&updated).map_err(failed)?;
        let _ = self.with_notes(|l| {
            l.set_state(&quince_icloud::table::state_key(&attachment_id), &updated)
        });
        Ok(cells)
    }

    /// Adds an empty row (`is_row = true`) or column (`is_row = false`) after `after_index`
    /// on CloudKit and updates the local table cache.
    pub fn note_table_add_slice(
        &self,
        attachment_id: String,
        is_row: bool,
        after_index: u32,
    ) -> Result<Vec<Vec<String>>, EngineError> {
        let (http, root, params) = self.notes_context()?;
        let updated = runtime()
            .block_on(quince_icloud::notes::add_table_slice_cloudkit_raw(
                &http,
                &root,
                params,
                &attachment_id,
                is_row,
                after_index as usize,
            ))
            .map_err(failed)?;
        let cells = quince_icloud::notes::cells_of(&updated).map_err(failed)?;
        let _ = self.with_notes(|l| {
            l.set_state(&quince_icloud::table::state_key(&attachment_id), &updated)
        });
        Ok(cells)
    }

    /// Deletes row `index` (`is_row = true`) or column `index` (`is_row = false`) on CloudKit
    /// and updates the local table cache.
    pub fn note_table_delete_slice(
        &self,
        attachment_id: String,
        is_row: bool,
        index: u32,
    ) -> Result<Vec<Vec<String>>, EngineError> {
        let (http, root, params) = self.notes_context()?;
        let updated = runtime()
            .block_on(quince_icloud::notes::delete_table_slice_cloudkit_raw(
                &http,
                &root,
                params,
                &attachment_id,
                is_row,
                index as usize,
            ))
            .map_err(failed)?;
        let cells = quince_icloud::notes::cells_of(&updated).map_err(failed)?;
        let _ = self.with_notes(|l| {
            l.set_state(&quince_icloud::table::state_key(&attachment_id), &updated)
        });
        Ok(cells)
    }

    /// Sets or clears one BIU/S bit (`1=bold, 2=italic, 4=underline, 8=strike`) across every
    /// formatted cell in row `index` (`is_row = true`) or column `index` on CloudKit.
    pub fn note_table_set_slice_format(
        &self,
        attachment_id: String,
        is_row: bool,
        index: u32,
        bit: u32,
        on: bool,
    ) -> Result<Vec<NTableFormatRun>, EngineError> {
        let (http, root, params) = self.notes_context()?;
        let updated = runtime()
            .block_on(quince_icloud::notes::set_table_slice_format_cloudkit_raw(
                &http,
                &root,
                params,
                &attachment_id,
                is_row,
                index as usize,
                bit,
                on,
            ))
            .map_err(failed)?;
        let runs = to_table_format_runs(quince_icloud::notes::format_runs_of(&updated));
        let _ = self.with_notes(|l| {
            l.set_state(&quince_icloud::table::state_key(&attachment_id), &updated)
        });
        Ok(runs)
    }

    /// Sets or clears one BIU/S bit on a single table cell `(row, col)` on CloudKit.
    pub fn note_table_set_cell_format(
        &self,
        attachment_id: String,
        row: u32,
        col: u32,
        bit: u32,
        on: bool,
    ) -> Result<Vec<NTableFormatRun>, EngineError> {
        let (http, root, params) = self.notes_context()?;
        let updated = runtime()
            .block_on(quince_icloud::notes::set_table_cell_format_cloudkit_raw(
                &http,
                &root,
                params,
                &attachment_id,
                row as usize,
                col as usize,
                bit,
                on,
            ))
            .map_err(failed)?;
        let runs = to_table_format_runs(quince_icloud::notes::format_runs_of(&updated));
        let _ = self.with_notes(|l| {
            l.set_state(&quince_icloud::table::state_key(&attachment_id), &updated)
        });
        Ok(runs)
    }

    /// Atomically moves a row or column from `from_index` to `to_index` in one CloudKit write,
    /// preserving every cell's exact text, CRDT history, and partial BIU/S formatting.
    pub fn note_table_move_slice(
        &self,
        attachment_id: String,
        is_row: bool,
        from_index: u32,
        to_index: u32,
    ) -> Result<Vec<Vec<String>>, EngineError> {
        let (http, root, params) = self.notes_context()?;
        let updated = runtime()
            .block_on(quince_icloud::notes::move_table_slice_cloudkit_raw(
                &http,
                &root,
                params,
                &attachment_id,
                is_row,
                from_index as usize,
                to_index as usize,
            ))
            .map_err(failed)?;
        let cells = quince_icloud::notes::cells_of(&updated).map_err(failed)?;
        let _ = self.with_notes(|l| {
            l.set_state(&quince_icloud::table::state_key(&attachment_id), &updated)
        });
        Ok(cells)
    }

    /// Deletes a table attachment from CloudKit (removing its `U+FFFC` run from `guid` and
    /// deleting the `Attachment` record) and clears the local table cache.
    pub fn note_table_delete(
        &self,
        guid: String,
        attachment_id: String,
    ) -> Result<(), EngineError> {
        let (http, root, params) = self.notes_context()?;
        runtime()
            .block_on(quince_icloud::notes::delete_table_cloudkit_raw(
                &http,
                &root,
                params,
                &guid,
                &attachment_id,
            ))
            .map_err(failed)?;
        let _ = self.with_notes(|l| {
            l.set_state(&quince_icloud::table::state_key(&attachment_id), "")
        });
        Ok(())
    }

    /// Creates a new blank 2×2 Apple Notes table attachment on CloudKit and inserts it into
    /// `guid` at UTF-16 offset `at`. Returns the created attachment UUID.
    pub fn note_table_create(
        &self,
        guid: String,
        at: u32,
        base: Option<String>,
    ) -> Result<String, EngineError> {
        let (http, root, params) = self.notes_context()?;
        let attachment_id = uuid::Uuid::new_v4().to_string();
        let mergeable = runtime()
            .block_on(quince_icloud::notes::create_table_cloudkit_raw(
                &http,
                &root,
                params,
                &guid,
                &attachment_id,
                u64::from(at),
                base.as_deref(),
            ))
            .map_err(failed)?;
        let _ = self.with_notes(|l| {
            l.set_state(&quince_icloud::table::state_key(&attachment_id), &mergeable)
        });
        Ok(attachment_id)
    }

    /// The folders, in Apple's order, each with how many notes it holds.
    pub fn note_folders(&self) -> Result<Vec<NFolder>, EngineError> {
        self.with_notes(|l| {
            let (_, counts) = l.note_counts()?;
            Ok(l.note_folders()?
                .into_iter()
                .map(|f| {
                    let trash = f.is_trash();
                    let (shared, shared_by, shared_count, shared_public) = share_meta(
                        l,
                        quince_core::sharing::Place::NoteFolder,
                        &f.guid,
                        f.shared_by,
                    );
                    NFolder {
                        count: count(
                            counts
                                .iter()
                                .find(|(g, _)| *g == f.guid)
                                .map_or(0, |(_, n)| *n),
                        ),
                        trash,
                        guid: f.guid,
                        title: f.title,
                        parent_guid: f.parent_guid,
                        shared,
                        shared_by,
                        shared_count,
                        shared_public,
                    }
                })
                .collect())
        })
    }

    /// The notes in a folder, or in all but Recently Deleted (`None`): pinned first, then the
    /// most recently changed, as Notes lists them.
    pub fn notes(&self, folder_guid: Option<String>) -> Result<Vec<NItem>, EngineError> {
        self.with_notes(|l| {
            Ok(l.notes_in(folder_guid.as_deref())?
                .into_iter()
                .map(|n| item(l, n))
                .collect())
        })
    }

    /// Notes whose title or text has every word of `query`.
    pub fn search_notes(&self, query: String) -> Result<Vec<NItem>, EngineError> {
        self.with_notes(|l| {
            Ok(l.search_notes(&query)?
                .into_iter()
                .map(|n| item(l, n))
                .collect())
        })
    }

    /// A note opened, with its text and formatting.
    pub fn note(&self, guid: String) -> Result<NDoc, EngineError> {
        self.with_notes(|l| {
            let n = l.note(&guid)?.ok_or_else(gone)?;
            let text = l.note_body(&guid)?.unwrap_or_default();
            let runs = stored_runs(l, &guid)?.unwrap_or_default();
            let (shared, shared_by, shared_count, shared_public) =
                share_meta(l, quince_core::sharing::Place::Note, &n.guid, n.shared_by);
            Ok(NDoc {
                spans: spans(&runs),
                guid: n.guid,
                folder_guid: n.folder_guid,
                title: n.title,
                text,
                pinned: n.pinned,
                locked: n.locked,
                editable: n.editable && !n.locked,
                modified_at: n.modified_at,
                shared,
                shared_by,
                shared_count,
                shared_public,
            })
        })
    }

    /// The note's text as edited here: shown at once, sent behind. Its formatting is carried
    /// over from what the text was, so every heading, checklist and link stays where it was.
    /// `base` is the text the typing began from: what another device changed since stays too.
    pub fn note_save(
        &self,
        guid: String,
        base: Option<String>,
        text: String,
    ) -> Result<(), EngineError> {
        self.with_notes(|l| save_note(l, &guid, base.as_deref(), &text))
    }

    /// The note's text as typed, saved with formatting set over UTF-16 units `start..end`
    /// (Notes' Aa panel and checklist button): shown at once, sent behind. Answers how the
    /// text is now set. `base` as for [`Account::note_save`].
    pub fn note_format(
        &self,
        guid: String,
        base: Option<String>,
        text: String,
        start: u32,
        end: u32,
        formats: Vec<NFormat>,
    ) -> Result<Vec<NSpan>, EngineError> {
        self.with_notes(|l| {
            format_note(l, &guid, base.as_deref(), &text, start, end, &formats).map(|r| spans(&r))
        })
    }

    /// Saves the note's text together with its full rich-text spans (including quote, highlight
    /// emphasis, hyperlink, checklist state, indent, paragraph style, and inline marks).
    pub fn note_save_rich(
        &self,
        guid: String,
        base: Option<String>,
        text: String,
        desired: Vec<NSpan>,
    ) -> Result<Vec<NSpan>, EngineError> {
        self.with_notes(|l| {
            save_rich_note(l, &guid, base.as_deref(), &text, &desired).map(|r| spans(&r))
        })
    }

    /// A checklist item ticked or unticked: the paragraph holding UTF-16 position `at`.
    pub fn note_check(&self, guid: String, at: u32, checked: bool) -> Result<(), EngineError> {
        self.with_notes(|l| {
            let text = l.note_body(&guid)?.ok_or_else(gone)?;
            let Some(base_runs) = stored_runs(l, &guid)? else {
                return Ok(());
            };
            let runs = tick(&text, &base_runs, at, checked);
            if runs == base_runs {
                return Ok(());
            }
            shared::record_note_save(
                l,
                &guid,
                &text,
                Some(text.clone()),
                Some(runs),
                Some(base_runs),
            )
        })
    }

    /// A new note in `folder_guid` (Apple's own Notes folder when none): shown at once.
    pub fn note_create(
        &self,
        folder_guid: Option<String>,
        text: String,
    ) -> Result<String, EngineError> {
        self.with_notes(|l| shared::record_note_create(l, folder_guid, &text))
    }

    /// Moved into another folder.
    pub fn note_move(&self, guid: String, folder_guid: Option<String>) -> Result<(), EngineError> {
        self.with_notes(|l| shared::record_note_move(l, &guid, folder_guid))
    }

    /// Pinned or unpinned.
    pub fn note_pin(&self, guid: String, pinned: bool) -> Result<(), EngineError> {
        self.with_notes(|l| shared::record_note_pin(l, &guid, pinned))
    }

    /// Deleted: to Recently Deleted, or from there for good, as Notes does it. `shown_in` is the
    /// folder the note was listed or opened in when Delete was pressed (none for Notes' own):
    /// deleted for good only when that was Recently Deleted, so a second tap never is.
    pub fn note_delete(&self, guid: String, shown_in: Option<String>) -> Result<(), EngineError> {
        self.with_notes(|l| {
            let n = l.note(&guid)?.ok_or_else(gone)?;
            shared::record_note_delete_shown(l, &n, shown_in.as_deref())
        })
    }

    /// Undo a delete made here: the note back in `folder_guid`, where it was. Not sent yet,
    /// the delete is taken off the queue and Apple never hears of it; sent, a move back
    /// follows it.
    pub fn note_undelete(
        &self,
        guid: String,
        folder_guid: Option<String>,
    ) -> Result<(), EngineError> {
        self.with_notes(|l| shared::record_note_restore(l, &guid, folder_guid))
    }

    /// A new folder at the top of Notes or under `parent_guid`, made at Apple and read back.
    pub fn note_folder_create(
        &self,
        title: String,
        parent_guid: Option<String>,
    ) -> Result<(), EngineError> {
        let parent = parent_guid
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty());
        let (http, root, params) = self.notes_context()?;
        runtime()
            .block_on(quince_icloud::notes::create_folder_cloudkit(
                &http, &root, params, &title, parent,
            ))
            .map_err(failed)?;
        self.notes_reread()
    }

    /// A folder renamed at Apple and read back.
    pub fn note_folder_rename(&self, guid: String, title: String) -> Result<(), EngineError> {
        let (http, root, params) = self.notes_context()?;
        runtime()
            .block_on(quince_icloud::notes::rename_folder_cloudkit(
                &http, &root, params, &guid, &title,
            ))
            .map_err(failed)?;
        self.notes_reread()
    }

    /// A folder deleted at Apple: its notes, and those of every folder inside it, to Recently
    /// Deleted (as Notes does it), then read back.
    pub fn note_folder_delete(&self, guid: String) -> Result<(), EngineError> {
        let (http, root, params) = self.notes_context()?;
        let (folders, notes) = self.with_notes(|l| Ok((l.note_folders()?, l.notes_in(None)?)))?;
        runtime()
            .block_on(quince_icloud::notes::delete_folder_cloudkit(
                &http, &root, params, &folders, &notes, &guid,
            ))
            .map_err(failed)?;
        self.notes_reread()
    }

    /// The changes made here sent to Apple, oldest first, then Apple's Notes read and laid
    /// under whatever is still on its way, as the desktop does it.
    pub fn notes_sync(&self) -> Result<NSync, EngineError> {
        // The session and whose library it is, read in one look (see reminders_sync).
        let apple = self.apple("notes")?;
        let lock = self.library_of(&apple)?;
        runtime().block_on(async {
            let waits = apple.waiting.contains(&shared::NOTES);
            // Held by Advanced Data Protection: nothing is sent until the approval (see
            // reminders_sync).
            let report = match apple.cloudkit.as_deref() {
                Some(root) if !waits => {
                    quince_sync::queue::drain_as(&lock, shared::NOTES, &PASS, &apple.account, |p| {
                        shared::send(&lock, &apple.http, root, apple.params.clone(), p)
                    })
                    .await
                }
                _ => quince_sync::queue::Report {
                    outcome: quince_sync::queue::Outcome::Later,
                    sent: false,
                    refused: Vec::new(),
                },
            };
            let pass = self
                .pass(quince_sync::pass::NOTES, &apple, &lock, &PASS)
                .await;
            let paused =
                crate::pass::settled(&pass, "Apple hasn't offered Notes for this account.")?;
            let l = lock.lock().await;
            let (all, _) = l.note_counts().map_err(failed)?;
            let folders = l
                .note_folders()
                .map_err(failed)?
                .into_iter()
                .filter(|f| !f.is_trash())
                .count();
            let waiting = l.outbox_pending(shared::NOTES).map_err(failed)?.len();
            Ok(NSync {
                folders: count(folders),
                notes: count(all),
                waiting: count(waiting),
                refused: report.refused.into_iter().map(|(_, why)| why).collect(),
                paused,
            })
        })
    }
}

/// A Notes password held in memory, wiped when let go of. Not by a `fill(0)` of our own on drop,
/// as it once was: the compiler may leave out a write nothing reads back.
type Secret = zeroize::Zeroizing<String>;

/// The Notes passwords that opened a locked note this session, newest first: in this process's
/// memory only (never the library, the Keystore or disk), as the desktop holds them. Notes uses
/// one password for every locked note (older notes may keep an older one), so one typed opens
/// every note it locks until the app locks them again, as on iPhone.
static PASSWORDS: std::sync::Mutex<Vec<Secret>> = std::sync::Mutex::new(Vec::new());

fn passwords() -> std::sync::MutexGuard<'static, Vec<Secret>> {
    PASSWORDS
        .lock()
        .unwrap_or_else(std::sync::PoisonError::into_inner)
}

fn kept_passwords() -> Vec<Secret> {
    passwords().clone()
}

fn remember(password: &str) {
    let mut kept = passwords();
    kept.retain(|s| s.as_str() != password);
    kept.insert(0, Secret::new(password.to_string()));
}

/// Every password this session held let go of: Lock Now, the app leaving the screen, signing out.
pub(crate) fn forget_passwords() {
    passwords().clear();
}

/// A locked note's document opened with the password typed, or with none typed, with one that
/// opened a note earlier this session. A password typed is the person's answer: when it is
/// wrong they are told so, never shown the note through an older one. `None`: nothing tried
/// opens it. `open` refuses ([`quince_icloud::Error::Refused`]) only a wrong password; any
/// other failure (a record this can't read) is not hidden behind "wrong password".
fn open_with(
    typed: Option<&str>,
    kept: &[Secret],
    open: impl Fn(&str) -> quince_icloud::Result<Vec<u8>>,
) -> quince_icloud::Result<Option<Vec<u8>>> {
    let tries: Vec<&str> = match typed {
        Some(p) => vec![p],
        None => kept.iter().map(|p| p.as_str()).collect(),
    };
    for password in tries {
        match open(password) {
            Ok(plain) => return Ok(Some(plain)),
            Err(quince_icloud::Error::Refused(_)) => {}
            Err(e) => return Err(e),
        }
    }
    Ok(None)
}

/// What opening a locked note came to.
#[derive(uniffi::Enum)]
pub enum NUnlock {
    /// Opened, read only: its text and formatting, for the screen only (never stored).
    Opened { doc: NDoc },
    /// Its password is wanted: none was typed and none this session opens it, or the one typed
    /// was wrong. After a wrong one, the hint left with the password, if any, as Notes shows it.
    Password { hint: Option<String> },
}

#[uniffi::export]
impl Account {
    /// A password-locked note opened with `password`, or with none, with a password that opened
    /// a note earlier this session (asking Apple nothing when there is none). Its text is
    /// fetched from Apple each time and never written to the library: a locked note's words
    /// never reach the phone's storage. The password is kept in memory until
    /// [`Account::notes_lock_now`] or signing out.
    pub fn note_unlock(
        &self,
        guid: String,
        password: Option<String>,
    ) -> Result<NUnlock, EngineError> {
        use quince_icloud::notes::locked;
        let typed = password.map(Secret::new).filter(|p| !p.is_empty());
        let kept = kept_passwords();
        if typed.is_none() && kept.is_empty() {
            return Ok(NUnlock::Password { hint: None });
        }
        let (http, root, params) = self.notes_context()?;
        let record = runtime()
            .block_on(locked::record_cloudkit(&http, &root, params, &guid))
            .map_err(failed)?;
        let sealed = locked::sealed(&record).map_err(failed)?;
        let Some(plain) = open_with(typed.as_deref().map(String::as_str), &kept, |p| {
            locked::decrypt(&sealed, p)
        })
        .map_err(failed)?
        else {
            return Ok(NUnlock::Password {
                hint: typed.and_then(|_| locked::hint(&record)),
            });
        };
        if let Some(p) = &typed {
            remember(p);
        }
        let opened = locked::read(&plain).map_err(failed)?;
        let (n, (shared, shared_by, shared_count, shared_public)) = self.with_notes(|l| {
            let n = l.note(&guid)?.ok_or_else(gone)?;
            let meta = share_meta(l, quince_core::sharing::Place::Note, &n.guid, n.shared_by.clone());
            Ok((n, meta))
        })?;
        Ok(NUnlock::Opened {
            doc: NDoc {
                spans: spans(&opened.runs),
                guid: n.guid,
                folder_guid: n.folder_guid,
                title: n.title,
                text: opened.body,
                pinned: n.pinned,
                locked: true,
                editable: false,
                modified_at: n.modified_at,
                shared,
                shared_by,
                shared_count,
                shared_public,
            },
        })
    }

    /// The password hint left on a locked note, fetched from Apple without needing a wrong
    /// password attempt first. Returns `None` if no hint was set.
    pub fn note_lock_hint(&self, guid: String) -> Result<Option<String>, EngineError> {
        let (http, root, params) = self.notes_context()?;
        runtime()
            .block_on(quince_icloud::notes::locked::hint_cloudkit(
                &http, &root, params, &guid,
            ))
            .map_err(failed)
    }

    /// Every locked note locked again: the passwords this session held are wiped.
    pub fn notes_lock_now(&self) {
        forget_passwords();
    }
}

/// What a call to Apple's Notes needs: the client, CloudKit's address, the session's parameters.
type Apple = (reqwest::Client, String, Vec<(String, String)>);

impl Account {
    fn notes_context(&self) -> Result<Apple, EngineError> {
        let c = self.client();
        let root = c
            .session()
            .service_url("ckdatabasews")
            .ok_or_else(|| failed("Apple hasn't offered Notes for this account."))?;
        Ok((c.http().clone(), root, c.service_params()))
    }

    /// Apple's Notes read again after a folder change that reached Apple. Failing, it is not the
    /// change failing (it is made): the next sync brings the screen up to date.
    fn notes_reread(&self) -> Result<(), EngineError> {
        let apple = self.apple("notes")?;
        let lock = self.library_of(&apple)?;
        let _ = runtime().block_on(self.pass(quince_sync::pass::NOTES, &apple, &lock, &PASS));
        Ok(())
    }
}

/// A plain file name for an attachment: its own name with anything a path could be made of
/// taken out, or one made from its id. Whoever shared the note chose the name.
fn attachment_name(name: Option<&str>, id: &str) -> String {
    let clean: String = name
        .unwrap_or_default()
        .chars()
        .filter(|c| !matches!(c, '/' | '\\' | '\0') && !c.is_control())
        .collect();
    let clean = clean.trim().trim_start_matches('.').to_string();
    if clean.is_empty() {
        format!(
            "attachment-{}",
            id.chars()
                .filter(char::is_ascii_alphanumeric)
                .collect::<String>()
        )
    } else {
        clean
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn refused() -> quince_icloud::Error {
        quince_icloud::Error::Refused("That password didn’t open this note.".into())
    }

    /// The opener a note locked with `right` would be.
    fn lock(right: &'static str) -> impl Fn(&str) -> quince_icloud::Result<Vec<u8>> {
        move |p| {
            if p == right {
                Ok(b"opened".to_vec())
            } else {
                Err(refused())
            }
        }
    }

    /// A wrong password typed is answered wrong: the note never opens through a password kept
    /// from earlier, which would show it to whoever typed anything at all.
    #[test]
    fn a_wrong_password_typed_never_opens_through_a_kept_one() {
        let kept = vec![Secret::new("right".to_string())];
        assert_eq!(
            open_with(Some("guess"), &kept, lock("right")).unwrap(),
            None
        );
        assert_eq!(
            open_with(Some("right"), &[], lock("right")).unwrap(),
            Some(b"opened".to_vec())
        );
    }

    /// With nothing typed, each password kept this session is tried (older notes may keep an
    /// older one), and a note none opens asks for its own.
    #[test]
    fn kept_passwords_open_every_note_they_lock() {
        let kept = ["new", "old"].map(|p| Secret::new(p.to_string()));
        assert_eq!(
            open_with(None, &kept, lock("old")).unwrap(),
            Some(b"opened".to_vec())
        );
        assert_eq!(open_with(None, &kept, lock("other")).unwrap(), None);
        assert_eq!(open_with(None, &[], lock("old")).unwrap(), None);
    }

    /// A record this can't read is said so, never turned into "wrong password".
    #[test]
    fn a_broken_record_is_not_a_wrong_password() {
        let broken = |_: &str| -> quince_icloud::Result<Vec<u8>> {
            Err(quince_icloud::Error::Protocol("IV was 12 bytes".into()))
        };
        assert!(matches!(
            open_with(Some("pw"), &[], broken),
            Err(quince_icloud::Error::Protocol(_))
        ));
    }

    /// Compiles only for a type that wipes itself when dropped.
    fn wiped_on_drop(_: &impl zeroize::ZeroizeOnDrop) {}

    /// Lock Now leaves no password behind, and one used again moves to the front once. Both the
    /// one kept and the copy handed out to open a note wipe themselves when let go of.
    #[test]
    fn passwords_are_kept_once_and_wiped_on_lock() {
        remember("a");
        remember("b");
        remember("a");
        let handed_out = kept_passwords();
        assert_eq!(handed_out, ["a", "b"].map(|p| Secret::new(p.to_string())));
        wiped_on_drop(&handed_out[0]);
        wiped_on_drop(&passwords()[0]);
        forget_passwords();
        assert!(kept_passwords().is_empty());
    }

    /// A checklist item made of three runs (a bold word in the middle) is ticked whole, and
    /// the item on the next line is left as it was.
    #[test]
    fn a_tick_covers_the_whole_line_and_only_it() {
        let item = |length, bold| Run {
            length,
            style: Some(103),
            checked: Some(false),
            bold,
            ..Run::default()
        };
        // "Buy milk now\nCall Ada\n": runs "Buy ", "milk", " now\n", "Call Ada\n".
        let runs = vec![
            item(4, false),
            item(4, true),
            item(5, false),
            item(9, false),
        ];
        let text = "Buy milk now\nCall Ada\n";
        let ticked = tick(text, &runs, 5, true);
        assert_eq!(
            ticked.iter().map(|r| r.checked).collect::<Vec<_>>(),
            vec![Some(true), Some(true), Some(true), Some(false)]
        );
    }

    /// An attachment's name is made one plain file name: never a path, never hidden, and named
    /// from its id when nothing is left.
    #[test]
    fn an_attachment_name_is_one_plain_file_name() {
        assert_eq!(attachment_name(Some("Trip.pdf"), "A1"), "Trip.pdf");
        assert_eq!(
            attachment_name(Some("../../cookies.json"), "A1"),
            "cookies.json"
        );
        assert_eq!(attachment_name(Some("a/b\\c"), "A1"), "abc");
        assert_eq!(attachment_name(None, "AB-12"), "attachment-AB12");
        assert_eq!(attachment_name(Some(".."), "X"), "attachment-X");
    }

    /// A note in a fresh library: "Trip\n", a picture, then "Passport\nTickets", the
    /// picture's run naming it as Apple's does.
    fn library_with_picture() -> (quince_core::Library, String, Vec<Run>) {
        use quince_core::notes::{Note, NoteFolder};
        let mut l = quince_core::Library::in_memory().unwrap();
        l.put_note_folders(&[NoteFolder {
            guid: "DefaultFolder-CloudKit".into(),
            title: "Notes".into(),
            sort_order: 0,
            parent_guid: None,
            shared_by: None,
        }])
        .unwrap();
        let text = "Trip\n\u{FFFC}\nPassport\nTickets".to_string();
        let runs = vec![
            Run {
                length: 5,
                style: Some(0),
                ..Run::default()
            },
            Run {
                length: 1,
                attachment: Some("Media/pic".into()),
                ..Run::default()
            },
            Run {
                length: 17,
                ..Run::default()
            },
        ];
        l.put_notes(&[Note {
            guid: "Note/A".into(),
            folder_guid: Some("DefaultFolder-CloudKit".into()),
            title: "Trip".into(),
            snippet: None,
            body: Some(text.clone()),
            locked: false,
            pinned: false,
            created_at: None,
            modified_at: None,
            editable: true,
            etag: Some("t1".into()),
            runs: Some(serde_json::to_string(&runs).unwrap()),
            shared_by: None,
        }])
        .unwrap();
        (l, text, runs)
    }

    /// A note left open on the phone while it changes on the Mac, then typed in: both stay, as
    /// does its picture. The phone's text was saved over the Mac's, gone from every device.
    #[test]
    fn typing_in_a_note_changed_elsewhere_keeps_both() {
        let (mut l, now, _) = library_with_picture();
        let opened = now.replace("Passport\n", "");
        assert_ne!(opened, now, "the Mac added a line since");
        let typed = opened.replace("Trip\n", "Trip to Rome\n");
        save_note(&mut l, "Note/A", Some(&opened), &typed).unwrap();
        let both = now.replace("Trip\n", "Trip to Rome\n");
        assert_eq!(l.note_body("Note/A").unwrap(), Some(both.clone()));
        let runs = stored_runs(&l, "Note/A").unwrap().unwrap();
        assert!(runs.iter().any(|r| r.attachment.is_some()));
        // Typed over what is there now: saved as typed, a deletion too.
        let less = both.replace("Passport\n", "");
        save_note(&mut l, "Note/A", Some(&both), &less).unwrap();
        assert_eq!(l.note_body("Note/A").unwrap(), Some(less));
    }

    /// Formatting set on the phone is saved into the library and queued for Apple as one save
    /// of the same text, and read back as set; the picture keeps its character and its run.
    #[test]
    fn formatting_is_saved_read_back_and_keeps_text_and_attachments() {
        let (mut l, text, _) = library_with_picture();
        // "Passport" and "Tickets" made a checklist, then "Passport" bold.
        let passport = 7;
        let end = u32::try_from(text.encode_utf16().count()).unwrap();
        let check = NFormat::Style { style: Some(103) };
        format_note(&mut l, "Note/A", None, &text, passport, end, &[check]).unwrap();
        let bold = NFormat::Mark {
            mark: NMark::Bold,
            on: true,
        };
        let saved = format_note(
            &mut l,
            "Note/A",
            None,
            &text,
            passport,
            passport + 8,
            &[bold],
        )
        .unwrap();

        assert_eq!(
            l.note_body("Note/A").unwrap().as_deref(),
            Some(text.as_str())
        );
        let read = stored_runs(&l, "Note/A").unwrap().unwrap();
        assert_eq!(read, saved, "the library holds the runs answered");
        let shown = spans(&read);
        let at = |pos: u32| {
            shown
                .iter()
                .find(|s| pos >= s.start && pos < s.start + s.length)
                .unwrap()
        };
        assert_eq!(at(0).style, Some(0), "the title stays");
        assert_eq!(at(5).attachment.as_deref(), Some("Media/pic"));
        assert_eq!(at(5).length, 1);
        assert_eq!(
            (at(7).style, at(7).checked, at(7).bold),
            (Some(103), Some(false), true)
        );
        assert_eq!((at(16).style, at(16).bold), (Some(103), false));
        assert_eq!(at(end - 1).style, Some(103));

        // One save waits for Apple, with the text and the formatting, over what Apple holds.
        let waiting = l.outbox_waiting("notes", "Note/A", "save").unwrap();
        assert_eq!(waiting.len(), 1);
        let payload: serde_json::Value = serde_json::from_str(&waiting[0].payload).unwrap();
        assert_eq!(payload["body"], text);
        assert_eq!(payload["base"], text);
        let sent: Vec<Run> = serde_json::from_value(payload["runs"].clone()).unwrap();
        assert_eq!(sent, saved);
    }

    /// Formatting set as text is typed takes the text with it, carried as a save carries it:
    /// a word typed after the picture, then made italic, leaves the picture where it moved.
    #[test]
    fn formatting_saves_the_text_typed_with_it() {
        let (mut l, text, _) = library_with_picture();
        let typed = text.replace("Trip\n", "Trip to Rome\n");
        let saved = format_note(
            &mut l,
            "Note/A",
            None,
            &typed,
            5,
            12,
            &[NFormat::Mark {
                mark: NMark::Italic,
                on: true,
            }],
        )
        .unwrap();
        assert_eq!(
            l.note_body("Note/A").unwrap().as_deref(),
            Some(typed.as_str())
        );
        let shown = spans(&saved);
        let picture = shown.iter().find(|s| s.attachment.is_some()).unwrap();
        assert_eq!((picture.start, picture.length), (13, 1));
        assert!(shown
            .iter()
            .filter(|s| s.italic)
            .all(|s| s.start >= 5 && s.start + s.length <= 12));
        assert_eq!(
            shown.iter().map(|s| s.length).sum::<u32>(),
            u32::try_from(typed.encode_utf16().count()).unwrap()
        );
    }

    /// A note the phone may not rewrite (locked, or holding what can't be written back) is
    /// never formatted: nothing is saved or queued.
    #[test]
    fn a_read_only_note_is_not_formatted() {
        let (mut l, text, runs) = library_with_picture();
        let mut n = l.note("Note/A").unwrap().unwrap();
        n.editable = false;
        n.runs = Some(serde_json::to_string(&runs).unwrap());
        n.body = Some(text.clone());
        l.put_notes(&[n]).unwrap();
        let f = NFormat::Style { style: Some(1) };
        assert!(format_note(&mut l, "Note/A", None, &text, 0, 0, &[f]).is_err());
        assert!(l
            .outbox_waiting("notes", "Note/A", "save")
            .unwrap()
            .is_empty());
    }

    fn plain_span(start: u32, length: u32) -> NSpan {
        NSpan {
            start,
            length,
            style: None,
            indent: 0,
            checked: None,
            bold: false,
            italic: false,
            underline: false,
            strike: false,
            link: None,
            attachment: None,
            quote: false,
            emphasis: None,
        }
    }

    #[test]
    fn save_rich_note_persists_all_formats_and_keeps_attachments() {
        let (mut l, text, _) = library_with_picture();
        // library_with_picture() holds "Trip\n\u{FFFC}\nEnd" (10 UTF-16 units)
        let desired = vec![
            NSpan {
                style: Some(1),
                quote: true,
                bold: true,
                emphasis: Some(3),
                ..plain_span(0, 4)
            },
            NSpan {
                style: Some(103),
                indent: 2,
                checked: Some(true),
                italic: true,
                underline: true,
                strike: true,
                link: Some("https://example.com".into()),
                ..plain_span(7, 3)
            },
        ];
        let saved = save_rich_note(&mut l, "Note/A", Some(&text), &text, &desired).unwrap();
        let stored: Vec<Run> =
            serde_json::from_str(&l.note_runs("Note/A").unwrap().unwrap()).unwrap();
        assert_eq!(stored, saved);

        let shown = spans(&saved);
        assert_eq!(shown[0].style, Some(1));
        assert!(shown[0].quote && shown[0].bold);
        assert_eq!(shown[0].emphasis, Some(3));
        // Trailing newline of paragraph 0 carries paragraph attributes (style & quote), not bold.
        let nl0 = shown.iter().find(|s| s.start == 4).unwrap();
        assert_eq!(nl0.style, Some(1));
        assert!(nl0.quote && !nl0.bold);
        // Picture run is preserved untouched.
        let pic = shown.iter().find(|s| s.attachment.is_some()).unwrap();
        assert_eq!((pic.start, pic.length), (5, 1));
        // Last line carries checklist, checked, indent, marks, and link.
        let end = shown.iter().find(|s| s.start == 7).unwrap();
        assert_eq!(end.style, Some(103));
        assert_eq!(end.indent, 2);
        assert_eq!(end.checked, Some(true));
        assert!(end.italic && end.underline && end.strike);
        assert_eq!(end.link.as_deref(), Some("https://example.com"));

        // Clearing paragraph 0 back to body removes style and quote from its trailing newline too.
        let cleared = save_rich_note(&mut l, "Note/A", Some(&text), &text, &[]).unwrap();
        assert!(cleared.iter().all(|r| r.style.is_none() && !r.quote && r.emphasis.is_none() && r.link.is_none()));
        assert!(cleared.iter().any(|r| r.attachment.is_some()));
    }

    #[test]
    fn save_rich_note_works_for_newly_created_note_without_stored_runs() {
        let mut l = quince_core::Library::in_memory().unwrap();
        let guid = shared::record_note_create(&mut l, None, "Title\nBody").unwrap();
        let desired = vec![
            NSpan {
                style: Some(0),
                bold: true,
                ..plain_span(0, 5)
            },
            NSpan {
                emphasis: Some(4),
                link: Some("https://rust-lang.org".into()),
                ..plain_span(6, 4)
            },
        ];
        let saved = save_rich_note(&mut l, &guid, Some("Title\nBody"), "Title\nBody", &desired).unwrap();
        let stored: Vec<Run> =
            serde_json::from_str(&l.note_runs(&guid).unwrap().unwrap()).unwrap();
        assert_eq!(stored, saved);
        assert!(stored.iter().any(|r| r.style == Some(0) && r.bold));
        assert!(stored.iter().any(|r| r.emphasis == Some(4) && r.link.as_deref() == Some("https://rust-lang.org")));
        assert!(!l.outbox_waiting("notes", &guid, "save").unwrap().is_empty());
    }
}
