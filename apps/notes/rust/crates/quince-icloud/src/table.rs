//! A Notes table, read from the attachment that holds it.
//!
//! A table is an `Attachment` record of type `com.apple.notes.table` whose
//! `MergeableDataEncrypted` is a versioned CRDT document (gzip or zlib, then protobuf):
//!
//! - `Document{2: Version{3: data}}`; `data` is `{3: object*, 4: key*, 5: type*, 6: uuid*}`.
//! - Object 0 is a custom object of type `com.apple.notes.ICTable` whose entries name, by
//!   object index, `crRows`, `crColumns` and `cellColumns`.
//! - `crRows` and `crColumns` are ordered sets (object kind 16): a list of elements — each an
//!   index and a uuid — and a dictionary from each element's own `NSUUID` object to the row's
//!   or column's `NSUUID` object. The elements in index order are the rows (or columns) in
//!   reading order.
//! - `cellColumns` is a dictionary: column object → dictionary: row object → a text object
//!   (kind 10) whose field 2 is the cell's text. A cell never typed in may be missing; it is
//!   empty.
//!
//! Measured on tables made on a phone and on icloud.com: a 2×2 never typed in, and an 11×2
//! with text in its cells, read back exactly as Notes shows them.

use std::collections::HashMap;

/// The attachment type a table is.
pub const UTI: &str = "com.apple.notes.table";

/// Where a table is kept in the library, by attachment id: its `MergeableDataEncrypted` as
/// Apple sent it, not the cells read from it, so a table kept before a fix to this reader is
/// read by the fixed one (#289: cells stayed empty after the update until signing out).
#[must_use]
pub fn state_key(id: &str) -> String {
    format!("notes.table.{id}")
}

/// A table's cells, read now from what the last pass kept; `None` when nothing readable is
/// kept. Cells an older Skykeep kept already read (JSON) are not base64 and so read as
/// `None`: the table is asked of Apple again and kept as it sends it.
#[must_use]
pub fn stored(library: &quince_core::Library, id: &str) -> Option<Vec<Vec<String>>> {
    library
        .state(&state_key(id))
        .ok()
        .flatten()
        .filter(|s| !s.is_empty())
        .and_then(|s| cells_from_base64(&s))
}

fn varint(b: &[u8], mut at: usize) -> Option<(u64, usize)> {
    let mut v = 0u64;
    for shift in 0..10 {
        let byte = *b.get(at)?;
        at += 1;
        v |= u64::from(byte & 0x7f) << (shift * 7);
        if byte & 0x80 == 0 {
            return Some((v, at));
        }
    }
    None
}

#[derive(Clone, Copy)]
enum Wire<'a> {
    Int(u64),
    Bytes(&'a [u8]),
}

fn fields(b: &[u8]) -> Option<Vec<(u64, Wire<'_>)>> {
    let mut out = Vec::new();
    let mut at = 0;
    while at < b.len() {
        let (key, next) = varint(b, at)?;
        at = next;
        match key & 7 {
            0 => {
                let (v, next) = varint(b, at)?;
                at = next;
                out.push((key >> 3, Wire::Int(v)));
            }
            2 => {
                let (n, next) = varint(b, at)?;
                let end = next.checked_add(usize::try_from(n).ok()?)?;
                out.push((key >> 3, Wire::Bytes(b.get(next..end)?)));
                at = end;
            }
            1 => at = at.checked_add(8).filter(|&e| e <= b.len())?,
            5 => at = at.checked_add(4).filter(|&e| e <= b.len())?,
            _ => return None,
        }
    }
    Some(out)
}

fn bytes<'a, 'f>(fs: &'f [(u64, Wire<'a>)], tag: u64) -> impl Iterator<Item = &'a [u8]> + 'f {
    fs.iter().filter_map(move |(t, w)| match (t, w) {
        (t, Wire::Bytes(b)) if *t == tag => Some(*b),
        _ => None,
    })
}

/// The version of a table's document that holds the table, and its place among them: the last
/// with any data. A document may keep more than one (field 2 of the top): a table made on a
/// newer phone was measured with an empty first version and the table in the second, which a
/// reader of the first alone took for no table at all.
fn live_version(document: &[u8]) -> Option<(usize, &[u8])> {
    let top = fields(document)?;
    let found = bytes(&top, 2)
        .enumerate()
        .filter(|(_, v)| {
            fields(v)
                .and_then(|f| bytes(&f, 3).next().map(|d| !d.is_empty()))
                .unwrap_or(false)
        })
        .last();
    found
}

fn int(fs: &[(u64, Wire<'_>)], tag: u64) -> Option<u64> {
    fs.iter().find_map(|(t, w)| match (t, w) {
        (t, Wire::Int(v)) if *t == tag => Some(*v),
        _ => None,
    })
}

/// An object id's object index, where it is one (field 6).
fn object_index(id: &[u8]) -> Option<usize> {
    usize::try_from(int(&fields(id)?, 6)?).ok()
}

/// A table's data, inflated — within a ceiling: a shared note's table is whoever shared it's
/// to write, and a bomb is refused rather than read into memory (crate::bounded).
fn inflate(data: &[u8]) -> Option<Vec<u8>> {
    use crate::bounded::{gunzip, MOST_INFLATED};
    use std::io::Read;
    if data.starts_with(&[0x1f, 0x8b]) {
        return gunzip(data, MOST_INFLATED);
    }
    // Zlib, or (when it is not) bare bytes. One that is zlib but too large is refused, not
    // taken for bare bytes.
    let mut out = Vec::new();
    match flate2::read::ZlibDecoder::new(data)
        .take(MOST_INFLATED + 1)
        .read_to_end(&mut out)
    {
        Ok(_) if out.len() as u64 > MOST_INFLATED => None,
        Ok(_) => Some(out),
        Err(_) => Some(data.to_vec()),
    }
}

/// What a cell is keyed by; see [`Doc::who`].
#[derive(Clone, Copy, PartialEq, Eq, Hash)]
enum Who {
    Uuid(usize),
    Object(usize),
}

/// A table as rows × columns of text objects; see [`Doc::grid`].
struct Grid {
    rows: usize,
    columns: usize,
    cells: HashMap<(usize, usize), usize>,
}

struct Doc<'a> {
    objects: Vec<&'a [u8]>,
    keys: Vec<String>,
    uuids: Vec<&'a [u8]>,
}

impl<'a> Doc<'a> {
    /// An object's kind (its one field's number) and payload.
    fn object(&self, i: usize) -> Option<(u64, &'a [u8])> {
        let fs = fields(self.objects.get(i)?)?;
        match fs.first()? {
            (kind, Wire::Bytes(b)) => Some((*kind, *b)),
            _ => None,
        }
    }

    /// A custom object's entries: key name → the object id's bytes.
    fn custom(&self, i: usize) -> Option<HashMap<String, &'a [u8]>> {
        let (kind, body) = self.object(i)?;
        if kind != 13 {
            return None;
        }
        let mut out = HashMap::new();
        for entry in bytes(&fields(body)?, 3) {
            let e = fields(entry)?;
            let key = usize::try_from(int(&e, 1)?).ok()?;
            let value = bytes(&e, 2).next()?;
            out.insert(self.keys.get(key)?.clone(), value);
        }
        Some(out)
    }

    /// A dictionary object (kind 6, or a dictionary message itself): object → object.
    fn dictionary(body: &[u8]) -> Option<HashMap<usize, usize>> {
        Some(Self::entries(body)?.into_iter().collect())
    }

    /// A dictionary's entries as written, in order, a key that comes again included.
    fn entries(body: &[u8]) -> Option<Vec<(usize, usize)>> {
        let mut out = Vec::new();
        for element in bytes(&fields(body)?, 1) {
            let e = fields(element)?;
            let (Some(k), Some(v)) = (bytes(&e, 1).next(), bytes(&e, 2).next()) else {
                continue;
            };
            if let (Some(k), Some(v)) = (object_index(k), object_index(v)) {
                out.push((k, v));
            }
        }
        Some(out)
    }

    /// The `NSUUID` object holding each uuid.
    /// Where two objects hold the same uuid, the later one.
    fn uuid_objects(&self) -> HashMap<&'a [u8], usize> {
        let mut held: Vec<(usize, usize)> = self.uuid_at().into_iter().collect();
        held.sort_unstable();
        held.into_iter()
            .filter_map(|(i, at)| Some((*self.uuids.get(at)?, i)))
            .collect()
    }

    /// Every `NSUUID` object, and the place among the document's uuids of the one it holds.
    fn uuid_at(&self) -> HashMap<usize, usize> {
        let mut out = HashMap::new();
        for i in 0..self.objects.len() {
            if let Some(entries) = self.custom(i) {
                if let Some(at) = entries
                    .get("UUIDIndex")
                    .and_then(|id| int(&fields(id)?, 2).or_else(|| int(&fields(id)?, 1)))
                    .and_then(|at| usize::try_from(at).ok())
                    .filter(|&at| at < self.uuids.len())
                {
                    out.insert(i, at);
                }
            }
        }
        out
    }

    /// An ordered set's members, in order: each one's element object and its identity (the
    /// object the element maps to; the element itself when it maps to none).
    fn ordered_pairs(
        &self,
        i: usize,
        by_uuid: &HashMap<&[u8], usize>,
    ) -> Option<Vec<(usize, usize)>> {
        let (_, body) = self.object(i)?;
        let top = fields(body)?;
        let array = fields(bytes(&top, 1).next()?)?;
        let list = fields(bytes(&array, 1).next()?)?;
        let mut elements: Vec<(u64, &[u8])> = Vec::new();
        for element in bytes(&list, 2) {
            let e = fields(element)?;
            elements.push((int(&e, 1).unwrap_or(0), bytes(&e, 2).next()?));
        }
        elements.sort_by_key(|(at, _)| *at);
        let mut members: HashMap<usize, usize> = HashMap::new();
        for d in bytes(&array, 2) {
            members.extend(Self::dictionary(d)?);
        }
        Some(
            elements
                .into_iter()
                .filter_map(|(_, u)| {
                    let own = *by_uuid.get(u)?;
                    Some((own, members.get(&own).copied().unwrap_or(own)))
                })
                .collect(),
        )
    }

    /// What an object stands for when the table keys a cell by it: the uuid an `NSUUID`
    /// object holds — two objects may hold the same one — or, for any other object, itself.
    fn who(&self, i: usize, uuid_at: &HashMap<usize, usize>) -> Who {
        uuid_at.get(&i).map_or(Who::Object(i), |&u| Who::Uuid(u))
    }

    /// The document as a grid: how many rows and columns, and each cell's text object by
    /// (row, column).
    ///
    /// Read as `apple_cloud_notes_parser` reads one: a row (or column) is found in `cellColumns`
    /// by the uuid of its identity or of its element, and every entry counts (a column or row
    /// named twice gives its cells from both). A cell keyed by identity wins over one keyed by
    /// element.
    /// #289: a table whose two added columns read empty in the rows made before them, and
    /// whole in the row made after, where the reader matched identity objects alone.
    fn grid(&self) -> Option<Grid> {
        let root = self.custom(0)?;
        let at = |name: &str| root.get(name).and_then(|id| object_index(id));
        let by_uuid = self.uuid_objects();
        let uuid_at = self.uuid_at();
        // Where each identity and each element sits; identities first, so an element that is
        // also some member's identity is read as that member.
        let place = |pairs: Vec<(usize, usize)>| {
            let mut out: HashMap<Who, (usize, bool)> = HashMap::new();
            for (n, &(element, _)) in pairs.iter().enumerate() {
                out.insert(self.who(element, &uuid_at), (n, false));
            }
            for (n, &(_, identity)) in pairs.iter().enumerate() {
                out.insert(self.who(identity, &uuid_at), (n, true));
            }
            (pairs.len(), out)
        };
        let (rows, row_at) = place(self.ordered_pairs(at("crRows")?, &by_uuid)?);
        let (columns, column_at) = place(self.ordered_pairs(at("crColumns")?, &by_uuid)?);
        let (_, cells_body) = self.object(at("cellColumns")?)?;
        let mut cells: HashMap<(usize, usize), (usize, bool)> = HashMap::new();
        for (column, inner) in Self::entries(cells_body)? {
            let Some(&(c, column_named)) = column_at.get(&self.who(column, &uuid_at)) else {
                continue;
            };
            let Some(entries) = self.object(inner).and_then(|(_, b)| Self::entries(b)) else {
                continue;
            };
            for (row, cell) in entries {
                let Some(&(r, row_named)) = row_at.get(&self.who(row, &uuid_at)) else {
                    continue;
                };
                let named = column_named && row_named;
                match cells.get(&(r, c)) {
                    Some(&(_, true)) if !named => {}
                    _ => {
                        cells.insert((r, c), (cell, named));
                    }
                }
            }
        }
        Some(Grid {
            rows,
            columns,
            cells: cells
                .into_iter()
                .map(|(at, (cell, _))| (at, cell))
                .collect(),
        })
    }

    fn text(&self, i: usize) -> String {
        self.object(i)
            .filter(|(kind, _)| *kind == 10)
            .and_then(|(_, body)| fields(body))
            .and_then(|fs| {
                bytes(&fs, 2)
                    .next()
                    .map(|b| String::from_utf8_lossy(b).into_owned())
            })
            .unwrap_or_default()
    }
}

fn put_varint(mut v: u64, out: &mut Vec<u8>) {
    loop {
        let byte = (v & 0x7f) as u8;
        v >>= 7;
        if v == 0 {
            out.push(byte);
            return;
        }
        out.push(byte | 0x80);
    }
}

/// `message` with the `nth` length-delimited field `tag` replaced by `payload`, every other
/// byte copied through. `None` when there is no such field.
fn splice(message: &[u8], tag: u64, nth: usize, payload: &[u8]) -> Option<Vec<u8>> {
    let mut out = Vec::with_capacity(message.len() + payload.len());
    let (mut at, mut seen, mut done) = (0usize, 0usize, false);
    while at < message.len() {
        let start = at;
        let (key, next) = varint(message, at)?;
        at = next;
        match key & 7 {
            0 => at = varint(message, at)?.1,
            2 => {
                let (n, next) = varint(message, at)?;
                let end = next.checked_add(usize::try_from(n).ok()?)?;
                message.get(next..end)?;
                if key >> 3 == tag && !done {
                    if seen == nth {
                        put_varint(key, &mut out);
                        put_varint(payload.len() as u64, &mut out);
                        out.extend_from_slice(payload);
                        done = true;
                        at = end;
                        continue;
                    }
                    seen += 1;
                }
                at = end;
            }
            1 => at = at.checked_add(8).filter(|&e| e <= message.len())?,
            5 => at = at.checked_add(4).filter(|&e| e <= message.len())?,
            _ => return None,
        }
        out.extend_from_slice(message.get(start..at)?);
    }
    done.then_some(out)
}

/// Where a cell's text lives: the index of its text object among the document's objects.
fn cell_object(document: &[u8], row: usize, column: usize) -> Option<usize> {
    let version = fields(live_version(document)?.1)?;
    let data = fields(bytes(&version, 3).next()?)?;
    let doc = Doc {
        objects: bytes(&data, 3).collect(),
        keys: bytes(&data, 4)
            .map(|k| String::from_utf8_lossy(k).into_owned())
            .collect(),
        uuids: bytes(&data, 6).collect(),
    };
    let grid = doc.grid()?;
    if row >= grid.rows || column >= grid.columns {
        return None;
    }
    let cell = *grid.cells.get(&(row, column))?;
    // A text object, as a cell's is.
    (doc.object(cell)?.0 == 10).then_some(cell)
}

