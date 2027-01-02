package com.moss.notes

import com.moss.notes.data.DateFilterOption
import com.moss.notes.data.FilterMatchMode
import com.moss.notes.data.FolderDisplayPrefs
import com.moss.notes.data.MathResultsMode
import com.moss.notes.data.NoteAccountType
import com.moss.notes.data.NoteAttachmentModel
import com.moss.notes.data.NoteFolderModel
import com.moss.notes.data.NoteItemModel
import com.moss.notes.data.NoteSortBy
import com.moss.notes.data.NoteSpanModel
import com.moss.notes.data.NotesPreferences
import com.moss.notes.data.OutboxChangeItem
import com.moss.notes.data.OutboxItemStatus
import com.moss.notes.data.SmartFilterConfig
import com.moss.notes.data.SmartFilterEngine
import com.moss.notes.data.TextRangeOffset
import com.moss.notes.data.replaceTextAtomically
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LocalPersistenceAndSearchTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun replacingLocalNotesPublishesWholeDocumentWithoutTruncatingOpenReaders() {
        val dir = java.nio.file.Files.createTempDirectory("notes_atomic_test").toFile()
        try {
            val file = File(dir, "local_notes.json")
            val previous = json.encodeToString(listOf(NoteItemModel(guid = "note", body = "First")))
            file.replaceTextAtomically(previous)
            file.bufferedReader().use { reader ->
                file.replaceTextAtomically("[]")
                assertEquals(previous, reader.readText())
            }
            assertEquals("[]", file.readText())
            assertEquals(listOf(file), dir.listFiles()?.toList())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun localJsonRoundTripForFoldersNotesPrefsAndOutbox() {
        val tempDir = java.nio.file.Files.createTempDirectory("notes_persist_test").toFile()
        try {
            val folder = NoteFolderModel(
                guid = "local-folder-1",
                title = "研究笔记",
                account = NoteAccountType.LOCAL,
                parentGuid = "local-root",
                isSmart = true,
                smartFilter = SmartFilterConfig(
                    matchMode = FilterMatchMode.ANY,
                    tagFilterOn = true,
                    selectedTags = listOf("#ai", "#rust"),
                    createdDate = DateFilterOption.RELATIVE_RANGE,
                    createdRelativeDays = 14,
                ),
            )
            val note = NoteItemModel(
                guid = "local-note-1",
                folderGuid = folder.guid,
                title = "Skykeep Sync",
                body = "Skykeep Sync\n#rust\n12+34=46",
                spans = listOf(
                    NoteSpanModel(start = 0, length = 12, style = 0, bold = true),
                    NoteSpanModel(start = 13, length = 5, emphasis = 2, link = "https://rust-lang.org"),
                ),
                attachments = listOf(
                    NoteAttachmentModel(
                        id = "tbl-1",
                        kind = "table",
                        name = "Metrics",
                        tableRows = listOf(listOf("K", "V"), listOf("Latency", "12ms")),
                    ),
                ),
                pinned = true,
                createdAt = 1_700_000_000L,
                modifiedAt = 1_700_000_500L,
            )
            val prefs = NotesPreferences(
                mathResultsMode = MathResultsMode.INSERT,
                lastHighlightColor = 4,
                customFolderOrder = listOf("local-folder-1"),
                folderPrefs = mapOf("local-folder-1" to FolderDisplayPrefs(sortBy = NoteSortBy.TITLE, newestFirst = false)),
            )
            val outbox = listOf(
                OutboxChangeItem(
                    id = "ob-1",
                    kind = "save",
                    targetGuid = note.guid,
                    description = "Save Skykeep Sync",
                    status = OutboxItemStatus.REFUSED,
                    errorMessage = "ADP paused",
                ),
            )

            val foldersFile = File(tempDir, "local_folders.json").apply { replaceTextAtomically(json.encodeToString(listOf(folder))) }
            val notesFile = File(tempDir, "local_notes.json").apply { replaceTextAtomically(json.encodeToString(listOf(note))) }
            val prefsFile = File(tempDir, "notes_prefs.json").apply { replaceTextAtomically(json.encodeToString(prefs)) }
            val outboxFile = File(tempDir, "outbox.json").apply { replaceTextAtomically(json.encodeToString(outbox)) }

            assertEquals(listOf(folder), json.decodeFromString<List<NoteFolderModel>>(foldersFile.readText()))
            assertEquals(listOf(note), json.decodeFromString<List<NoteItemModel>>(notesFile.readText()))
            assertEquals(prefs, json.decodeFromString<NotesPreferences>(prefsFile.readText()))
            assertEquals(outbox, json.decodeFromString<List<OutboxChangeItem>>(outboxFile.readText()))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun searchNotesProducesUtf16HighlightOffsetsAndRanksTitleMatchesFirst() {
        val notes = listOf(
            NoteItemModel(
                guid = "n-body",
                title = "Meeting Notes",
                body = "Meeting Notes\nDiscuss Skykeep sync architecture",
                modifiedAt = 200L,
            ),
            NoteItemModel(
                guid = "n-title",
                title = "Skykeep Sync Plan",
                body = "Skykeep Sync Plan\nDetails here",
                modifiedAt = 100L,
            ),
            NoteItemModel(
                guid = "n-rust-only",
                title = "CloudKit Record",
                body = "Encrypted payload",
                modifiedAt = 300L,
            ),
        )

        val hits = SmartFilterEngine.searchWithHighlights(
            notes = notes,
            query = "skykeep sync",
            extraBoostedGuids = setOf("n-rust-only"),
        )

        // Title match should rank above body-only match and rust-only boost
        assertEquals("n-title", hits[0].note.guid)
        assertEquals(
            listOf(TextRangeOffset(0, 7), TextRangeOffset(8, 12)),
            hits[0].titleRanges,
        )
        assertTrue(hits.any { it.note.guid == "n-body" && it.bodyRanges.size == 2 })
        assertTrue(hits.any { it.note.guid == "n-rust-only" })
    }
}
