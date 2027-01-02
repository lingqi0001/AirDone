package com.moss.notes

import com.moss.notes.data.AttachmentFilterOption
import com.moss.notes.data.ChecklistFilterOption
import com.moss.notes.data.DateFilterOption
import com.moss.notes.data.FilterMatchMode
import com.moss.notes.data.FolderFilterOption
import com.moss.notes.data.NoteAccountType
import com.moss.notes.data.NoteAttachmentModel
import com.moss.notes.data.NoteFolderModel
import com.moss.notes.data.NoteItemModel
import com.moss.notes.data.NoteSortBy
import com.moss.notes.data.NoteSpanModel
import com.moss.notes.data.SmartFilterConfig
import com.moss.notes.data.SmartFilterEngine
import com.moss.notes.data.TagsFilterOption
import com.moss.notes.data.ToggleFilterOption
import com.moss.notes.ui.groupNotesByDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SmartFilterAndListTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 6, 15)
    private val nowEpoch = today.atTime(12, 0).toEpochSecond(zone)

    private fun epochOn(date: LocalDate): Long = date.atTime(10, 0).toEpochSecond(zone)

    private val sampleNotes = listOf(
        NoteItemModel(
            guid = "n1",
            folderGuid = "f-work",
            title = "Alpha Project",
            body = "Alpha Project\n#work #urgent\nTask 1",
            spans = listOf(NoteSpanModel(start = 28, length = 6, style = 103, checked = false)),
            attachments = listOf(
                NoteAttachmentModel(id = "a1", kind = "image", name = "photo.jpg"),
                NoteAttachmentModel(id = "a2", kind = "audio", name = "call.m4a"),
            ),
            pinned = true,
            locked = false,
            isQuickNote = true,
            createdAt = epochOn(today),
            modifiedAt = epochOn(today),
        ),
        NoteItemModel(
            guid = "n2",
            folderGuid = "f-personal",
            title = "Beta Checklist",
            body = "Beta Checklist\n#home\nDone item",
            spans = listOf(NoteSpanModel(start = 21, length = 9, style = 103, checked = true)),
            attachments = listOf(
                NoteAttachmentModel(id = "a3", kind = "drawing", name = "sketch.png"),
                NoteAttachmentModel(id = "a4", kind = "scan", name = "receipt.pdf"),
            ),
            pinned = false,
            locked = true,
            isQuickNote = false,
            createdAt = epochOn(today.minusDays(1)),
            modifiedAt = epochOn(today.minusDays(1)),
        ),
        NoteItemModel(
            guid = "n3",
            folderGuid = "f-work",
            title = "Gamma Docs",
            body = "Gamma Docs\nPlain note without tags",
            spans = emptyList(),
            attachments = listOf(
                NoteAttachmentModel(id = "a5", kind = "document", name = "spec.pdf"),
                NoteAttachmentModel(id = "a6", kind = "map", name = "Office"),
                NoteAttachmentModel(id = "a7", kind = "website", name = "Docs", url = "https://example.com"),
            ),
            pinned = false,
            locked = false,
            isQuickNote = false,
            createdAt = epochOn(today.minusDays(5)),
            modifiedAt = epochOn(today.minusDays(3)),
        ),
        NoteItemModel(
            guid = "n4",
            folderGuid = "f-archive",
            title = "Delta Archive",
            body = "Delta Archive\n#archive",
            spans = emptyList(),
            attachments = emptyList(),
            pinned = false,
            locked = false,
            isQuickNote = true,
            createdAt = epochOn(today.minusDays(20)),
            modifiedAt = epochOn(today.minusDays(18)),
        ),
        NoteItemModel(
            guid = "n5",
            folderGuid = "f-archive",
            title = "Epsilon Old",
            body = "Epsilon Old",
            spans = emptyList(),
            attachments = emptyList(),
            pinned = false,
            locked = true,
            isQuickNote = false,
            createdAt = epochOn(today.minusDays(60)),
            modifiedAt = epochOn(today.minusDays(45)),
        ),
    )

    @Test
    fun emptySmartFilterReturnsEmpty() {
        val result = SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(), nowEpoch, zone)
        assertTrue(result.isEmpty())
    }

    @Test
    fun condition1_tagsAnyAndMultiSelect() {
        val anyTag = SmartFilterEngine.evaluate(
            sampleNotes,
            SmartFilterConfig(tagFilterOn = true),
            nowEpoch,
            zone,
        )
        assertEquals(listOf("n1", "n2", "n4"), anyTag.map { it.guid })

        val multiSelected = SmartFilterEngine.evaluate(
            sampleNotes,
            SmartFilterConfig(tagFilterOn = true, selectedTags = listOf("#urgent", "archive")),
            nowEpoch,
            zone,
        )
        assertEquals(listOf("n1", "n4"), multiSelected.map { it.guid })
    }

    @Test
    fun condition1_allFiveTagModesAndExcludedTags() {
        val noTags = SmartFilterEngine.evaluate(
            sampleNotes,
            SmartFilterConfig(tagFilterMode = TagsFilterOption.NO_TAGS),
            nowEpoch,
            zone,
        )
        assertEquals(listOf("n3", "n5"), noTags.map { it.guid })

        val anyTag = SmartFilterEngine.evaluate(
            sampleNotes,
            SmartFilterConfig(tagFilterMode = TagsFilterOption.ANY_TAG),
            nowEpoch,
            zone,
        )
        assertEquals(listOf("n1", "n2", "n4"), anyTag.map { it.guid })

        val anySelectedWithExclude = SmartFilterEngine.evaluate(
            sampleNotes,
            SmartFilterConfig(
                tagFilterMode = TagsFilterOption.ANY_SELECTED_TAGS,
                selectedTags = listOf("urgent", "home", "archive"),
                excludedTags = listOf("archive"),
            ),
            nowEpoch,
            zone,
        )
        assertEquals(listOf("n1", "n2"), anySelectedWithExclude.map { it.guid })

        val allSelected = SmartFilterEngine.evaluate(
            sampleNotes,
            SmartFilterConfig(
                tagFilterMode = TagsFilterOption.ALL_SELECTED_TAGS,
                selectedTags = listOf("work", "urgent"),
            ),
            nowEpoch,
            zone,
        )
        assertEquals(listOf("n1"), allSelected.map { it.guid })
    }

    @Test
    fun condition2And3_createdAndEditedDatesAllVariants() {
        // TODAY
        assertEquals(
            listOf("n1"),
            SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(createdDate = DateFilterOption.TODAY), nowEpoch, zone).map { it.guid },
        )
        // YESTERDAY
        assertEquals(
            listOf("n2"),
            SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(createdDate = DateFilterOption.YESTERDAY), nowEpoch, zone).map { it.guid },
        )
        // LAST_7_DAYS
        assertEquals(
            listOf("n1", "n2", "n3"),
            SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(createdDate = DateFilterOption.LAST_7_DAYS), nowEpoch, zone).map { it.guid },
        )
        // LAST_30_DAYS
        assertEquals(
            listOf("n1", "n2", "n3", "n4"),
            SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(createdDate = DateFilterOption.LAST_30_DAYS), nowEpoch, zone).map { it.guid },
        )
        // RELATIVE_RANGE (last 4 days on editedDate -> n1(0d), n2(1d), n3(3d))
        assertEquals(
            listOf("n1", "n2", "n3"),
            SmartFilterEngine.evaluate(
                sampleNotes,
                SmartFilterConfig(editedDate = DateFilterOption.RELATIVE_RANGE, editedRelativeDays = 4),
                nowEpoch,
                zone,
            ).map { it.guid },
        )
        // SPECIFIC_RANGE (today-25d .. today-4d on createdDate -> n3(5d), n4(20d))
        assertEquals(
            listOf("n3", "n4"),
            SmartFilterEngine.evaluate(
                sampleNotes,
                SmartFilterConfig(
                    createdDate = DateFilterOption.SPECIFIC_RANGE,
                    createdDateStartEpochSec = epochOn(today.minusDays(25)),
                    createdDateEndEpochSec = epochOn(today.minusDays(4)),
                ),
                nowEpoch,
                zone,
            ).map { it.guid },
        )
        // ON_DATE
        assertEquals(
            listOf("n3"),
            SmartFilterEngine.evaluate(
                sampleNotes,
                SmartFilterConfig(
                    editedDate = DateFilterOption.ON_DATE,
                    editedDateStartEpochSec = epochOn(today.minusDays(3)),
                ),
                nowEpoch,
                zone,
            ).map { it.guid },
        )
        // BEFORE_DATE
        assertEquals(
            listOf("n4", "n5"),
            SmartFilterEngine.evaluate(
                sampleNotes,
                SmartFilterConfig(
                    createdDate = DateFilterOption.BEFORE_DATE,
                    createdDateStartEpochSec = epochOn(today.minusDays(10)),
                ),
                nowEpoch,
                zone,
            ).map { it.guid },
        )
        // AFTER_DATE
        assertEquals(
            listOf("n1"),
            SmartFilterEngine.evaluate(
                sampleNotes,
                SmartFilterConfig(
                    editedDate = DateFilterOption.AFTER_DATE,
                    editedDateStartEpochSec = epochOn(today.minusDays(1)),
                ),
                nowEpoch,
                zone,
            ).map { it.guid },
        )
    }

    @Test
    fun condition4_checklistAllOptions() {
        assertEquals(listOf("n1", "n2"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(checklist = ChecklistFilterOption.ANY), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n1"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(checklist = ChecklistFilterOption.UNCHECKED), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n2"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(checklist = ChecklistFilterOption.CHECKED), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n3", "n4", "n5"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(checklist = ChecklistFilterOption.NONE), nowEpoch, zone).map { it.guid })
    }

    @Test
    fun condition5_attachmentsAllOptions() {
        assertEquals(listOf("n1", "n2", "n3"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(attachment = AttachmentFilterOption.ANY), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n1"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(attachment = AttachmentFilterOption.PHOTOS_VIDEOS), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n1"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(attachment = AttachmentFilterOption.AUDIO), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n2"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(attachment = AttachmentFilterOption.DRAWINGS), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n2"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(attachment = AttachmentFilterOption.SCANS), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n3"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(attachment = AttachmentFilterOption.DOCUMENTS), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n3"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(attachment = AttachmentFilterOption.MAPS), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n3"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(attachment = AttachmentFilterOption.WEBSITES), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n4", "n5"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(attachment = AttachmentFilterOption.NONE), nowEpoch, zone).map { it.guid })
    }

    @Test
    fun condition6_foldersMultiSelectIncludeAndExclude() {
        val included = SmartFilterEngine.evaluate(
            sampleNotes,
            SmartFilterConfig(
                folder = FolderFilterOption.INCLUDE_SELECTED,
                selectedFolderGuids = listOf("f-work", "f-personal"),
            ),
            nowEpoch,
            zone,
        )
        assertEquals(listOf("n1", "n2", "n3"), included.map { it.guid })

        val excluded = SmartFilterEngine.evaluate(
            sampleNotes,
            SmartFilterConfig(
                folder = FolderFilterOption.EXCLUDE_SELECTED,
                selectedFolderGuids = listOf("f-work", "f-archive"),
            ),
            nowEpoch,
            zone,
        )
        assertEquals(listOf("n2"), excluded.map { it.guid })
    }

    @Test
    fun condition7_8_9_quickNotePinnedLockedAndAllVsAny() {
        assertEquals(listOf("n1", "n4"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(quickNote = ToggleFilterOption.INCLUDE), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n1"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(pinned = ToggleFilterOption.INCLUDE), nowEpoch, zone).map { it.guid })
        assertEquals(listOf("n2", "n5"), SmartFilterEngine.evaluate(sampleNotes, SmartFilterConfig(locked = ToggleFilterOption.INCLUDE), nowEpoch, zone).map { it.guid })

        // Match ALL: pinned AND quickNote -> only n1
        val allMatch = SmartFilterEngine.evaluate(
            sampleNotes,
            SmartFilterConfig(
                matchMode = FilterMatchMode.ALL,
                pinned = ToggleFilterOption.INCLUDE,
                quickNote = ToggleFilterOption.INCLUDE,
            ),
            nowEpoch,
            zone,
        )
        assertEquals(listOf("n1"), allMatch.map { it.guid })

        // Match ANY: pinned OR locked -> n1, n2, n5
        val anyMatch = SmartFilterEngine.evaluate(
            sampleNotes,
            SmartFilterConfig(
                matchMode = FilterMatchMode.ANY,
                pinned = ToggleFilterOption.INCLUDE,
                locked = ToggleFilterOption.INCLUDE,
            ),
            nowEpoch,
            zone,
        )
        assertEquals(listOf("n1", "n2", "n5"), anyMatch.map { it.guid })
    }

    @Test
    fun sortNotesHoistsPinnedAndSortsByModifiedCreatedTitle() {
        val byTitleAsc = SmartFilterEngine.sortNotes(sampleNotes, NoteSortBy.TITLE, newestFirst = false)
        assertEquals("n1", byTitleAsc.first().guid) // pinned always first
        assertEquals(listOf("n1", "n2", "n4", "n5", "n3"), byTitleAsc.map { it.guid })

        val byCreatedAsc = SmartFilterEngine.sortNotes(sampleNotes, NoteSortBy.CREATED, newestFirst = false)
        assertEquals("n1", byCreatedAsc.first().guid)
        assertEquals(listOf("n1", "n5", "n4", "n3", "n2"), byCreatedAsc.map { it.guid })

        val byModifiedDesc = SmartFilterEngine.sortNotes(sampleNotes, NoteSortBy.MODIFIED, newestFirst = true)
        assertEquals(listOf("n1", "n2", "n3", "n4", "n5"), byModifiedDesc.map { it.guid })
    }

    @Test
    fun groupNotesByDateBucketsPinnedAndDateRanges() {
        // No Android Context on the JVM, so these labels use the English fallbacks.
        val clock = Clock.fixed(Instant.ofEpochSecond(nowEpoch), zone)
        val notes = listOf(
            NoteItemModel(guid = "p1", pinned = true, modifiedAt = epochOn(today.minusDays(40))),
            NoteItemModel(guid = "t1", modifiedAt = epochOn(today)),
            NoteItemModel(guid = "y1", modifiedAt = epochOn(today.minusDays(1))),
            NoteItemModel(guid = "w1", modifiedAt = epochOn(today.minusDays(6))),
            NoteItemModel(guid = "m1", modifiedAt = epochOn(today.minusDays(7))),
            NoteItemModel(guid = "m2", modifiedAt = epochOn(today.minusDays(29))),
            NoteItemModel(guid = "older", modifiedAt = epochOn(today.minusDays(30))),
        )

        val grouped = groupNotesByDate(notes, groupByDate = true, clock = clock)
        assertEquals(listOf(
            "Pinned" to listOf("p1"),
            "Today" to listOf("t1"),
            "Yesterday" to listOf("y1"),
            "Previous 7 Days" to listOf("w1"),
            "Previous 30 Days" to listOf("m1", "m2"),
        ), grouped.take(5).map { (label, items) -> label to items.map { it.guid } })
        assertEquals(listOf(notes.last()), grouped.last().second)

        val ungrouped = groupNotesByDate(notes, groupByDate = false, clock = clock)
        assertEquals(listOf("Pinned" to notes.take(1), "" to notes.drop(1)), ungrouped)
    }

    @Test
    fun groupingFollowsCreationSortAcrossNewYear() {
        val jan = LocalDate.of(2026, 1, 3)
        val clock = Clock.fixed(Instant.ofEpochSecond(epochOn(jan)), zone)
        val note = NoteItemModel(guid = "n", createdAt = epochOn(jan.minusDays(10)), modifiedAt = epochOn(jan))
        val notes = listOf(note)
        assertEquals("Previous 30 Days", groupNotesByDate(notes, true, sortBy = NoteSortBy.CREATED, clock = clock).single().first)
        assertEquals("Today", groupNotesByDate(notes, true, clock = clock).single().first)
    }

    @Test
    fun nestedFolderTreeBuildsHierarchyAndRejectsCycles() {
        val folders = listOf(
            NoteFolderModel(guid = "root", title = "Work", account = NoteAccountType.LOCAL),
            NoteFolderModel(guid = "child", title = "Projects", account = NoteAccountType.LOCAL, parentGuid = "root"),
            NoteFolderModel(guid = "grand", title = "2026", account = NoteAccountType.LOCAL, parentGuid = "child"),
        )
        val tree = SmartFilterEngine.buildFolderTree(folders)
        assertEquals(1, tree.size)
        assertEquals("root", tree[0].folder.guid)
        assertEquals(0, tree[0].depth)
        assertEquals("child", tree[0].children[0].folder.guid)
        assertEquals(1, tree[0].children[0].depth)
        assertEquals("grand", tree[0].children[0].children[0].folder.guid)
        assertEquals(2, tree[0].children[0].children[0].depth)

        assertTrue(SmartFilterEngine.wouldCreateFolderCycle(folders, "root", "grand"))
        assertTrue(SmartFilterEngine.wouldCreateFolderCycle(folders, "root", "root"))
        assertFalse(SmartFilterEngine.wouldCreateFolderCycle(folders, "grand", "root"))
        assertFalse(SmartFilterEngine.wouldCreateFolderCycle(folders, "child", null))
    }
}