/// Who makes a cell edit, and when: what a phone stamps into the records an edit writes.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct CellEditor {
    /// This installation's replica id: the uuid it signs text with, the same every run (the
    /// app keeps it in the library as `documents.writer`; see `topotext::set_writer`).
    pub replica: [u8; 16],
    /// Unix seconds, for the new attribute run's field 13.
    pub unix_seconds: u64,
    /// The paragraph uuid a cell gets when it has no run to take one from (a cell never
    /// typed in). A phone gives such a cell a fresh one.
    pub paragraph: [u8; 16],
}

impl CellEditor {
    /// This installation, now.
    #[must_use]
    pub fn this_installation() -> Self {
        Self {
            replica: crate::topotext::writer_bytes(),
            unix_seconds: std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .map_or(0, |d| d.as_secs()),
            paragraph: *uuid::Uuid::new_v4().as_bytes(),
        }
    }
}

/// The table's document with one cell's text changed, by this installation, now. See
/// [`with_cell_by`].
#[must_use]
pub fn with_cell(document: &[u8], row: usize, column: usize, text: &str) -> Option<Vec<u8>> {
    with_cell_by(
        document,
        row,
        column,
        text,
        &CellEditor::this_installation(),
    )
}

/// The table's document with one cell's text changed, written the way a phone writes it
/// (measured; docs/notes-tables-crdt.md):
///
/// - The table's writer list (data field 7) is a map from writer uuid to its clocks (next
///   character, next timestamp), kept **sorted by uuid**, and a writer number in any text of
///   the table is its 1-based place in that sorted list. An editor new to the table goes in
///   at its sorted place, and every text in the table is renumbered to match — the step whose
///   absence (appending instead) made Apple read the phone's own characters as another
///   writer's, and keep both copies.
/// - The cell's merge records: what was typed is a substring under the editor's number with
///   its next character clock; what was removed is marked deleted (never dropped) and stamped
///   with the editor's next timestamp. The cached string is the new text.
/// - The cell's attribute runs: what was typed gets a run of its own, patterned on the run
///   beside it (so its paragraph style and uuid carry on), stamped with the time in Unix
///   seconds at field 13; a cell never typed in gets `{1: n, 2: {9: paragraph uuid}, 13: t}`.
/// - An empty data field 2, which every document a phone has edited carries.
///
/// The version vector (data field 1), the uuid list (field 6) and every other object are left
/// as they are: a phone's text-only edit was measured leaving them untouched. Nor is the
/// record's `ReplicaIDToNotesVersionDataEncrypted` the document's business: it is an
/// account-wide list of devices, identical on every record, that no edit changes.
///
/// Refused (`None`) for anything this cannot do exactly: a writer list that is not sorted (a
/// document an earlier build of this app wrote), records or runs that would not re-encode
/// byte for byte as Apple wrote them, an object of a kind this does not know when texts must
/// be renumbered, or a result that does not read back as the same table with that one cell
/// changed.
#[must_use]
pub fn with_cell_by(
    document: &[u8],
    row: usize,
    column: usize,
    text: &str,
    editor: &CellEditor,
) -> Option<Vec<u8>> {
    let before = cells(document)?;
    let cell = cell_object(document, row, column)?;
    let (version_at, version_bytes) = live_version(document)?;
    let version = fields(version_bytes)?;
    let data_bytes = bytes(&version, 3).next()?;
    let data = fields(data_bytes)?;

    let mut writers = TableWriters::read(bytes(&data, 7).next()?)?;
    let object = bytes(&data, 3).nth(cell)?;
    let mut cell_text = CellText::read(bytes(&fields(object)?, 10).next()?)?;
    let old: Vec<u16> = cell_text.text.encode_utf16().collect();
    let new: Vec<u16> = text.encode_utf16().collect();
    if old == new {
        return Some(document.to_vec());
    }
    let prefix = old.iter().zip(&new).take_while(|(a, b)| a == b).count();
    let suffix = old[prefix..]
        .iter()
        .rev()
        .zip(new[prefix..].iter().rev())
        .take_while(|(a, b)| a == b)
        .count();
    let from = prefix as u64;
    let removed = (old.len() - prefix - suffix) as u64;
    let inserted = (new.len() - prefix - suffix) as u64;

    // The editor's number, and — when it is new to the table and sorts before writers
    // already there — every text renumbered to keep each character with its writer.
    let (me, shift_from) = writers.own(editor.replica);
    let mut objects: Vec<Vec<u8>> = Vec::new();
    for o in bytes(&data, 3) {
        objects.push(match shift_from {
            Some(from) => renumber_object(o, from)?,
            None => o.to_vec(),
        });
    }
    if let Some(from) = shift_from {
        cell_text.renumber(from);
    }

    cell_text.edit(&mut writers, me, from, removed, inserted, editor)?;
    cell_text.text = text.to_owned();
    let string = bytes(&fields(&objects[cell])?, 10).next()?.to_vec();
    let new_string = cell_text.encode(&string)?;
    objects[cell] = splice(&objects[cell], 10, 0, &new_string)?;

    let mut new_data = Vec::with_capacity(data_bytes.len() + 128);
    let mut object_n = 0usize;
    let has_two = data.iter().any(|(t, _)| *t == 2);
    for (tag, raw) in raw_fields(data_bytes)? {
        match tag {
            1 => {
                new_data.extend_from_slice(raw);
                if !has_two {
                    put_len(2, &[], &mut new_data);
                }
            }
            3 => {
                put_len(3, objects.get(object_n)?, &mut new_data);
                object_n += 1;
            }
            7 => put_len(7, &writers.encode(), &mut new_data),
            _ => new_data.extend_from_slice(raw),
        }
    }
    let new_version = splice(version_bytes, 3, 0, &new_data)?;
    let out = splice(document, 2, version_at, &new_version)?;

    // It reads back as the same table with that one cell changed.
    let mut expected = before;
    *expected.get_mut(row)?.get_mut(column)? = text.to_owned();
    (cells(&out)? == expected).then_some(out)
}

/// The end marker's character clock.
const END_CLOCK: u64 = 0xFFFF_FFFF;

/// The table's writer list (data field 7): `{1: {1: uuid, 2: {1: next character},
/// 2: {1: next timestamp}}, …}`, sorted by uuid. A text's writer number is a 1-based place in
/// it.
#[derive(Debug, Clone, PartialEq, Eq)]
struct TableWriters(Vec<([u8; 16], Vec<u64>)>);

impl TableWriters {
    /// The list, proven to be in the order Apple keeps it. Accepts empty clock submessages
    /// (`12 00`), which iCloud Notes Web writes for clock value `0`.
    fn read(list: &[u8]) -> Option<Self> {
        let mut out = Vec::new();
        for (tag, entry) in fields(list)? {
            let (1, Wire::Bytes(entry)) = (tag, entry) else {
                return None;
            };
            let mut uuid = None;
            let mut clocks = Vec::new();
            for (tag, value) in fields(entry)? {
                match (tag, value) {
                    (1, Wire::Bytes(u)) if uuid.is_none() => {
                        uuid = Some(<[u8; 16]>::try_from(u).ok()?);
                    }
                    (2, Wire::Bytes(c)) => {
                        let cf = fields(c)?;
                        match cf.as_slice() {
                            [] => clocks.push(0),
                            [(1, Wire::Int(v))] => clocks.push(*v),
                            _ => return None,
                        }
                    }
                    _ => return None,
                }
            }
            out.push((uuid?, clocks));
        }
        let writers = Self(out);
        let sorted = writers.0.windows(2).all(|w| w[0].0 < w[1].0);
        sorted.then_some(writers)
    }

    fn encode(&self) -> Vec<u8> {
        let mut list = Vec::new();
        for (uuid, clocks) in &self.0 {
            let mut entry = Vec::new();
            put_len(1, uuid, &mut entry);
            for c in clocks {
                let mut clock = Vec::new();
                put_int(1, *c, &mut clock);
                put_len(2, &clock, &mut entry);
            }
            put_len(1, &entry, &mut list);
        }
        list
    }

    /// The editor's 1-based number. One new to the list goes in at its sorted place, clocks
    /// at zero; then every number from that place up moves up one, and that place is
    /// answered too (`None` when nothing moves).
    fn own(&mut self, replica: [u8; 16]) -> (u64, Option<u64>) {
        let (at, shift) = match self.0.binary_search_by(|(u, _)| u.cmp(&replica)) {
            Ok(at) => (at, None),
            Err(at) => {
                self.0.insert(at, (replica, vec![0, 0]));
                let moved = at + 1 < self.0.len();
                (at, moved.then_some(at as u64 + 1))
            }
        };
        while self.0[at].1.len() < 2 {
            self.0[at].1.push(0);
        }
        (at as u64 + 1, shift)
    }

    /// Take `n` characters (`which` 0) or timestamps (`which` 1) from writer `me`'s clock.
    fn take(&mut self, me: u64, which: usize, n: u64) -> Option<u64> {
        let clock = self
            .0
            .get_mut(usize::try_from(me.checked_sub(1)?).ok()?)?
            .1
            .get_mut(which)?;
        let at = *clock;
        *clock += n;
        Some(at)
    }
}

/// One substring of a table text's merge records: `{1: id, 2: length, 3: timestamp,
/// 4: deleted, 5: next}`, where an id and a timestamp are `{1: writer, 2: clock}`.
#[derive(Debug, Clone, PartialEq, Eq)]
struct Piece {
    id: (u64, u64),
    length: u64,
    stamp: (u64, u64),
    deleted: bool,
}

fn pair_of(b: &[u8]) -> Option<(u64, u64)> {
    let f = fields(b)?;
    if f.iter()
        .any(|(t, w)| !matches!((t, w), (1 | 2, Wire::Int(_))))
    {
        return None;
    }
    Some((int(&f, 1).unwrap_or(0), int(&f, 2).unwrap_or(0)))
}

fn put_pair(tag: u64, (a, b): (u64, u64), out: &mut Vec<u8>) {
    let mut m = Vec::new();
    put_int(1, a, &mut m);
    put_int(2, b, &mut m);
    put_len(tag, &m, out);
}

/// A text's merge records, refused unless they are one chain from the start marker to the
/// end marker, in reading order, that re-encodes byte for byte.
fn read_pieces(text: &[u8]) -> Option<Vec<Piece>> {
    let mut pieces = Vec::new();
    let mut original = Vec::new();
    for (i, raw) in bytes(&fields(text)?, 3).enumerate() {
        put_len(3, raw, &mut original);
        let mut p = Piece {
            id: (0, 0),
            length: 0,
            stamp: (0, 0),
            deleted: false,
        };
        let mut next = None;
        for (tag, value) in fields(raw)? {
            match (tag, value) {
                (1, Wire::Bytes(b)) => p.id = pair_of(b)?,
                (2, Wire::Int(v)) => p.length = v,
                (3, Wire::Bytes(b)) => p.stamp = pair_of(b)?,
                (4, Wire::Int(v)) => p.deleted = v != 0,
                (5, Wire::Int(v)) if next.is_none() => next = Some(v),
                _ => return None,
            }
        }
        if next.is_some_and(|n| n != i as u64 + 1) {
            return None;
        }
        pieces.push(p);
    }
    let n = pieces.len();
    if n < 2
        || pieces[0].id != (0, 0)
        || pieces[0].length != 0
        || pieces[n - 1].id != (0, END_CLOCK)
        || pieces[n - 1].length != 0
    {
        return None;
    }
    (encode_pieces(&pieces) == original).then_some(pieces)
}

fn encode_pieces(pieces: &[Piece]) -> Vec<u8> {
    let mut out = Vec::new();
    let last = pieces.len().saturating_sub(1);
    for (i, p) in pieces.iter().enumerate() {
        let mut m = Vec::new();
        put_pair(1, p.id, &mut m);
        put_int(2, p.length, &mut m);
        put_pair(3, p.stamp, &mut m);
        if p.deleted {
            put_int(4, 1, &mut m);
        }
        if i != last {
            put_int(5, i as u64 + 1, &mut m);
        }
        put_len(3, &m, &mut out);
    }
    out
}

/// Writer numbers from `from` up moved up one, in a run of pieces. Number 0 (the markers)
/// is nobody's and stays.
fn renumber_pieces(pieces: &mut [Piece], from: u64) {
    for p in pieces {
        if p.id.0 >= from {
            p.id.0 += 1;
        }
        if p.stamp.0 >= from {
            p.stamp.0 += 1;
        }
    }
}

/// A text message with its merge records replaced, every other field where it was.
fn with_pieces(text: &[u8], pieces: &[Piece]) -> Option<Vec<u8>> {
    let mut out = Vec::with_capacity(text.len() + 16);
    let mut wrote = false;
    for (tag, raw) in raw_fields(text)? {
        match tag {
            3 if !wrote => {
                out.extend(encode_pieces(pieces));
                wrote = true;
            }
            3 => {}
            _ => out.extend_from_slice(raw),
        }
    }
    wrote.then_some(out)
}

/// A text message renumbered (see [`renumber_pieces`]).
fn renumber_text(text: &[u8], from: u64) -> Option<Vec<u8>> {
    let mut pieces = read_pieces(text)?;
    renumber_pieces(&mut pieces, from);
    with_pieces(text, &pieces)
}

/// A table object with the writer numbers in its texts renumbered: a cell's text (kind 10)
/// and an ordered set's (kind 16, at 1 → 1 → 1). Objects that hold no text — registers
/// (1), dictionaries (6), custom objects (13) — are kept as they are; any other kind is one
/// this does not know, and refused.
fn renumber_object(object: &[u8], from: u64) -> Option<Vec<u8>> {
    let of = fields(object)?;
    let [(kind, Wire::Bytes(body))] = of.as_slice() else {
        return None;
    };
    match kind {
        1 | 6 | 13 => Some(object.to_vec()),
        10 => splice(object, 10, 0, &renumber_text(body, from)?),
        16 => {
            let array = bytes(&fields(body)?, 1).next()?;
            let string_array = bytes(&fields(array)?, 1).next()?;
            let text = bytes(&fields(string_array)?, 1).next()?;
            let string_array = splice(string_array, 1, 0, &renumber_text(text, from)?)?;
            let array = splice(array, 1, 0, &string_array)?;
            splice(object, 16, 0, &splice(body, 1, 0, &array)?)
        }
        _ => None,
    }
}

/// A cell's text object, as far as an edit touches it: the cached text, its merge records in
/// reading order, and its attribute runs. Every other field is copied through.
struct CellText {
    text: String,
    pieces: Vec<Piece>,
    runs: Vec<Vec<u8>>,
}

fn run_units(run: &[u8]) -> Option<u64> {
    int(&fields(run)?, 1)
}

impl CellText {
    /// A cell's text, refused unless its records read (see [`read_pieces`]) and agree with
    /// its text, and its runs cover the text exactly.
    fn read(object: &[u8]) -> Option<Self> {
        let f = fields(object)?;
        // A writer list inside the text: no phone writes one in a table.
        if bytes(&f, 4).next().is_some() {
            return None;
        }
        let text = String::from_utf8(bytes(&f, 2).next()?.to_vec()).ok()?;
        let pieces = read_pieces(object)?;
        let runs: Vec<Vec<u8>> = bytes(&f, 5).map(<[u8]>::to_vec).collect();
        let units = text.encode_utf16().count() as u64;
        let live: u64 = pieces.iter().filter(|p| !p.deleted).map(|p| p.length).sum();
        let covered = runs.iter().map(|r| run_units(r)).sum::<Option<u64>>()?;
        (live == units && covered == units).then_some(Self { text, pieces, runs })
    }

    fn renumber(&mut self, from: u64) {
        renumber_pieces(&mut self.pieces, from);
    }

    /// The object with this text, these records and these runs in the places the old ones
    /// held; every other field as it was.
    fn encode(&self, original: &[u8]) -> Option<Vec<u8>> {
        let mut runs = Vec::new();
        for r in &self.runs {
            put_len(5, r, &mut runs);
        }
        let mut out = Vec::with_capacity(original.len() + 64);
        let (mut wrote_pieces, mut wrote_runs) = (false, false);
        for (tag, raw) in raw_fields(original)? {
            match tag {
                2 => put_len(2, self.text.as_bytes(), &mut out),
                3 if !wrote_pieces => {
                    out.extend(encode_pieces(&self.pieces));
                    wrote_pieces = true;
                }
                5 if !wrote_runs => {
                    out.extend_from_slice(&runs);
                    wrote_runs = true;
                }
                3 | 5 => {}
                _ => out.extend_from_slice(raw),
            }
        }
        // A cell never typed in has no runs; they go after its records, where a phone puts
        // them.
        if !wrote_runs {
            out.extend_from_slice(&runs);
        }
        wrote_pieces.then_some(out)
    }

    /// `removed` units at `from` replaced by `inserted` new ones, by writer `me`, in the
    /// records and the runs.
    fn edit(
        &mut self,
        writers: &mut TableWriters,
        me: u64,
        from: u64,
        removed: u64,
        inserted: u64,
        editor: &CellEditor,
    ) -> Option<()> {
        if removed > 0 {
            delete_pieces_range(&mut self.pieces, writers, me, from, removed)?;
        }
        if inserted > 0 {
            insert_piece_at(&mut self.pieces, writers, me, from, inserted)?;
        }
        self.runs = edit_runs(&self.runs, from, removed, inserted, editor)?;
        Some(())
    }
}

/// Split `pieces` so live offset `at` falls between two pieces.
fn split_pieces_at(pieces: &mut Vec<Piece>, at: u64) {
    let mut offset = 0;
    for i in 0..pieces.len() {
        if pieces[i].deleted {
            continue;
        }
        let len = pieces[i].length;
        if offset < at && at < offset + len {
            let keep = at - offset;
            let mut tail = pieces[i].clone();
            tail.id.1 += keep;
            tail.length -= keep;
            pieces[i].length = keep;
            pieces.insert(i + 1, tail);
            return;
        }
        offset += len;
    }
}

/// Mark `removed` live units starting at `from` deleted (never dropped), stamped with the
/// editor's next timestamp clock.
fn delete_pieces_range(
    pieces: &mut Vec<Piece>,
    writers: &mut TableWriters,
    me: u64,
    from: u64,
    removed: u64,
) -> Option<()> {
    let stamp = (me, writers.take(me, 1, 1)?);
    split_pieces_at(pieces, from);
    split_pieces_at(pieces, from + removed);
    let mut offset = 0;
    for p in pieces {
        if p.deleted {
            continue;
        }
        if offset >= from && offset + p.length <= from + removed && p.length > 0 {
            p.deleted = true;
            p.stamp = stamp;
        }
        offset += p.length;
    }
    Some(())
}

/// Insert `inserted` live units at live offset `from` with fresh character & timestamp clocks.
fn insert_piece_at(
    pieces: &mut Vec<Piece>,
    writers: &mut TableWriters,
    me: u64,
    from: u64,
    inserted: u64,
) -> Option<()> {
    split_pieces_at(pieces, from);
    let mut offset = 0;
    let mut place = pieces.len().saturating_sub(1);
    for (i, p) in pieces.iter().enumerate().skip(1) {
        if offset == from {
            place = i;
            break;
        }
        if !p.deleted {
            offset += p.length;
        }
    }
    let clock = writers.take(me, 0, inserted)?;
    let stamp = writers.take(me, 1, 1)?;
    pieces.insert(
        place,
        Piece {
            id: (me, clock),
            length: inserted,
            stamp: (me, stamp),
            deleted: false,
        },
    );
    Some(())
}

/// `run` with field `tag` set to `value` (a varint), in its place or appended.
fn with_run_int(run: &[u8], tag: u64, value: u64) -> Option<Vec<u8>> {
    let mut out = Vec::with_capacity(run.len() + 6);
    let mut set = false;
    for (t, raw) in raw_fields(run)? {
        if t == tag {
            if !set {
                put_int(tag, value, &mut out);
                set = true;
            }
        } else {
            out.extend_from_slice(raw);
        }
    }
    if !set {
        put_int(tag, value, &mut out);
    }
    Some(out)
}

/// A cell's attribute runs after an edit, as a phone leaves them: what was removed cut out
/// of the runs it fell in, and what was typed a run of its own at its place, patterned on
/// the run before it (else the one after), so the paragraph style and its uuid carry on, and
/// stamped with the time (field 13). With no run to pattern on (a cell never typed in) it is
/// `{1: n, 2: {9: paragraph uuid}, 13: t}`.
fn edit_runs(
    runs: &[Vec<u8>],
    from: u64,
    removed: u64,
    inserted: u64,
    editor: &CellEditor,
) -> Option<Vec<Vec<u8>>> {
    let end = from + removed;
    // (pattern, length), and where the new run goes with what it is patterned on.
    let mut out: Vec<(Vec<u8>, u64)> = Vec::with_capacity(runs.len() + 2);
    let mut slot: Option<(usize, Vec<u8>)> = None;
    let mut cursor = 0u64;
    for run in runs {
        let len = run_units(run)?;
        let (start, stop) = (cursor, cursor + len);
        cursor = stop;
        let head = from.saturating_sub(start).min(len);
        let tail = stop.saturating_sub(end).min(len);
        if head + tail > len {
            return None;
        }
        if head > 0 {
            out.push((run.clone(), head));
            if slot.is_none() && from <= stop {
                slot = Some((out.len(), run.clone()));
            }
        } else if slot.is_none() && from <= start {
            slot = Some((out.len(), run.clone()));
        }
        if tail > 0 {
            out.push((run.clone(), tail));
        }
    }
    if inserted > 0 {
        let (at, pattern) = slot.unwrap_or_else(|| {
            (
                out.len(),
                out.last().map(|(r, _)| r.clone()).unwrap_or_default(),
            )
        });
        let pattern = if pattern.is_empty() {
            let mut style = Vec::new();
            put_len(9, &editor.paragraph, &mut style);
            let mut run = Vec::new();
            put_int(1, inserted, &mut run);
            put_len(2, &style, &mut run);
            run
        } else {
            pattern
        };
        let run = with_run_int(&pattern, 13, editor.unix_seconds)?;
        out.insert(at.min(out.len()), (run, inserted));
    }
    out.into_iter()
        .filter(|(_, n)| *n > 0)
        .map(|(r, n)| with_run_int(&r, 1, n))
        .collect()
}

/// Each field of a message with its whole encoding (key, length and payload), in order.
fn raw_fields(b: &[u8]) -> Option<Vec<(u64, &[u8])>> {
    let mut out = Vec::new();
    let mut at = 0;
    while at < b.len() {
        let start = at;
        let (key, next) = varint(b, at)?;
        at = next;
        match key & 7 {
            0 => at = varint(b, at)?.1,
            2 => {
                let (n, next) = varint(b, at)?;
                at = next.checked_add(usize::try_from(n).ok()?)?;
                b.get(..at)?;
            }
            1 => at = at.checked_add(8).filter(|&e| e <= b.len())?,
            5 => at = at.checked_add(4).filter(|&e| e <= b.len())?,
            _ => return None,
        }
        out.push((key >> 3, b.get(start..at)?));
    }
    Some(out)
}

fn put_len(tag: u64, payload: &[u8], out: &mut Vec<u8>) {
    put_varint((tag << 3) | 2, out);
    put_varint(payload.len() as u64, out);
    out.extend_from_slice(payload);
}

fn put_int(tag: u64, v: u64, out: &mut Vec<u8>) {
    put_varint(tag << 3, out);
    put_varint(v, out);
}

/// A 2×2 blank Apple Notes table template (`com.apple.notes.table`, gzip + base64).
const BLANK_2X2_TEMPLATE: &[&str] = &[
    "H4sIAAAAAAAC/+NgEJrCx8EgwCDVy8fFxsUCZDJKBWT5cQhIaXEwCKkpqRhAgS4WAgak2DgYhZgMGIE0M5BmBtKs",
    "QJoDSLMBaV4pHi4uiNlAHpOUbpY2B6OUOgeTkLKSonNQSGJSTqpzfk5pbp5LZlFqcklmfp5PalpJSH5QZnpGidR5",
    "xibG04xcixi5qrh8hNje798DRFICYANBLgfTGoxgEUagCJMUmNZgkhLj4gDK/QcCfqA6OFuLiYMRhIVEgF4UcN8/",
    "Zdc0O58NW/8ompg/bY4GijIKCXRslzZpf+khtX1CwmqWOrGjQipcAlxMBiBvsUhBAwoswg4UYYOJIKlixVDFDhOR",
    "4sni4mACBg6LEBMajwmFx4zCY6F1SFy+5dZXeNKjYYXps9Rqi3hhSEiULeB1iFVzXbrz8ZdVur7zYqB+5AL6iBPF",
    "jzxAEW60kACp4sJQxYM1JFhReGwoPHYUHoeUmhHEfE6gaXwo5nMDRQTh5sPUAXUZ8KOoAyVMAbg6vSAdIQYsIYkj",
    "3EhWj+wOIQx3CNPLHUocmSmpeSWZJZVKYslF2DKeEktxak6aEltyUVB+ebESZ2iop4tnXkpqhRJnchFEbbESd3Jq",
    "Tg6UoyWenJ+rl1hQkJOq5xzkEqLnF+xXmpuUWoRFIrikKDMvXUsUQwJki5YYmjCwZCgFcrQ0MMSDUtMzi0tSi3xL",
    "c0oywxJzSlN9UhOLS7SUiVCJYTvQmqLUVC1JrMJ++SmpWNzrkliSiF04VcsQIZyXX5JarOfp7JyTX5oSXJmXDPS9",
    "f1IWMKQdgYFdBowG1zJgdCD7EKbFDegfkI7g1BxIxASXgAxXwlQZEuJYmpKZH5SanF+UAgpebcJq9NyKEtNzQVar",
    "YlMcUpSYV5xclFlQEpwKUSaOrgxabGNKAPWDJIwEHnPIZbx94qQ1MeuT0uaqqWuNBNq5omP9WF339HemNm5q7ftn",
    "hFHKGglcUoqI7r3svah/1rrP+k5J+4wwymcjgVOTnsYvMnO+Nl2xUaJ21UQzI4ySy0jgMMe39l/s/mH7/LPf5135",
    "8tQIoxyzkuGS4sJwpRATsFpi4mAEAHKl+GwZBwAA",
];

/// Returns a fresh blank 2×2 `MergeableDataEncrypted` payload encoded as zlib-compressed base64,
/// matching the format written by iCloud Notes Web (`com.apple.notes.table`).
#[must_use]
pub fn blank_2x2_base64() -> Option<String> {
    use base64::Engine;
    use std::io::Write;
    let raw = base64::engine::general_purpose::STANDARD
        .decode(BLANK_2X2_TEMPLATE.concat())
        .ok()?;
    let plain = inflate(&raw)?;
    let mut e = flate2::write::ZlibEncoder::new(Vec::new(), flate2::Compression::default());
    e.write_all(&plain).ok()?;
    let packed = e.finish().ok()?;
    Some(base64::engine::general_purpose::STANDARD.encode(packed))
}

/// [`with_cell`] over the attachment's `MergeableDataEncrypted` as Apple sends it (base64,
/// compressed), answered in the same compression it came in.
#[must_use]
pub fn with_cell_in_base64(value: &str, row: usize, column: usize, text: &str) -> Option<String> {
    edit_in_base64(value, |plain| with_cell(plain, row, column, text))
}

/// Remove field `tag` from `run`, keeping all other fields in order.
fn without_run_field(run: &[u8], tag: u64) -> Option<Vec<u8>> {
    let mut out = Vec::with_capacity(run.len());
    for (t, raw) in raw_fields(run)? {
        if t != tag {
            out.extend_from_slice(raw);
        }
    }
    Some(out)
}

/// True when an explicit `Font` override (field 3) conflicts with desired `bold`/`italic` hints.
fn font_conflicts_with_hints(font: &[u8], bold: bool, italic: bool) -> bool {
    let Some(name_bytes) = fields(font).and_then(|fs| bytes(&fs, 1).next()) else {
        return false;
    };
    let Ok(name) = std::str::from_utf8(name_bytes) else {
        return false;
    };
    let lower = name.to_ascii_lowercase();
    let is_italic_font = lower.contains("italic") || lower.contains("oblique");
    let is_bold_font =
        lower.contains("bold") || lower.contains("semibold") || lower.contains("heavy");
    let is_light_or_regular =
        lower.contains("light") || lower.contains("regular") || lower.contains("thin");
    (is_italic_font && !italic)
        || (is_bold_font && !bold)
        || (bold && (is_light_or_regular || (is_italic_font && !is_bold_font)))
}

/// Sort protobuf fields in ascending tag order (stable for repeated tags), matching
/// `ckdocument::sort_proto_fields` and Apple Notes wire layout (`1, 2, 3, 5, 6, 7, 13, 14`).
fn sort_proto_fields(message: &[u8]) -> Option<Vec<u8>> {
    let mut fs = raw_fields(message)?;
    fs.sort_by_key(|(tag, _)| *tag);
    let mut out = Vec::with_capacity(message.len());
    for (_, raw) in fs {
        out.extend_from_slice(raw);
    }
    Some(out)
}

/// Stamps every live non-empty piece with `(me, max_stamp + 1)` and advances writer `me`'s
/// timestamp clock past all writers — mirroring `topotext::Topo::stamp_ranges` so iCloud Notes
/// accepts format-only CRDT updates instead of treating them as stale.
fn stamp_live_pieces(pieces: &mut [Piece], writers: &mut TableWriters, me: u64) -> Option<()> {
    let latest_piece = pieces
        .iter()
        .filter(|p| p.stamp.0 != 0 && p.stamp.1 != END_CLOCK)
        .map(|p| p.stamp.1)
        .max()
        .unwrap_or(0);
    let latest_writer = writers
        .0
        .iter()
        .filter_map(|(_, clocks)| clocks.get(1).copied())
        .max()
        .unwrap_or(0);
    let next_stamp = latest_piece.max(latest_writer).saturating_add(1);

    let mut stamped_any = false;
    for p in pieces.iter_mut() {
        if !p.deleted && p.length > 0 {
            p.stamp = (me, next_stamp);
            stamped_any = true;
        }
    }
    if stamped_any {
        let idx = usize::try_from(me.checked_sub(1)?).ok()?;
        let clocks = &mut writers.0.get_mut(idx)?.1;
        while clocks.len() < 2 {
            clocks.push(0);
        }
        clocks[1] = next_stamp.saturating_add(1);
    }
    Some(())
}

/// Reads BIU/S format bitmask from a single `AttributeRun` (1=bold, 2=italic, 4=underline, 8=strike).
fn run_format_bits(run: &[u8]) -> u32 {
    let Some(rf) = fields(run) else {
        return 0;
    };
    let hints = int(&rf, 5).unwrap_or(0);
    let mut bold = (hints & 1) != 0;
    let mut italic = (hints & 2) != 0;
    if hints == 0 {
        if let Some(font) = bytes(&rf, 3).next() {
            if let Some(name_bytes) = fields(font).and_then(|fs| bytes(&fs, 1).next()) {
                if let Ok(name) = std::str::from_utf8(name_bytes) {
                    let lower = name.to_ascii_lowercase();
                    bold = lower.contains("bold") || lower.contains("semibold") || lower.contains("heavy");
                    italic = lower.contains("italic") || lower.contains("oblique");
                }
            }
        }
    }
    let underline = int(&rf, 6).unwrap_or(0) != 0;
    let strike = int(&rf, 7).unwrap_or(0) != 0;
    u32::from(bold) | (u32::from(italic) << 1) | (u32::from(underline) << 2) | (u32::from(strike) << 3)
}

/// A single formatted UTF-16 run inside a table cell (`bits`: 1=bold, 2=italic, 4=underline, 8=strike).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct CellFormatRun {
    pub row: usize,
    pub col: usize,
    pub start: usize,
    pub length: usize,
    pub bits: u32,
}

/// Every non-empty styled UTF-16 run across all cells of a table, preserving partial formatting
/// (e.g. a single bold character inside a multi-character cell).
#[must_use]
pub fn cell_format_runs(document: &[u8]) -> Option<Vec<CellFormatRun>> {
    let version = fields(live_version(document)?.1)?;
    let data = fields(bytes(&version, 3).next()?)?;
    let doc = Doc {
        objects: bytes(&data, 3).collect(),
        keys: bytes(&data, 4)
            .map(|k| String::from_utf8_lossy(k).into_owned())
            .collect(),
        uuids: bytes(&data, 6).collect(),
    };
    let grid = doc.grid()?;
    let mut out = Vec::new();
    for r in 0..grid.rows {
        for c in 0..grid.columns {
            let Some(&cell) = grid.cells.get(&(r, c)) else {
                continue;
            };
            let Some((10, body)) = doc.object(cell) else {
                continue;
            };
            let Some(fs) = fields(body) else {
                continue;
            };
            let mut offset = 0usize;
            for run in bytes(&fs, 5) {
                let len = run_units(run).and_then(|n| usize::try_from(n).ok()).unwrap_or(0);
                if len > 0 {
                    let bits = run_format_bits(run);
                    if bits != 0 {
                        out.push(CellFormatRun {
                            row: r,
                            col: c,
                            start: offset,
                            length: len,
                            bits,
                        });
                    }
                    offset += len;
                }
            }
        }
    }
    Some(out)
}

/// [`cell_format_runs`] over base64-encoded `MergeableDataEncrypted`.
#[must_use]
pub fn cell_format_runs_from_base64(value: &str) -> Option<Vec<CellFormatRun>> {
    use base64::Engine;
    let raw = base64::engine::general_purpose::STANDARD
        .decode(value.trim())
        .ok()?;
    cell_format_runs(&inflate(&raw)?)
}

/// Each cell's BIU/S bitmask (`1=bold, 2=italic, 4=underline, 8=strike`), row by row.
/// Uses bitwise AND across all non-empty runs (so a cell only shows "fully bold" when every
/// character is bold, matching Apple Notes' toggle semantics).
#[must_use]
pub fn cell_formats(document: &[u8]) -> Option<Vec<Vec<u32>>> {
    let version = fields(live_version(document)?.1)?;
    let data = fields(bytes(&version, 3).next()?)?;
    let doc = Doc {
        objects: bytes(&data, 3).collect(),
        keys: bytes(&data, 4)
            .map(|k| String::from_utf8_lossy(k).into_owned())
            .collect(),
        uuids: bytes(&data, 6).collect(),
    };
    let grid = doc.grid()?;
    Some(
        (0..grid.rows)
            .map(|r| {
                (0..grid.columns)
                    .map(|c| {
                        let Some(&cell) = grid.cells.get(&(r, c)) else {
                            return 0;
                        };
                        let Some((10, body)) = doc.object(cell) else {
                            return 0;
                        };
                        let Some(fs) = fields(body) else {
                            return 0;
                        };
                        let runs: Vec<&[u8]> = bytes(&fs, 5)
                            .filter(|run| run_units(run).unwrap_or(0) > 0)
                            .collect();
                        if runs.is_empty() {
                            return 0;
                        }
                        runs.into_iter()
                            .map(run_format_bits)
                            .reduce(|a, b| a & b)
                            .unwrap_or(0)
                    })
                    .collect()
            })
            .collect(),
    )
}

/// [`cell_formats`] over base64-encoded `MergeableDataEncrypted`.
#[must_use]
pub fn cell_formats_from_base64(value: &str) -> Option<Vec<Vec<u32>>> {
    use base64::Engine;
    let raw = base64::engine::general_purpose::STANDARD
        .decode(value.trim())
        .ok()?;
    cell_formats(&inflate(&raw)?)
}

/// Updates one BIU/S bit across every formatted run in a single target list of cells.
fn with_cells_format_by(
    document: &[u8],
    targets: &[(usize, usize)],
    bit: u32,
    on: bool,
    editor: &CellEditor,
) -> Option<Vec<u8>> {
    if !matches!(bit, 1 | 2 | 4 | 8) {
        return None;
    }
    let before = cells(document)?;
    let rows = before.len();
    let cols = before.first().map_or(0, Vec::len);
    if targets.iter().any(|&(r, c)| r >= rows || c >= cols) {
        return None;
    }

    let (version_at, version_bytes) = live_version(document)?;
    let version = fields(version_bytes)?;
    let data_bytes = bytes(&version, 3).next()?;
    let data = fields(data_bytes)?;

    let mut writers = TableWriters::read(bytes(&data, 7).next()?)?;
    let (me, shift_from) = writers.own(editor.replica);
    let mut objects: Vec<Vec<u8>> = Vec::new();
    for o in bytes(&data, 3) {
        objects.push(match shift_from {
            Some(from) => renumber_object(o, from)?,
            None => o.to_vec(),
        });
    }

    let mut changed_any = false;
    for &(r, c) in targets {
        let Some(cell_idx) = cell_object(document, r, c) else {
            continue;
        };
        let body = bytes(&fields(&objects[cell_idx])?, 10).next()?.to_vec();
        let mut cell_text = CellText::read(&body)?;
        if cell_text.runs.is_empty() {
            continue;
        }
        let mut updated_runs = Vec::with_capacity(cell_text.runs.len());
        for run in &cell_text.runs {
            let rf = fields(run)?;
            let mut next_run = run.clone();
            let cur_bits = run_format_bits(run);
            let mut hints = int(&rf, 5).unwrap_or(u64::from(cur_bits & 3));
            let mut new_bold = (hints & 1) != 0;
            let mut new_italic = (hints & 2) != 0;
            match bit {
                1 => {
                    new_bold = on;
                    hints = (hints & !1) | u64::from(on);
                    next_run = if hints > 0 {
                        with_run_int(&next_run, 5, hints)?
                    } else {
                        without_run_field(&next_run, 5)?
                    };
                    if let Some(font) = bytes(&rf, 3).next() {
                        if font_conflicts_with_hints(font, new_bold, new_italic) {
                            next_run = without_run_field(&next_run, 3)?;
                        }
                    }
                }
                2 => {
                    new_italic = on;
                    hints = (hints & !2) | (u64::from(on) << 1);
                    next_run = if hints > 0 {
                        with_run_int(&next_run, 5, hints)?
                    } else {
                        without_run_field(&next_run, 5)?
                    };
                    if let Some(font) = bytes(&rf, 3).next() {
                        if font_conflicts_with_hints(font, new_bold, new_italic) {
                            next_run = without_run_field(&next_run, 3)?;
                        }
                    }
                }
                4 => {
                    next_run = if on {
                        with_run_int(&next_run, 6, 1)?
                    } else {
                        without_run_field(&next_run, 6)?
                    };
                }
                8 => {
                    next_run = if on {
                        with_run_int(&next_run, 7, 1)?
                    } else {
                        without_run_field(&next_run, 7)?
                    };
                }
                _ => unreachable!(),
            }
            // Always stamp Unix-second timestamp (field 13) and sort tags ascending (`1,2,3,5,6,7,13,14`)
            // matching `ckdocument::set_runs_with` and Apple Notes wire layout.
            next_run = with_run_int(&next_run, 13, editor.unix_seconds)?;
            next_run = sort_proto_fields(&next_run)?;
            updated_runs.push(next_run);
        }
        cell_text.runs = updated_runs;
        // Advance every live piece's CRDT timestamp clock past all writers (mirroring
        // `topotext::Topo::stamp_ranges`) so iCloud Notes merges the attribute change.
        stamp_live_pieces(&mut cell_text.pieces, &mut writers, me)?;
        let new_string = cell_text.encode(&body)?;
        objects[cell_idx] = splice(&objects[cell_idx], 10, 0, &new_string)?;
        changed_any = true;
    }

    if !changed_any {
        return Some(document.to_vec());
    }

    let mut new_data = Vec::with_capacity(data_bytes.len() + 128);
    let mut object_n = 0usize;
    let has_two = data.iter().any(|(t, _)| *t == 2);
    for (tag, raw) in raw_fields(data_bytes)? {
        match tag {
            1 => {
                new_data.extend_from_slice(raw);
                if !has_two {
                    put_len(2, &[], &mut new_data);
                }
            }
            3 => {
                put_len(3, objects.get(object_n)?, &mut new_data);
                object_n += 1;
            }
            7 => put_len(7, &writers.encode(), &mut new_data),
            _ => new_data.extend_from_slice(raw),
        }
    }
    let new_version = splice(version_bytes, 3, 0, &new_data)?;
    let out = splice(document, 2, version_at, &new_version)?;
    (cells(&out)? == before).then_some(out)
}

/// Toggles one BIU/S bit (`1=bold, 2=italic, 4=underline, 8=strike`) across every formatted
/// cell in row `index` (when `is_row`) or column `index`, stamping `field 13` Unix seconds on
/// every modified run and advancing `TableWriters` clocks.
#[must_use]
pub fn with_slice_format_by(
    document: &[u8],
    is_row: bool,
    index: usize,
    bit: u32,
    on: bool,
    editor: &CellEditor,
) -> Option<Vec<u8>> {
    let before = cells(document)?;
    let rows = before.len();
    let cols = before.first().map_or(0, Vec::len);
    if (is_row && index >= rows) || (!is_row && index >= cols) {
        return None;
    }
    let targets: Vec<(usize, usize)> = if is_row {
        (0..cols).map(|c| (index, c)).collect()
    } else {
        (0..rows).map(|r| (r, index)).collect()
    };
    with_cells_format_by(document, &targets, bit, on, editor)
}

/// Toggles one BIU/S bit on a single cell `(row, col)`.
#[must_use]
pub fn with_cell_format_by(
    document: &[u8],
    row: usize,
    col: usize,
    bit: u32,
    on: bool,
    editor: &CellEditor,
) -> Option<Vec<u8>> {
    with_cells_format_by(document, &[(row, col)], bit, on, editor)
}

/// [`with_cell_format_by`] over base64-encoded `MergeableDataEncrypted`.
#[must_use]
pub fn with_cell_format_in_base64(
    value: &str,
    row: usize,
    col: usize,
    bit: u32,
    on: bool,
) -> Option<String> {
    edit_in_base64(value, |plain| {
        with_cell_format_by(plain, row, col, bit, on, &CellEditor::this_installation())
    })
}

/// [`with_slice_format_by`] over base64-encoded `MergeableDataEncrypted`, stamped now by this
/// installation.
#[must_use]
pub fn with_slice_format_in_base64(
    value: &str,
    is_row: bool,
    index: usize,
    bit: u32,
    on: bool,
) -> Option<String> {
    edit_in_base64(value, |plain| {
        with_slice_format_by(plain, is_row, index, bit, on, &CellEditor::this_installation())
    })
}

/// Reads and bumps the table's structure clock in `data.field 1` (version vector), preserving
/// any extra fields (such as iCloud Web's `field 3 = 0`) inside the entry.
fn bump_version_vector(vv: &[u8]) -> Option<(Vec<u8>, u64)> {
    let mut out = Vec::with_capacity(vv.len() + 8);
    let mut bumped: Option<u64> = None;
    for (tag, raw) in raw_fields(vv)? {
        if tag == 1 && bumped.is_none() {
            let entry_bytes = bytes(&fields(raw)?, 1).next()?;
            let mut next_entry = Vec::with_capacity(entry_bytes.len() + 4);
            let mut clock_val = 0u64;
            let mut saw_clock = false;
            for (et, eraw) in raw_fields(entry_bytes)? {
                if et == 2 && !saw_clock {
                    clock_val = int(&fields(eraw)?, 2).unwrap_or(0).saturating_add(1);
                    put_int(2, clock_val, &mut next_entry);
                    saw_clock = true;
                } else {
                    next_entry.extend_from_slice(eraw);
                }
            }
            if !saw_clock {
                clock_val = 1;
                put_int(2, clock_val, &mut next_entry);
            }
            put_len(1, &next_entry, &mut out);
            bumped = Some(clock_val);
        } else {
            out.extend_from_slice(raw);
        }
    }
    if bumped.is_none() {
        let mut next_entry = Vec::new();
        put_int(1, 0, &mut next_entry);
        put_int(2, 1, &mut next_entry);
        put_len(1, &next_entry, &mut out);
        bumped = Some(1);
    }
    Some((out, bumped?))
}

fn encode_obj_ref(idx: usize) -> Vec<u8> {
    let mut m = Vec::with_capacity(4);
    put_int(6, idx as u64, &mut m);
    m
}

fn encode_dict_entry(key_obj: usize, val_obj: usize, clock: u64) -> Vec<u8> {
    let mut ver_inner = Vec::new();
    put_int(1, 0, &mut ver_inner);
    put_int(2, clock, &mut ver_inner);
    let mut ver = Vec::new();
    put_len(1, &ver_inner, &mut ver);
    let mut entry = Vec::new();
    put_len(1, &encode_obj_ref(key_obj), &mut entry);
    put_len(2, &encode_obj_ref(val_obj), &mut entry);
    put_len(3, &ver, &mut entry);
    entry
}

fn encode_dict_object(entries: &[(usize, usize)], clock: u64) -> Vec<u8> {
    let mut body = Vec::new();
    for &(k, v) in entries {
        put_len(1, &encode_dict_entry(k, v, clock), &mut body);
    }
    let mut obj = Vec::new();
    put_len(6, &body, &mut obj);
    obj
}

fn append_dict_entry_to_body(body: &[u8], key_obj: usize, val_obj: usize, clock: u64) -> Vec<u8> {
    let mut out = body.to_vec();
    put_len(1, &encode_dict_entry(key_obj, val_obj, clock), &mut out);
    out
}

fn remove_dict_key_from_body(body: &[u8], match_key: impl Fn(usize) -> bool) -> Option<Vec<u8>> {
    let mut out = Vec::with_capacity(body.len());
    for (tag, raw) in raw_fields(body)? {
        if tag == 1 {
            let entry_bytes = bytes(&fields(raw)?, 1).next()?;
            let key_opt = bytes(&fields(entry_bytes)?, 1).next().and_then(object_index);
            if key_opt.is_some_and(&match_key) {
                continue;
            }
        }
        out.extend_from_slice(raw);
    }
    Some(out)
}

fn encode_nsuuid_object(nsuuid_type_idx: u64, uuid_index_key_idx: u64, uuid_idx: usize) -> Vec<u8> {
    let mut id_val = Vec::new();
    put_int(2, uuid_idx as u64, &mut id_val);
    let mut entry = Vec::new();
    put_int(1, uuid_index_key_idx, &mut entry);
    put_len(2, &id_val, &mut entry);
    let mut body = Vec::new();
    put_int(1, nsuuid_type_idx, &mut body);
    put_len(3, &entry, &mut body);
    let mut obj = Vec::new();
    put_len(13, &body, &mut obj);
    obj
}

fn encode_empty_cell_object() -> Vec<u8> {
    let mut body = Vec::new();
    put_len(2, &[], &mut body);
    let pieces = [
        Piece {
            id: (0, 0),
            length: 0,
            stamp: (0, 0),
            deleted: false,
        },
        Piece {
            id: (0, END_CLOCK),
            length: 0,
            stamp: (0, END_CLOCK),
            deleted: false,
        },
    ];
    body.extend(encode_pieces(&pieces));
    let mut obj = Vec::new();
    put_len(10, &body, &mut obj);
    obj
}

fn encode_ordered_set_list(text_bytes: &[u8], elems: &[[u8; 16]]) -> Vec<u8> {
    let mut out = Vec::new();
    put_len(1, text_bytes, &mut out);
    for (idx, u) in elems.iter().enumerate() {
        let mut elem = Vec::new();
        put_int(1, idx as u64, &mut elem);
        put_len(2, u, &mut elem);
        put_len(2, &elem, &mut out);
    }
    out
}

fn rebuild_document(
    document: &[u8],
    version_at: usize,
    version_bytes: &[u8],
    data_bytes: &[u8],
    objects: &[Vec<u8>],
    extra_uuids: &[[u8; 16]],
    writers: &TableWriters,
    next_vv: &[u8],
) -> Option<Vec<u8>> {
    let data = fields(data_bytes)?;
    let has_one = data.iter().any(|(t, _)| *t == 1);
    let has_two = data.iter().any(|(t, _)| *t == 2);
    let has_six = data.iter().any(|(t, _)| *t == 6);
    let mut new_data = Vec::with_capacity(data_bytes.len() + 256);
    let mut object_n = 0usize;
    let mut wrote_vv = false;
    let mut wrote_extra_objs = false;
    let mut wrote_extra_uuids = false;
    let existing_objs = bytes(&data, 3).count();

    for (tag, raw) in raw_fields(data_bytes)? {
        match tag {
            1 if !wrote_vv => {
                put_len(1, next_vv, &mut new_data);
                if !has_two {
                    put_len(2, &[], &mut new_data);
                }
                wrote_vv = true;
            }
            1 => {}
            3 => {
                put_len(3, objects.get(object_n)?, &mut new_data);
                object_n += 1;
                if object_n == existing_objs && !wrote_extra_objs {
                    for extra in objects.iter().skip(existing_objs) {
                        put_len(3, extra, &mut new_data);
                    }
                    wrote_extra_objs = true;
                }
            }
            4 if !wrote_extra_objs && objects.len() > existing_objs => {
                for extra in objects.iter().skip(existing_objs) {
                    put_len(3, extra, &mut new_data);
                }
                wrote_extra_objs = true;
                new_data.extend_from_slice(raw);
            }
            6 => {
                new_data.extend_from_slice(raw);
            }
            7 => {
                if !wrote_extra_uuids && !extra_uuids.is_empty() {
                    for u in extra_uuids {
                        put_len(6, u, &mut new_data);
                    }
                    wrote_extra_uuids = true;
                }
                put_len(7, &writers.encode(), &mut new_data);
            }
            _ => new_data.extend_from_slice(raw),
        }
    }
    if !has_one {
        let mut prefix = Vec::new();
        put_len(1, next_vv, &mut prefix);
        if !has_two {
            put_len(2, &[], &mut prefix);
        }
        prefix.extend_from_slice(&new_data);
        new_data = prefix;
    }
    if !wrote_extra_uuids && has_six && !extra_uuids.is_empty() {
        // Fallback when field 7 wasn't encountered after field 6.
        for u in extra_uuids {
            put_len(6, u, &mut new_data);
        }
    }
    let new_version = splice(version_bytes, 3, 0, &new_data)?;
    splice(document, 2, version_at, &new_version)
}

/// Inserts an empty row (`is_row = true`) or column (`is_row = false`) immediately after
/// `after_index`, updating `crRows`/`crColumns` CRDT pieces, `NSUUID` objects, `cellColumns`,
/// `data.field 1` structure clock, and `TableWriters` clocks.
#[must_use]
pub fn with_added_slice_by(
    document: &[u8],
    is_row: bool,
    after_index: usize,
    editor: &CellEditor,
    identity_uuid: [u8; 16],
    elem_uuid: [u8; 16],
) -> Option<Vec<u8>> {
    let before = cells(document)?;
    let (version_at, version_bytes) = live_version(document)?;
    let version = fields(version_bytes)?;
    let data_bytes = bytes(&version, 3).next()?;
    let data = fields(data_bytes)?;

    let mut writers = TableWriters::read(bytes(&data, 7).next()?)?;
    let (me, shift_from) = writers.own(editor.replica);
    let mut objects: Vec<Vec<u8>> = Vec::new();
    for o in bytes(&data, 3) {
        objects.push(match shift_from {
            Some(from) => renumber_object(o, from)?,
            None => o.to_vec(),
        });
    }
    let keys: Vec<String> = bytes(&data, 4)
        .map(|k| String::from_utf8_lossy(k).into_owned())
        .collect();
    let types: Vec<String> = bytes(&data, 5)
        .map(|k| String::from_utf8_lossy(k).into_owned())
        .collect();
    let uuids: Vec<&[u8]> = bytes(&data, 6).collect();
    let nsuuid_type_idx = types.iter().position(|t| t == "com.apple.CRDT.NSUUID")? as u64;
    let uuid_key_idx = keys.iter().position(|k| k == "UUIDIndex")? as u64;

    let (target_idx, other_idx, cells_idx, by_uuid, uuid_at) = {
        let obj_slices: Vec<&[u8]> = objects.iter().map(Vec::as_slice).collect();
        let doc = Doc {
            objects: obj_slices,
            keys: keys.clone(),
            uuids: uuids.clone(),
        };
        let root = doc.custom(0)?;
        let at = |name: &str| root.get(name).and_then(|id| object_index(id));
        let target_idx = at(if is_row { "crRows" } else { "crColumns" })?;
        let other_idx = at(if is_row { "crColumns" } else { "crRows" })?;
        let cells_idx = at("cellColumns")?;
        let by_uuid: HashMap<[u8; 16], usize> = doc
            .uuid_objects()
            .into_iter()
            .filter_map(|(k, v)| Some((<[u8; 16]>::try_from(k).ok()?, v)))
            .collect();
        let uuid_at = doc.uuid_at();
        (target_idx, other_idx, cells_idx, by_uuid, uuid_at)
    };

    let (next_vv, struct_clock) = match bytes(&data, 1).next() {
        Some(vv) => bump_version_vector(vv)?,
        None => bump_version_vector(&[])?,
    };

    // Parse target ordered set.
    let target_body = bytes(&fields(&objects[target_idx])?, 16).next()?.to_vec();
    let array_bytes = bytes(&fields(&target_body)?, 1).next()?.to_vec();
    let list_bytes = bytes(&fields(&array_bytes)?, 1).next()?.to_vec();
    let list_fields = fields(&list_bytes)?;
    let old_text_bytes = bytes(&list_fields, 1).next()?.to_vec();
    let mut pieces = read_pieces(&old_text_bytes)?;
    let mut elems: Vec<(u64, [u8; 16])> = Vec::new();
    for raw_elem in bytes(&list_fields, 2) {
        let ef = fields(raw_elem)?;
        let idx = int(&ef, 1).unwrap_or(0);
        let u = <[u8; 16]>::try_from(bytes(&ef, 2).next()?).ok()?;
        elems.push((idx, u));
    }
    elems.sort_by_key(|(i, _)| *i);
    let live_count = elems.len();
    let insert_at = (after_index.saturating_add(1)).min(live_count);

    // Update pieces & text with one new U+FFFC element.
    insert_piece_at(&mut pieces, &mut writers, me, insert_at as u64, 1)?;
    let new_os_text = "\u{FFFC}".repeat(live_count + 1);
    let mut new_text_bytes = Vec::with_capacity(old_text_bytes.len() + 32);
    let mut wrote_pieces = false;
    for (tag, raw) in raw_fields(&old_text_bytes)? {
        match tag {
            2 => put_len(2, new_os_text.as_bytes(), &mut new_text_bytes),
            3 if !wrote_pieces => {
                new_text_bytes.extend(encode_pieces(&pieces));
                wrote_pieces = true;
            }
            3 => {}
            _ => new_text_bytes.extend_from_slice(raw),
        }
    }
    if !wrote_pieces {
        return None;
    }

    // Allocate NSUUID objects for the new identity and element.
    let identity_uuid_idx = uuids.len();
    let elem_uuid_idx = uuids.len() + 1;
    let identity_obj_idx = objects.len();
    let elem_obj_idx = objects.len() + 1;
    objects.push(encode_nsuuid_object(nsuuid_type_idx, uuid_key_idx, identity_uuid_idx));
    objects.push(encode_nsuuid_object(nsuuid_type_idx, uuid_key_idx, elem_uuid_idx));

    let mut next_elem_uuids: Vec<[u8; 16]> = elems.into_iter().map(|(_, u)| u).collect();
    next_elem_uuids.insert(insert_at, elem_uuid);
    let new_list_bytes = encode_ordered_set_list(&new_text_bytes, &next_elem_uuids);

    // Rebuild array: updated list + append new mapping to each dictionary (elem->identity, elem->elem).
    let mut new_array_bytes = Vec::with_capacity(array_bytes.len() + 64);
    let mut dict_seen = 0usize;
    for (tag, raw) in raw_fields(&array_bytes)? {
        match tag {
            1 => put_len(1, &new_list_bytes, &mut new_array_bytes),
            2 => {
                let d_body = bytes(&fields(raw)?, 2).next()?;
                let next_val = if dict_seen == 0 {
                    identity_obj_idx
                } else {
                    elem_obj_idx
                };
                let next_dict = append_dict_entry_to_body(d_body, elem_obj_idx, next_val, struct_clock);
                put_len(2, &next_dict, &mut new_array_bytes);
                dict_seen += 1;
            }
            _ => new_array_bytes.extend_from_slice(raw),
        }
    }
    let new_target_body = splice(&target_body, 1, 0, &new_array_bytes)?;
    objects[target_idx] = splice(&objects[target_idx], 16, 0, &new_target_body)?;

    // Collect live members of the orthogonal axis (columns when adding a row, rows when adding a col).
    let other_pairs: Vec<(usize, usize)> = {
        let obj_slices: Vec<&[u8]> = objects.iter().map(Vec::as_slice).collect();
        let doc = Doc {
            objects: obj_slices,
            keys: keys.clone(),
            uuids: uuids.clone(),
        };
        let by_u: HashMap<&[u8], usize> = by_uuid
            .iter()
            .filter_map(|(k, &v)| {
                let found = uuids.iter().find(|u| **u == k.as_slice())?;
                Some((*found, v))
            })
            .collect();
        doc.ordered_pairs(other_idx, &by_u)?
    };

    let cells_body = bytes(&fields(&objects[cells_idx])?, 6).next()?.to_vec();
    if is_row {
        let col_entries = Doc::entries(&cells_body)?;
        let mut new_cells_body = cells_body.clone();
        for (col_elem, col_id) in other_pairs {
            let col_whos = [
                uuid_at.get(&col_id).map_or(Who::Object(col_id), |&u| Who::Uuid(u)),
                uuid_at.get(&col_elem).map_or(Who::Object(col_elem), |&u| Who::Uuid(u)),
            ];
            let existing_inner = col_entries.iter().find_map(|&(ck, iv)| {
                let w = uuid_at.get(&ck).map_or(Who::Object(ck), |&u| Who::Uuid(u));
                (w == col_whos[0] || w == col_whos[1]).then_some(iv)
            });
            let cell_obj_idx = objects.len();
            objects.push(encode_empty_cell_object());
            if let Some(inner_idx) = existing_inner {
                let inner_body = bytes(&fields(&objects[inner_idx])?, 6).next()?.to_vec();
                let next_inner = append_dict_entry_to_body(&inner_body, identity_obj_idx, cell_obj_idx, struct_clock);
                objects[inner_idx] = splice(&objects[inner_idx], 6, 0, &next_inner)?;
            } else {
                let inner_idx = objects.len();
                objects.push(encode_dict_object(&[(identity_obj_idx, cell_obj_idx)], struct_clock));
                new_cells_body = append_dict_entry_to_body(&new_cells_body, col_id, inner_idx, struct_clock);
            }
        }
        objects[cells_idx] = splice(&objects[cells_idx], 6, 0, &new_cells_body)?;
    } else {
        let mut inner_entries = Vec::with_capacity(other_pairs.len());
        for (_, row_id) in other_pairs {
            let cell_obj_idx = objects.len();
            objects.push(encode_empty_cell_object());
            inner_entries.push((row_id, cell_obj_idx));
        }
        let inner_idx = objects.len();
        objects.push(encode_dict_object(&inner_entries, struct_clock));
        let new_cells_body = append_dict_entry_to_body(&cells_body, identity_obj_idx, inner_idx, struct_clock);
        objects[cells_idx] = splice(&objects[cells_idx], 6, 0, &new_cells_body)?;
    }

    let out = rebuild_document(
        document,
        version_at,
        version_bytes,
        data_bytes,
        &objects,
        &[identity_uuid, elem_uuid],
        &writers,
        &next_vv,
    )?;

    let mut expected = before;
    if is_row {
        let cols = expected.first().map_or(0, Vec::len);
        expected.insert(insert_at, vec![String::new(); cols]);
    } else {
        for r in &mut expected {
            r.insert(insert_at, String::new());
        }
    }
    (cells(&out)? == expected).then_some(out)
}

/// [`with_added_slice_by`] over base64-encoded `MergeableDataEncrypted`, using fresh UUIDs and
/// this installation's replica & clock.
#[must_use]
pub fn with_added_slice_in_base64(value: &str, is_row: bool, after_index: usize) -> Option<String> {
    edit_in_base64(value, |plain| {
        with_added_slice_by(
            plain,
            is_row,
            after_index,
            &CellEditor::this_installation(),
            *uuid::Uuid::new_v4().as_bytes(),
            *uuid::Uuid::new_v4().as_bytes(),
        )
    })
}

/// Deletes row `index` (`is_row = true`) or column `index` (`is_row = false`), tombstoning its
/// CRDT piece in `crRows`/`crColumns` (never dropping it), keeping its dictionary mapping as a
/// tombstone (matching `PHONE_TYPED`), removing its keys from `cellColumns`, bumping
/// `data.field 1` structure clock, and advancing `TableWriters` clocks.
/// Refuses (`None`) when `live_count <= 1` (deleting the entire table uses `note_table_delete`).
#[must_use]
pub fn with_deleted_slice_by(
    document: &[u8],
    is_row: bool,
    index: usize,
    editor: &CellEditor,
) -> Option<Vec<u8>> {
    let before = cells(document)?;
    let (version_at, version_bytes) = live_version(document)?;
    let version = fields(version_bytes)?;
    let data_bytes = bytes(&version, 3).next()?;
    let data = fields(data_bytes)?;

    let mut writers = TableWriters::read(bytes(&data, 7).next()?)?;
    let (me, shift_from) = writers.own(editor.replica);
    let mut objects: Vec<Vec<u8>> = Vec::new();
    for o in bytes(&data, 3) {
        objects.push(match shift_from {
            Some(from) => renumber_object(o, from)?,
            None => o.to_vec(),
        });
    }
    let keys: Vec<String> = bytes(&data, 4)
        .map(|k| String::from_utf8_lossy(k).into_owned())
        .collect();
    let uuids: Vec<&[u8]> = bytes(&data, 6).collect();

    let (target_idx, cells_idx, dead_elem, dead_id, uuid_at) = {
        let obj_slices: Vec<&[u8]> = objects.iter().map(Vec::as_slice).collect();
        let doc = Doc {
            objects: obj_slices,
            keys: keys.clone(),
            uuids: uuids.clone(),
        };
        let root = doc.custom(0)?;
        let at = |name: &str| root.get(name).and_then(|id| object_index(id));
        let target_idx = at(if is_row { "crRows" } else { "crColumns" })?;
        let cells_idx = at("cellColumns")?;
        let by_uuid = doc.uuid_objects();
        let pairs = doc.ordered_pairs(target_idx, &by_uuid)?;
        if pairs.len() <= 1 || index >= pairs.len() {
            return None;
        }
        let (dead_elem, dead_id) = pairs[index];
        let uuid_at = doc.uuid_at();
        (target_idx, cells_idx, dead_elem, dead_id, uuid_at)
    };

    let (next_vv, _) = match bytes(&data, 1).next() {
        Some(vv) => bump_version_vector(vv)?,
        None => bump_version_vector(&[])?,
    };

    let target_body = bytes(&fields(&objects[target_idx])?, 16).next()?.to_vec();
    let array_bytes = bytes(&fields(&target_body)?, 1).next()?.to_vec();
    let list_bytes = bytes(&fields(&array_bytes)?, 1).next()?.to_vec();
    let list_fields = fields(&list_bytes)?;
    let old_text_bytes = bytes(&list_fields, 1).next()?.to_vec();
    let mut pieces = read_pieces(&old_text_bytes)?;
    let mut elems: Vec<(u64, [u8; 16])> = Vec::new();
    for raw_elem in bytes(&list_fields, 2) {
        let ef = fields(raw_elem)?;
        let idx = int(&ef, 1).unwrap_or(0);
        let u = <[u8; 16]>::try_from(bytes(&ef, 2).next()?).ok()?;
        elems.push((idx, u));
    }
    elems.sort_by_key(|(i, _)| *i);
    if elems.len() <= 1 || index >= elems.len() {
        return None;
    }

    // Tombstone the piece in crRows/crColumns (matching PHONE_TYPED).
    delete_pieces_range(&mut pieces, &mut writers, me, index as u64, 1)?;
    let new_os_text = "\u{FFFC}".repeat(elems.len() - 1);
    let mut new_text_bytes = Vec::with_capacity(old_text_bytes.len() + 32);
    let mut wrote_pieces = false;
    for (tag, raw) in raw_fields(&old_text_bytes)? {
        match tag {
            2 => put_len(2, new_os_text.as_bytes(), &mut new_text_bytes),
            3 if !wrote_pieces => {
                new_text_bytes.extend(encode_pieces(&pieces));
                wrote_pieces = true;
            }
            3 => {}
            _ => new_text_bytes.extend_from_slice(raw),
        }
    }
    if !wrote_pieces {
        return None;
    }

    elems.remove(index);
    let next_elem_uuids: Vec<[u8; 16]> = elems.into_iter().map(|(_, u)| u).collect();
    let new_list_bytes = encode_ordered_set_list(&new_text_bytes, &next_elem_uuids);
    let new_array_bytes = splice(&array_bytes, 1, 0, &new_list_bytes)?;
    let new_target_body = splice(&target_body, 1, 0, &new_array_bytes)?;
    objects[target_idx] = splice(&objects[target_idx], 16, 0, &new_target_body)?;

    // Drop the deleted row/col from cellColumns (matching PHONE_TYPED).
    let dead_whos = [
        uuid_at.get(&dead_id).map_or(Who::Object(dead_id), |&u| Who::Uuid(u)),
        uuid_at.get(&dead_elem).map_or(Who::Object(dead_elem), |&u| Who::Uuid(u)),
    ];
    let matches_dead = |k: usize| {
        let w = uuid_at.get(&k).map_or(Who::Object(k), |&u| Who::Uuid(u));
        w == dead_whos[0] || w == dead_whos[1]
    };
    let cells_body = bytes(&fields(&objects[cells_idx])?, 6).next()?.to_vec();
    if is_row {
        let inner_ids: Vec<usize> = Doc::entries(&cells_body)?.into_iter().map(|(_, iv)| iv).collect();
        for inner_idx in inner_ids {
            let Some(inner_body) = fields(&objects[inner_idx]).and_then(|fs| bytes(&fs, 6).next().map(<[u8]>::to_vec)) else {
                continue;
            };
            let next_inner = remove_dict_key_from_body(&inner_body, matches_dead)?;
            objects[inner_idx] = splice(&objects[inner_idx], 6, 0, &next_inner)?;
        }
    } else {
        let next_cells_body = remove_dict_key_from_body(&cells_body, matches_dead)?;
        objects[cells_idx] = splice(&objects[cells_idx], 6, 0, &next_cells_body)?;
    }

    let out = rebuild_document(
        document,
        version_at,
        version_bytes,
        data_bytes,
        &objects,
        &[],
        &writers,
        &next_vv,
    )?;

    let mut expected = before;
    if is_row {
        expected.remove(index);
    } else {
        for r in &mut expected {
            r.remove(index);
        }
    }
    (cells(&out)? == expected).then_some(out)
}

/// [`with_deleted_slice_by`] over base64-encoded `MergeableDataEncrypted`, stamped now by this
/// installation.
#[must_use]
pub fn with_deleted_slice_in_base64(value: &str, is_row: bool, index: usize) -> Option<String> {
    edit_in_base64(value, |plain| {
        with_deleted_slice_by(plain, is_row, index, &CellEditor::this_installation())
    })
}

/// Swap the values of two keys inside a dictionary object's body (handling missing keys cleanly
/// by moving the present key), stamping `struct_clock` onto the updated entries.
fn swap_dict_keys_in_body(
    body: &[u8],
    key_a_match: impl Fn(usize) -> bool,
    key_a_obj: usize,
    key_b_match: impl Fn(usize) -> bool,
    key_b_obj: usize,
    clock: u64,
) -> Option<Vec<u8>> {
    let mut val_a: Option<(usize, usize)> = None;
    let mut val_b: Option<(usize, usize)> = None;
    let mut kept = Vec::new();
    for (tag, raw) in raw_fields(body)? {
        if tag == 1 {
            let entry_bytes = bytes(&fields(raw)?, 1).next()?;
            let ef = fields(entry_bytes)?;
            let k = bytes(&ef, 1).next().and_then(object_index);
            let v = bytes(&ef, 2).next().and_then(object_index);
            if let (Some(k), Some(v)) = (k, v) {
                if key_a_match(k) {
                    val_a = Some((k, v));
                    continue;
                }
                if key_b_match(k) {
                    val_b = Some((k, v));
                    continue;
                }
            }
        }
        kept.push(raw.to_vec());
    }
    let mut out = Vec::with_capacity(body.len() + 32);
    for raw in kept {
        out.extend_from_slice(&raw);
    }
    let target_key_a = val_a.map_or(key_a_obj, |(k, _)| k);
    let target_key_b = val_b.map_or(key_b_obj, |(k, _)| k);
    if let Some((_, vb)) = val_b {
        put_len(1, &encode_dict_entry(target_key_a, vb, clock), &mut out);
    }
    if let Some((_, va)) = val_a {
        put_len(1, &encode_dict_entry(target_key_b, va, clock), &mut out);
    }
    Some(out)
}

/// Atomically moves row (`is_row = true`) or column (`is_row = false`) from `from_index` to
/// `to_index` by swapping `cellColumns` object pointers step-by-step in **one** CRDT edit.
/// Preserves every cell's exact text, CRDT history, and partial BIU/S formatting untouched.
#[must_use]
pub fn with_moved_slice_by(
    document: &[u8],
    is_row: bool,
    from_index: usize,
    to_index: usize,
    editor: &CellEditor,
) -> Option<Vec<u8>> {
    let before = cells(document)?;
    let count = if is_row {
        before.len()
    } else {
        before.first().map_or(0, Vec::len)
    };
    if from_index >= count || to_index >= count {
        return None;
    }
    if from_index == to_index {
        return Some(document.to_vec());
    }

    let (version_at, version_bytes) = live_version(document)?;
    let version = fields(version_bytes)?;
    let data_bytes = bytes(&version, 3).next()?;
    let data = fields(data_bytes)?;

    let mut writers = TableWriters::read(bytes(&data, 7).next()?)?;
    let (me, shift_from) = writers.own(editor.replica);
    let mut objects: Vec<Vec<u8>> = Vec::new();
    for o in bytes(&data, 3) {
        objects.push(match shift_from {
            Some(from) => renumber_object(o, from)?,
            None => o.to_vec(),
        });
    }
    let keys: Vec<String> = bytes(&data, 4)
        .map(|k| String::from_utf8_lossy(k).into_owned())
        .collect();
    let uuids: Vec<&[u8]> = bytes(&data, 6).collect();

    let (cells_idx, ordered_pairs, uuid_at) = {
        let obj_slices: Vec<&[u8]> = objects.iter().map(Vec::as_slice).collect();
        let doc = Doc {
            objects: obj_slices,
            keys: keys.clone(),
            uuids: uuids.clone(),
        };
        let root = doc.custom(0)?;
        let at = |name: &str| root.get(name).and_then(|id| object_index(id));
        let target_idx = at(if is_row { "crRows" } else { "crColumns" })?;
        let cells_idx = at("cellColumns")?;
        let by_uuid = doc.uuid_objects();
        let pairs = doc.ordered_pairs(target_idx, &by_uuid)?;
        let uuid_at = doc.uuid_at();
        (cells_idx, pairs, uuid_at)
    };

    let (next_vv, struct_clock) = match bytes(&data, 1).next() {
        Some(vv) => bump_version_vector(vv)?,
        None => bump_version_vector(&[])?,
    };
    let _ = writers.take(me, 1, 1)?;

    // Build adjacent swap sequence from `from_index` to `to_index`.
    let mut swaps: Vec<(usize, usize)> = Vec::new();
    let mut cur = from_index;
    while cur < to_index {
        swaps.push((cur, cur + 1));
        cur += 1;
    }
    while cur > to_index {
        swaps.push((cur, cur - 1));
        cur -= 1;
    }

    let who_of = |obj_idx: usize| uuid_at.get(&obj_idx).map_or(Who::Object(obj_idx), |&u| Who::Uuid(u));
    let mut cells_body = bytes(&fields(&objects[cells_idx])?, 6).next()?.to_vec();

    for (idx_a, idx_b) in swaps {
        let (elem_a, id_a) = ordered_pairs[idx_a];
        let (elem_b, id_b) = ordered_pairs[idx_b];
        let a_whos = [who_of(id_a), who_of(elem_a)];
        let b_whos = [who_of(id_b), who_of(elem_b)];
        let match_a = |k: usize| {
            let w = who_of(k);
            w == a_whos[0] || w == a_whos[1]
        };
        let match_b = |k: usize| {
            let w = who_of(k);
            w == b_whos[0] || w == b_whos[1]
        };
        if is_row {
            let inner_ids: Vec<usize> = Doc::entries(&cells_body)?.into_iter().map(|(_, iv)| iv).collect();
            for inner_idx in inner_ids {
                let Some(inner_body) = fields(&objects[inner_idx]).and_then(|fs| bytes(&fs, 6).next().map(<[u8]>::to_vec)) else {
                    continue;
                };
                let next_inner = swap_dict_keys_in_body(&inner_body, match_a, id_a, match_b, id_b, struct_clock)?;
                objects[inner_idx] = splice(&objects[inner_idx], 6, 0, &next_inner)?;
            }
        } else {
            cells_body = swap_dict_keys_in_body(&cells_body, match_a, id_a, match_b, id_b, struct_clock)?;
        }
    }
    if !is_row {
        objects[cells_idx] = splice(&objects[cells_idx], 6, 0, &cells_body)?;
    }

    let out = rebuild_document(
        document,
        version_at,
        version_bytes,
        data_bytes,
        &objects,
        &[],
        &writers,
        &next_vv,
    )?;

    let mut expected = before;
    if is_row {
        let moved = expected.remove(from_index);
        expected.insert(to_index, moved);
    } else {
        for r in &mut expected {
            let moved = r.remove(from_index);
            r.insert(to_index, moved);
        }
    }
    (cells(&out)? == expected).then_some(out)
}

/// [`with_moved_slice_by`] over base64-encoded `MergeableDataEncrypted`, stamped now by this
/// installation.
#[must_use]
pub fn with_moved_slice_in_base64(
    value: &str,
    is_row: bool,
    from_index: usize,
    to_index: usize,
) -> Option<String> {
    edit_in_base64(value, |plain| {
        with_moved_slice_by(plain, is_row, from_index, to_index, &CellEditor::this_installation())
    })
}

/// A table edit made to the inflated document, packed back as it came: gzip, zlib or plain.
fn edit_in_base64(value: &str, edit: impl FnOnce(&[u8]) -> Option<Vec<u8>>) -> Option<String> {
    use base64::Engine;
    use std::io::Write;
    let raw = base64::engine::general_purpose::STANDARD
        .decode(value.trim())
        .ok()?;
    let gz = raw.starts_with(&[0x1f, 0x8b]);
    let plain = inflate(&raw)?;
    let edited = edit(&plain)?;
    let packed = if gz {
        let mut e = flate2::write::GzEncoder::new(Vec::new(), flate2::Compression::default());
        e.write_all(&edited).ok()?;
        e.finish().ok()?
    } else if plain != raw {
        let mut e = flate2::write::ZlibEncoder::new(Vec::new(), flate2::Compression::default());
        e.write_all(&edited).ok()?;
        e.finish().ok()?
    } else {
        edited
    };
    Some(base64::engine::general_purpose::STANDARD.encode(packed))
}

/// The table's cells, row by row, from the attachment's `MergeableDataEncrypted` (base64).
/// `None` for data that is not a table this understands.
#[must_use]
pub fn cells_from_base64(value: &str) -> Option<Vec<Vec<String>>> {
    use base64::Engine;
    let raw = base64::engine::general_purpose::STANDARD
        .decode(value.trim())
        .ok()?;
    cells(&inflate(&raw)?)
}

/// [`cells_from_base64`] over the inflated document.
#[must_use]
pub fn cells(document: &[u8]) -> Option<Vec<Vec<String>>> {
    let version = fields(live_version(document)?.1)?;
    let data = fields(bytes(&version, 3).next()?)?;
    let doc = Doc {
        objects: bytes(&data, 3).collect(),
        keys: bytes(&data, 4)
            .map(|k| String::from_utf8_lossy(k).into_owned())
            .collect(),
        uuids: bytes(&data, 6).collect(),
    };
    let grid = doc.grid()?;
    Some(
        (0..grid.rows)
            .map(|r| {
                (0..grid.columns)
                    .map(|c| {
                        grid.cells
                            .get(&(r, c))
                            .map(|&cell| doc.text(cell))
                            .unwrap_or_default()
                    })
                    .collect()
            })
            .collect(),
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    /// A shared note's table that inflates past the ceiling is refused, never read whole.
    #[test]
    fn a_table_bomb_is_refused() {
        use std::io::Write;
        let zeros = vec![0u8; 1024 * 1024];
        let mut gz = flate2::write::GzEncoder::new(Vec::new(), flate2::Compression::best());
        let mut z = flate2::write::ZlibEncoder::new(Vec::new(), flate2::Compression::best());
        for _ in 0..=(crate::bounded::MOST_INFLATED / (1024 * 1024)) {
            gz.write_all(&zeros).unwrap();
            z.write_all(&zeros).unwrap();
        }
        let (gz, z) = (gz.finish().unwrap(), z.finish().unwrap());
        assert!(gz.len() < 1024 * 1024 && z.len() < 1024 * 1024);
        assert_eq!(inflate(&gz), None);
        assert_eq!(inflate(&z), None);
        assert_eq!(inflate(b"plain"), Some(b"plain".to_vec()));
    }

    /// A 2×2 table a phone made and nobody typed in (iOS, 2026-10-21), gzip + base64.
    const PHONE_BLANK: &[&str] = &[
        "H4sIAAAAAAAC/+NgEJrCx8EgwCDVy8fFxsUCZDJKBWT5cQhIaXEwCKkpqRhAgS4WAgak2DgYhZgMGIE0M5BmBtKs",
        "QJoDSLMBaV4pHi4uiNlAHpOUbpY2B6OUOgeTkLKSonNQSGJSTqpzfk5pbp5LZlFqcklmfp5PalpJSH5QZnpGidR5",
        "xibG04xcixi5qrh8hNje798DRFICYANBLgfTGoxgEUagCJMUmNZgkhLj4gDK/QcCfqA6OFuLiYMRhIVEgF4UcN8/",
        "Zdc0O58NW/8ompg/bY4GijIKCXRslzZpf+khtX1CwmqWOrGjQipcAlxMBiBvsUhBAwoswg4UYYOJIKlixVDFDhOR",
        "4sni4mACBg6LEBMajwmFx4zCY6F1SFy+5dZXeNKjYYXps9Rqi3hhSEiULeB1iFVzXbrz8ZdVur7zYqB+5AL6iBPF",
        "jzxAEW60kACp4sJQxYM1JFhReGwoPHYUHoeUmhHEfE6gaXwo5nMDRQTh5sPUAXUZ8KOoAyVMAbg6vSAdIQYsIYkj",
        "3EhWj+wOIQx3CNPLHUocmSmpeSWZJZVKYslF2DKeEktxak6aEltyUVB+ebESZ2iop4tnXkpqhRJnchFEbbESd3Jq",
        "Tg6UoyWenJ+rl1hQkJOq5xzkEqLnF+xXmpuUWoRFIrikKDMvXUsUQwJki5YYmjCwZCgFcrQ0MMSDUtMzi0tSi3xL",
        "c0oywxJzSlN9UhOLS7SUiVCJYTvQmqLUVC1JrMJ++SmpWNzrkliSiF04VcsQIZyXX5JarOfp7JyTX5oSXJmXDPS9",
        "f1IWMKQdgYFdBowG1zJgdCD7EKbFDegfkI7g1BxIxASXgAxXwlQZEuJYmpKZH5SanF+UAgpebcJq9NyKEtNzQVar",
        "YlMcUpSYV5xclFlQEpwKUSaOrgxabGNKAPWDJIwEHnPIZbx94qQ1MeuT0uaqqWuNBNq5omP9WF339HemNm5q7ftn",
        "hFHKGglcUoqI7r3svah/1rrP+k5J+4wwymcjgVOTnsYvMnO+Nl2xUaJ21UQzI4ySy0jgMMe39l/s/mH7/LPf5135",
        "8tQIoxyzkuGS4sJwpRATsFpi4mAEAHKl+GwZBwAA",
    ];

    /// A table a phone made and then typed into, cell by cell, with a row added and one
    /// removed along the way (iOS, 2026-10-21). Its cells' text is replaced by synthetic text
    /// of the same lengths; every merge record, run and clock is the phone's.
    const PHONE_TYPED: &[&str] = &[
        "H4sIAAAAAAAC/5WXfUwTdxjHe20p16PAcSDMU6CUt7NAxbo450SEIorWoqXo3IvSl4OWlRbKVcAti69TTJyZmc6J",
        "0+iWLYvbPzPuTadzW5YsZm/J4v7YjMl02aIyEufcH4ruud7TjnJH5y7A736f5/t7e+55fj9+pIo5XEyqaBW7v5jS",
        "UVp41TAqdlW3g6RZM6liKkxltfjUKPyJP6yOJBh1LQGlBkoNlGlQUlDqoMxmDRQV611Uqdma7iqSYCtJNVNqKrE5",
        "XW5PkLeFg9GeUFMgwnuFQDhk5zsFV9gZ6PIL7G1iK3GToL4iqBcJqoPRjZ07Az8sHetRnHys5IgYIYCo2VjJqVkm",
        "RtQ0ESOkkeA0bD5Fgv4+PNnQNvFuVpOE+Mvkwbrp1Rvn/zY81vrGiZIKZt3XxzKAEgxtOFZ3/uOTKzefqLGf/fHX",
        "ez8w8yiaUteKa9Wykv/UMZIORIeEiBE9EDJOmLKEKl2m0scJa+imSDX4UMuoJ9XUSTVNUk2bVEtLqunYb8GZFwjq",
        "OEFtouz/y5cP5LcFLTfWOi7ZRg7MO/5e48i8IslvH3158hH3KXvhzvq5dcSbjgJcvwFWm5G0/iwgmZO8JKoMMlWW",
        "opfSk2pkUk2fVKPYCqvUfyb0Rif1nwEkN9F/XCdGck6SjgTCJHRntc7TWqa0bSgk+Hkh4DV6+WDQKPCDQrVRGOrl",
        "fcZwyOg29vrDU7pbD58rOXSzMHQzYqErsWxkFDAtMhqZHlgashz8eGJbHY6QC+EhjZCOqgIICrE0gIpEVSG4TlLp",
        "UVWOfWWDikJWiWNmActAxiHLBGZANgtHENtm4gizaQZHyJoysGZC6DDL6SPnG/vmd7buff/o3pbvlub0+a/d/eWi",
        "DqxaRev1lNZRtJKK1jG06hWtf6JVo2i9hdY0RetfaFVe0W3Rylqc1bD5ymNjCv8kBWaeLDCnJQLT5/QwOiksp4w8",
        "DX6jVIk+EzZzmP03qufNRZ/ZF50b+aDn1uhpj//32Oy3G5xbDEz9A4R/iH/MCBpjXzTgfcboiYQHQsbO8KCxO9rT",
        "O+UEGzCwaJigRBqR5EBiSMSGhIG0kEgTktxEUixBYowlhcSakRUDi6fFUmRFsbSQ2DJkBcD0OEILshJIC4ksR2KC",
        "pJDICiSlkBISsSMpSyTESiTlkBAScSCp4LKRtCKp5Ggkq5BwXA6S1UhmcQwSJxIzl4ukDUkVl4fEhaSam4akHUkN",
        "l49kDRILV4BkLZLZ3ENIHkdSy01Hsg7JHI5F8gQSKzcDyZNI5nIzkTyF5GGuEH3/NJI68H0RsvXIFgErRrYBWT0w",
        "I7IOZIuBlSBzI3sUmAlH9cCpICVBKaqCuCE3gKoMVX2JVClH1QD2ZQNVBbJBZI3AKrHlEJzUUksOVc/BiRWLU1DN",
        "YnOoNHjfRmBTFWdmc2NoexwtB10Vwh1x2AKwGuELcbgMYA3CnXG4FKAF4a44bAY4G+FwHC4BWIsT2g1HCE5oDur2",
        "x3UrQGdF3QEicWzMTbGJaBU3kb8nbp8y652Jm7rMei9l2/toVStaN4+n6nkLWilF6za0Km+L28cnHBcy687xCQeC",
        "zDo8nmpFr6Sc88HxVOt9NeW4h1L2PJJyRYdFq4kM+PiQEBCGTPneiNJ/9iZtPx/sNOm8EWd4oN+kb29vaWoJ+fhB",
        "k94bkbT9pgzx8MCKucAb7rG4e3uDvMXmbHJZHG2OaI+HjygY2oRIINRlniYziKOY8ydhuHpEoWLmZNzJdwX6BT6y",
        "MhoUAmvcwShv5939grn0AZSy0WGYCM+bpytiR9jHK8y3yS24lTFvnvMvDoUFvt/SYrMFw1EfHL1eWH2rpxs83QDO",
        "3gifYclG+BwTVxhv0gzrEVu08UHpw7QJYucmudLlaoj6AmEn7w1HfKJ7q/5bY2mOuLt6xKHLlcSuiDvU740EeoU2",
        "XpIVTJbhvVBugPaiwUpfIYv8o1cbzS913zSd3LT/XSvd137twpqqVueZZwf/yOtYyFrps3s+vHjm58YTw0MvDwwM",
        "f3HISr/16cG6oHbx6NFPOiLrxywuq+yuZ6UXlmXssVau2HDknd2rr3iMn1tlNz8rPey/dGdfiUP19vWrpnv7Xrts",
        "ld19rLTvxo7y+ruLf9p1uX3P6/5T31tlN6EFhdQMSrYSRkMegasyaf8Hd6TLFqEPAAA=",
    ];

    /// What is kept of a table is Apple's own data, read by today's reader: a table kept
    /// before a fix to the reader reads with the fix (#289), and cells an older Skykeep kept
    /// already read are not shown as they were read then but asked of Apple again.
    #[test]
    fn a_kept_table_is_read_by_the_reader_of_today() {
        let mut library = quince_core::Library::in_memory().unwrap();
        let raw = PHONE_TYPED.concat();
        library.set_state(&state_key("T"), &raw).unwrap();
        let read = stored(&library, "T");
        assert!(read.is_some());
        assert_eq!(read, cells_from_base64(&raw));

        library
            .set_state(&state_key("T"), r#"[["",""],["",""]]"#)
            .unwrap();
        assert_eq!(stored(&library, "T"), None);
    }

    fn phone(parts: &[&str]) -> Vec<u8> {
        use base64::Engine;
        let raw = base64::engine::general_purpose::STANDARD
            .decode(parts.concat())
            .unwrap();
        inflate(&raw).unwrap()
    }

    fn editor(first: u8) -> CellEditor {
        CellEditor {
            replica: [first; 16],
            unix_seconds: 1_792_600_000,
            paragraph: [0x5a; 16],
        }
    }

    fn data(document: &[u8]) -> Vec<u8> {
        let version = fields(live_version(document).unwrap().1).unwrap();
        let data = bytes(&version, 3).next().unwrap().to_vec();
        data
    }

    fn writers(document: &[u8]) -> TableWriters {
        TableWriters::read(bytes(&fields(&data(document)).unwrap(), 7).next().unwrap()).unwrap()
    }

    /// Data fields 1 (version vector) and 6 (uuids), as written.
    fn structure_clocks(document: &[u8]) -> (Vec<Vec<u8>>, Vec<Vec<u8>>) {
        let d = data(document);
        let f = fields(&d).unwrap();
        (
            bytes(&f, 1).map(<[u8]>::to_vec).collect(),
            bytes(&f, 6).map(<[u8]>::to_vec).collect(),
        )
    }

    /// Each object's texts as pieces whose writer is a uuid, not a number: who wrote what.
    /// A piece with its writer as a uuid (none for the markers): writer, clock, length, deleted.
    type Owned = (Option<[u8; 16]>, u64, u64, bool);

    fn attributed(document: &[u8]) -> Vec<Vec<Owned>> {
        let list = writers(document);
        let d = data(document);
        bytes(&fields(&d).unwrap(), 3)
            .map(|o| {
                let (kind, body) = match fields(o).unwrap().first().unwrap() {
                    (k, Wire::Bytes(b)) => (*k, *b),
                    _ => unreachable!(),
                };
                let text = match kind {
                    10 => body.to_vec(),
                    16 => {
                        let a = bytes(&fields(body).unwrap(), 1).next().unwrap();
                        let s = bytes(&fields(a).unwrap(), 1).next().unwrap();
                        bytes(&fields(s).unwrap(), 1).next().unwrap().to_vec()
                    }
                    _ => return Vec::new(),
                };
                read_pieces(&text)
                    .unwrap()
                    .iter()
                    .map(|p| {
                        let who = (p.id.0 > 0).then(|| list.0[p.id.0 as usize - 1].0);
                        (who, p.id.1, p.length, p.deleted)
                    })
                    .collect()
            })
            .collect()
    }

    /// Field numbers in order, a repeat folded into one.
    fn tags(message: &[u8]) -> Vec<u64> {
        let mut out: Vec<u64> = Vec::new();
        for (t, _) in fields(message).unwrap() {
            if out.last() != Some(&t) {
                out.push(t);
            }
        }
        out
    }

    fn cell_text(document: &[u8], row: usize, column: usize) -> Vec<u8> {
        let at = cell_object(document, row, column).unwrap();
        let d = data(document);
        let object = bytes(&fields(&d).unwrap(), 3).nth(at).unwrap().to_vec();
        let text = bytes(&fields(&object).unwrap(), 10)
            .next()
            .unwrap()
            .to_vec();
        text
    }

    fn dominates(after: &TableWriters, before: &TableWriters) -> bool {
        let ge =
            before.0.iter().all(|(u, c)| {
                after.0.iter().find(|(v, _)| v == u).is_some_and(|(_, d)| {
                    d.len() >= c.len() && d.iter().zip(c).all(|(x, y)| x >= y)
                })
            });
        ge && after != before
    }

    #[test]
    fn the_phone_documents_read_as_phone_tables() {
        assert_eq!(
            cells(&phone(PHONE_BLANK)).unwrap(),
            vec![vec![String::new(); 2]; 2]
        );
        let typed = cells(&phone(PHONE_TYPED)).unwrap();
        assert_eq!(typed.len(), 2);
        assert_eq!(typed[1][1], "");
        assert_eq!(typed[0][0].encode_utf16().count(), 6);
        // One writer, the phone, its list sorted as every list Apple writes is.
        assert_eq!(writers(&phone(PHONE_TYPED)).0.len(), 1);
    }

    /// Writers that sort before the phone's (as this installation's 6b… does) and after it.
    /// `document` with the cell at (`row`, `column`) keyed in its column by the row's
    /// element object instead of its identity: one of the shapes `apple_cloud_notes_parser` takes, and
    /// one that read as #289's empty cells did.
    fn keyed_by_element(document: &[u8], row: usize, column: usize) -> Vec<u8> {
        let version = fields(live_version(document).unwrap().1).unwrap();
        let data = fields(bytes(&version, 3).next().unwrap()).unwrap();
        let doc = Doc {
            objects: bytes(&data, 3).collect(),
            keys: bytes(&data, 4)
                .map(|k| String::from_utf8_lossy(k).into_owned())
                .collect(),
            uuids: bytes(&data, 6).collect(),
        };
        let root = doc.custom(0).unwrap();
        let at = |name: &str| object_index(root[name]).unwrap();
        let by_uuid = doc.uuid_objects();
        let (element, identity) = doc.ordered_pairs(at("crRows"), &by_uuid).unwrap()[row];
        let column_identity = doc.ordered_pairs(at("crColumns"), &by_uuid).unwrap()[column].1;
        let inner =
            Doc::dictionary(doc.object(at("cellColumns")).unwrap().1).unwrap()[&column_identity];
        let (_, body) = doc.object(inner).unwrap();
        assert!(
            element < 128 && identity < 128,
            "one-byte indexes keep every length"
        );
        // An entry's key: field 1, an object id of two bytes, its field 6 the index.
        let key = [0x0a, 0x02, 0x30, u8::try_from(identity).unwrap()];
        let found = body.windows(4).position(|w| w == key).unwrap();
        let start = body.as_ptr() as usize - document.as_ptr() as usize + found + 3;
        let mut out = document.to_vec();
        out[start] = u8::try_from(element).unwrap();
        out
    }

    /// #289: a cell keyed by its row's element, not the row's identity, reads and edits as the
    /// same cell — it was read as empty.
    #[test]
    fn a_cell_keyed_by_its_rows_element_is_still_that_cell() {
        let base = phone(PHONE_TYPED);
        let shown = cells(&base).unwrap();
        assert!(!shown[0][0].is_empty());
        let rekeyed = keyed_by_element(&base, 0, 0);
        assert_ne!(rekeyed, base);
        assert_eq!(cells(&rekeyed).unwrap(), shown);
        let edited = with_cell_by(&rekeyed, 0, 0, "Synthetic", &editor(0x10)).unwrap();
        let mut expected = shown.clone();
        expected[0][0] = "Synthetic".into();
        assert_eq!(cells(&edited).unwrap(), expected);
    }

    #[test]
    fn an_edit_to_a_phone_typed_table_reads_back_and_its_clocks_dominate() {
        let base = phone(PHONE_TYPED);
        for first in [0x10, 0x6b, 0xf0] {
            let out = with_cell_by(&base, 1, 1, "Synthetic", &editor(first)).unwrap();
            let mut expected = cells(&base).unwrap();
            expected[1][1] = "Synthetic".into();
            assert_eq!(cells(&out).unwrap(), expected);
            assert!(dominates(&writers(&out), &writers(&base)));
            // And an edit on top of that one dominates it in turn, as the same writer.
            let again = with_cell_by(&out, 1, 1, "Synth", &editor(first)).unwrap();
            assert_eq!(cells(&again).unwrap()[1][1], "Synth");
            assert!(dominates(&writers(&again), &writers(&out)));
            assert_eq!(writers(&again).0.len(), 2);
            // The table's structure clock is a phone's to move, not a text edit's.
            assert_eq!(structure_clocks(&again), structure_clocks(&base));
        }
    }

    #[test]
    fn a_round_trip_keeps_every_phone_replica_and_who_wrote_what() {
        let base = phone(PHONE_TYPED);
        let before = attributed(&base);
        // Into the middle of a typed cell, by a writer that sorts first.
        let old = cells(&base).unwrap()[0][1].clone();
        let mut text = old.clone();
        text.insert_str(4, "XY");
        let out = with_cell_by(&base, 0, 1, &text, &editor(0x01)).unwrap();
        assert_eq!(cells(&out).unwrap()[0][1], text);
        let after = attributed(&out);
        let edited = cell_object(&base, 0, 1).unwrap();
        for (i, (b, a)) in before.iter().zip(&after).enumerate() {
            if i == edited {
                // Every character the phone wrote is still the phone's, live or deleted.
                let live = |v: &[Owned]| {
                    v.iter()
                        .filter(|p| p.0.is_some())
                        .flat_map(|&(w, c, n, d)| (c..c + n).map(move |k| (w, k, d)))
                        .collect::<Vec<_>>()
                };
                let mine = Some([0x01; 16]);
                let theirs: Vec<_> = live(a).into_iter().filter(|p| p.0 != mine).collect();
                assert_eq!(theirs, live(b));
            } else {
                assert_eq!(a, b, "object {i} attributed as the phone wrote it");
            }
        }
        // Every replica entry the phone wrote is kept: its clocks, the structure's clock and
        // its uuids.
        let w = writers(&out);
        for (u, c) in &writers(&base).0 {
            assert_eq!(w.0.iter().find(|(v, _)| v == u).map(|x| &x.1), Some(c));
        }
        assert_eq!(structure_clocks(&out), structure_clocks(&base));
        assert_eq!(w.0[0].0, [0x01; 16], "the new writer at its sorted place");
    }

    /// What a write changes, against what a phone's own edits changed (blank → typed): the
    /// same fields in the same order, at every level, and nothing else.
    #[test]
    fn a_write_mirrors_a_phone_write_field_for_field() {
        let blank = phone(PHONE_BLANK);
        let typed = phone(PHONE_TYPED);
        let ours = with_cell_by(&blank, 0, 0, "Hi there", &editor(0xf0)).unwrap();

        // The document: version vector, the empty field 2 a phone adds, objects, keys, types,
        // uuids, writers.
        assert_eq!(tags(&data(&ours)), tags(&data(&typed)));
        assert_eq!(tags(&data(&ours)), vec![1, 2, 3, 4, 5, 6, 7]);
        assert!(!fields(&data(&blank)).unwrap().iter().any(|(t, _)| *t == 2));

        // The cell: text, records, runs.
        let phone_cell = cell_text(&typed, 0, 0);
        let our_cell = cell_text(&ours, 0, 0);
        assert_eq!(tags(&our_cell), tags(&phone_cell));
        assert_eq!(tags(&our_cell), vec![2, 3, 5]);
        let pieces = |c: &[u8]| -> Vec<Vec<u8>> {
            bytes(&fields(c).unwrap(), 3).map(<[u8]>::to_vec).collect()
        };
        let (p, o) = (pieces(&phone_cell), pieces(&our_cell));
        assert_eq!(p.len(), 3, "start, the typed stretch, end");
        assert_eq!(o.len(), 3);
        for (a, b) in p.iter().zip(&o) {
            assert_eq!(tags(a), tags(b));
            for t in [1, 3] {
                assert_eq!(
                    tags(bytes(&fields(a).unwrap(), t).next().unwrap()),
                    vec![1, 2]
                );
                assert_eq!(
                    tags(bytes(&fields(b).unwrap(), t).next().unwrap()),
                    vec![1, 2]
                );
            }
        }
        // The run: length, paragraph style {9: uuid}, time.
        let runs = |c: &[u8]| -> Vec<Vec<u8>> {
            bytes(&fields(c).unwrap(), 5).map(<[u8]>::to_vec).collect()
        };
        let (pr, or) = (runs(&phone_cell), runs(&our_cell));
        assert_eq!(or.len(), 1);
        assert_eq!(tags(&pr[0]), tags(&or[0]));
        assert_eq!(tags(&or[0]), vec![1, 2, 13]);
        let style = |r: &[u8]| bytes(&fields(r).unwrap(), 2).next().unwrap().to_vec();
        assert_eq!(tags(&style(&pr[0])), vec![9]);
        assert_eq!(style(&or[0]), [&[0x4a, 16][..], &[0x5a; 16]].concat());
        assert_eq!(int(&fields(&or[0]).unwrap(), 13), Some(1_792_600_000));

        // The writers: each entry {1: uuid, 2: {1: chars}, 2: {1: stamps}}, sorted.
        let w = writers(&ours);
        assert_eq!(w.0.len(), 2);
        assert!(w.0.iter().all(|(_, c)| c.len() == 2));
        assert_eq!(w.0[1], ([0xf0; 16], vec![8, 1]));
        assert_eq!(w.0[0], writers(&blank).0[0], "the phone's entry as it was");

        // Nothing else moved: every other object byte for byte, the structure clock too.
        let edited = cell_object(&blank, 0, 0).unwrap();
        let (b, o) = (data(&blank), data(&ours));
        let objects = |d: &[u8]| -> Vec<Vec<u8>> {
            bytes(&fields(d).unwrap(), 3).map(<[u8]>::to_vec).collect()
        };
        for (i, (x, y)) in objects(&b).iter().zip(objects(&o).iter()).enumerate() {
            if i != edited {
                assert_eq!(x, y, "object {i}");
            }
        }
        assert_eq!(structure_clocks(&ours), structure_clocks(&blank));
    }

    /// A deletion is stamped when it is made, as each of the phone's are; the characters stay.
    #[test]
    fn a_deletion_is_stamped_and_kept_as_a_phone_keeps_one() {
        let blank = phone(PHONE_BLANK);
        let one = with_cell_by(&blank, 1, 0, "Hello", &editor(0xf0)).unwrap();
        let two = with_cell_by(&one, 1, 0, "Help", &editor(0xf0)).unwrap();
        assert_eq!(cells(&two).unwrap()[1][0], "Help");
        let pieces = read_pieces(&cell_text(&two, 1, 0)).unwrap();
        let me = 2;
        let deleted: Vec<_> = pieces.iter().filter(|p| p.deleted).collect();
        assert_eq!(deleted.len(), 1);
        assert_eq!(
            (deleted[0].id, deleted[0].length),
            ((me, 3), 2),
            "\"lo\" kept, deleted"
        );
        assert_eq!(deleted[0].stamp, (me, 1), "stamped with the next timestamp");
        let typed = pieces
            .iter()
            .find(|p| !p.deleted && p.id == (me, 5))
            .unwrap();
        assert_eq!((typed.length, typed.stamp), (1, (me, 2)));
        // The runs still cover the text exactly.
        let runs: u64 = bytes(&fields(&cell_text(&two, 1, 0)).unwrap(), 5)
            .map(|r| run_units(r).unwrap())
            .sum();
        assert_eq!(runs, 4);
        assert_eq!(writers(&two).0[1].1, vec![6, 3]);
    }

    /// A list this app once wrote out of order cannot be read the way Apple reads it, so it is
    /// not written to.
    #[test]
    fn a_new_blank_table_decodes_and_edits_cleanly() {
        let blank = blank_2x2_base64().unwrap();
        assert_eq!(cells_from_base64(&blank).unwrap(), vec![vec![String::new(); 2]; 2]);
        let updated = with_cell_in_base64(&blank, 0, 0, "A1")
            .expect("with_cell_in_base64 must succeed on blank_2x2_base64");
        assert_eq!(cells_from_base64(&updated).unwrap()[0][0], "A1");
    }

    #[test]
    fn an_unsorted_writer_list_is_refused() {
        let mut w = writers(&phone(PHONE_BLANK));
        w.0.insert(0, ([0xff; 16], vec![1, 1]));
        assert!(TableWriters::read(&w.encode()).is_none());
    }

    #[test]
    fn icloud_web_empty_clock_writer_reads_cleanly() {
        // Exact bytes observed from iCloud Notes Web (c5fb1e32) where clock 0 is encoded as 12 00.
        let raw_hex = "0a180a101656ca1985382df9840723999c40b9f9120012020803\
                       0a1a0a102f93fe1f08ec46e0b82fc18b8448103d1202080612020802\
                       0a1a0a10e3081e68ede4422a916af222b37a95ad1202080212020801";
        let bytes: Vec<u8> = (0..raw_hex.len())
            .step_by(2)
            .map(|i| u8::from_str_radix(&raw_hex[i..i + 2], 16).unwrap())
            .collect();
        let w = TableWriters::read(&bytes).expect("empty clock message must decode as 0");
        assert_eq!(w.0.len(), 3);
        assert_eq!(w.0[0].1, vec![0, 3]);
    }

    #[test]
    fn adding_and_deleting_rows_and_columns_round_trips_with_clocks() {
        let base = phone(PHONE_TYPED);
        let before = cells(&base).unwrap();
        let before_vv = structure_clocks(&base).0;
        let e = editor(0x22);

        // Add row after row 0
        let with_row = with_added_slice_by(&base, true, 0, &e, [0xaa; 16], [0xab; 16]).unwrap();
        let after_row = cells(&with_row).unwrap();
        assert_eq!(after_row.len(), before.len() + 1);
        assert_eq!(after_row[0], before[0]);
        assert_eq!(after_row[1], vec![String::new(); before[0].len()]);
        assert_eq!(after_row[2], before[1]);
        assert!(dominates(&writers(&with_row), &writers(&base)));
        assert_ne!(structure_clocks(&with_row).0, before_vv);

        // Edit the newly added row cell to prove its cell text object and writers are valid
        let edited_new = with_cell_by(&with_row, 1, 0, "Added", &e).unwrap();
        assert_eq!(cells(&edited_new).unwrap()[1][0], "Added");

        // Add column after col 0
        let with_col = with_added_slice_by(&edited_new, false, 0, &e, [0xba; 16], [0xbb; 16]).unwrap();
        let after_col = cells(&with_col).unwrap();
        assert_eq!(after_col[0].len(), before[0].len() + 1);
        assert_eq!(after_col[1][0], "Added");
        assert_eq!(after_col[1][1], "");

        // Delete the added column
        let del_col = with_deleted_slice_by(&with_col, false, 1, &e).unwrap();
        assert_eq!(cells(&del_col).unwrap(), cells(&edited_new).unwrap());

        // Delete the added row
        let del_row = with_deleted_slice_by(&del_col, true, 1, &e).unwrap();
        assert_eq!(cells(&del_row).unwrap(), before);
        assert!(dominates(&writers(&del_row), &writers(&del_col)));

        // Delete column 0 on PHONE_BLANK (leaves 2x1)
        let blank = phone(PHONE_BLANK);
        let b_del_col = with_deleted_slice_by(&blank, false, 0, &e).unwrap();
        assert_eq!(cells(&b_del_col).unwrap(), vec![vec![""], vec![""]]);
        // Refuses deleting the last remaining column
        assert!(with_deleted_slice_by(&b_del_col, false, 0, &e).is_none());
    }

    #[test]
    fn slice_biu_formatting_writes_runs_and_timestamps_and_reads_back() {
        let base = phone(PHONE_TYPED);
        let e = editor(0x33);
        let bolded = with_slice_format_by(&base, true, 0, 1, true, &e).unwrap();
        let fmts = cell_formats(&bolded).unwrap();
        assert_eq!(fmts[0][0] & 1, 1);
        assert_eq!(fmts[1][1], 0);
        // Verify field 13 Unix-second timestamp was stamped
        let ct = cell_text(&bolded, 0, 0);
        let run0 = bytes(&fields(&ct).unwrap(), 5).next().unwrap();
        assert_eq!(int(&fields(run0).unwrap(), 13), Some(e.unix_seconds));
        let run_tags: Vec<u64> = fields(run0).unwrap().into_iter().map(|(t, _)| t).collect();
        let mut sorted_tags = run_tags.clone();
        sorted_tags.sort_unstable();
        assert_eq!(run_tags, sorted_tags, "attribute run tags must be strictly ascending");
        // Verify live piece CRDT timestamp strictly advanced past base writer clocks
        let old_max_stamp = writers(&base).0.iter().filter_map(|(_, c)| c.get(1).copied()).max().unwrap_or(0);
        let new_piece_stamp = read_pieces(&ct).unwrap().iter().find(|p| !p.deleted && p.length > 0).unwrap().stamp.1;
        assert!(new_piece_stamp > old_max_stamp, "piece CRDT stamp must advance past all writer clocks");
        assert!(dominates(&writers(&bolded), &writers(&base)));

        // Add italic + underline + strike to column 0 (row 0 already bold, row 1 not bold)
        let all = with_slice_format_by(&bolded, false, 0, 2, true, &e).unwrap();
        let all = with_slice_format_by(&all, false, 0, 4, true, &e).unwrap();
        let all = with_slice_format_by(&all, false, 0, 8, true, &e).unwrap();
        assert_eq!(cell_formats(&all).unwrap()[0][0], 1 | 2 | 4 | 8);
        assert_eq!(cell_formats(&all).unwrap()[1][0], 2 | 4 | 8);
        let ct_all = cell_text(&all, 0, 0);
        let run_all = bytes(&fields(&ct_all).unwrap(), 5).next().unwrap();
        let run_all_tags: Vec<u64> = fields(run_all).unwrap().into_iter().map(|(t, _)| t).collect();
        let mut sorted_all = run_all_tags.clone();
        sorted_all.sort_unstable();
        assert_eq!(run_all_tags, sorted_all, "field 13 must stay after 6 and 7");
        // Clear bold on row 0
        let cleared = with_slice_format_by(&all, true, 0, 1, false, &e).unwrap();
        assert_eq!(cell_formats(&cleared).unwrap()[0][0], 2 | 4 | 8);
    }

    #[test]
    fn moving_rows_and_columns_preserves_cell_formatting_and_clocks() {
        let base = phone(PHONE_TYPED);
        let before = cells(&base).unwrap();
        let e = editor(0x44);
        // Format cell (0, 0) as bold + underline
        let styled = with_cell_format_by(&base, 0, 0, 1, true, &e).unwrap();
        let styled = with_cell_format_by(&styled, 0, 0, 4, true, &e).unwrap();
        assert_eq!(cell_formats(&styled).unwrap()[0][0], 1 | 4);

        // Move col 0 -> col 1 atomically
        let col_moved = with_moved_slice_by(&styled, false, 0, 1, &e).unwrap();
        assert_eq!(cells(&col_moved).unwrap()[0][1], before[0][0]);
        assert_eq!(cells(&col_moved).unwrap()[1][1], before[1][0]);
        assert_eq!(cells(&col_moved).unwrap()[0][0], before[0][1]);
        assert_eq!(cells(&col_moved).unwrap()[1][0], before[1][1]);
        assert_eq!(cell_formats(&col_moved).unwrap()[0][1], 1 | 4);
        assert!(dominates(&writers(&col_moved), &writers(&styled)));

        // Move row 0 -> row 1 atomically
        let row_moved = with_moved_slice_by(&col_moved, true, 0, 1, &e).unwrap();
        assert_eq!(cells(&row_moved).unwrap()[1][1], before[0][0]);
        assert_eq!(cell_formats(&row_moved).unwrap()[1][1], 1 | 4);
        let runs = cell_format_runs(&row_moved).unwrap();
        assert!(runs.iter().any(|r| r.row == 1 && r.col == 1 && (r.bits & 5) == 5));
    }
}
