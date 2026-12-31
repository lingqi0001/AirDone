package com.todo.app

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.quince_mobile.RDeletedItem
import uniffi.quince_mobile.RDetail

class ICloudRecentlyDeletedSyncTest {
    @Test
    fun largePurgeCommitsOnlyConfirmedIdsAndKeepsPriorBatchesOnFailure() = runBlocking {
        val ids = List(1173) { "${ICLOUD_ID_PREFIX}Reminder/$it" }
        val removed = mutableSetOf<String>()
        val progress = mutableListOf<PurgeProgress>()
        var calls = 0
        val error = runCatching {
            purgeInBatches(
                ids,
                send = { guids ->
                    calls++
                    if (calls == 3) error("connection lost")
                    guids.dropLast(1) + guids.first() + "Reminder/999"
                },
                onBatch = { batch, value ->
                    removed.addAll(batch)
                    progress += value
                },
            )
        }.exceptionOrNull()
        assertEquals("connection lost", error?.message)
        assertEquals(listOf(PurgeProgress(32, 1173), PurgeProgress(64, 1173)), progress)
        assertEquals((ids.take(31) + ids.subList(32, 63)).toSet(), removed)
    }

    @Test
    fun largePurgeIncludesFinalPartialBatch() = runBlocking {
        val ids = List(1173) { "${ICLOUD_ID_PREFIX}Reminder/$it" }
        val removed = mutableListOf<String>()
        var last: PurgeProgress? = null
        purgeInBatches(ids, { it }) { batch, progress ->
            removed.addAll(batch)
            last = progress
        }
        assertEquals(ids, removed)
        assertEquals(PurgeProgress(1173, 1173), last)
    }

    @Test
    fun mergeICloudRecentlyDeleted_keepsLocalNonICloudAndReplacesICloudItems() {
        val now = 1_800_000_000_000L
        val nowSec = now / 1000L

        val localNonICloud = DeletedReminder(
            reminder = ListReminder(id = "local-1", title = "Local task"),
            deletedAt = now - 5_000L,
            originalListId = "reminders",
        )
        val staleICloud = DeletedReminder(
            reminder = ListReminder(id = "${ICLOUD_ID_PREFIX}Reminder/gone", title = "Purged on iPhone"),
            deletedAt = now - 2_000L,
            originalListId = "${ICLOUD_ID_PREFIX}List/1",
        )
        val existingICloud = DeletedReminder(
            reminder = ListReminder(
                id = "${ICLOUD_ID_PREFIX}Reminder/keep",
                title = "Old title",
                createdAt = 1_700_000_000_000L,
                tags = listOf("errands"),
            ),
            deletedAt = now - 10_000L,
            originalListId = "${ICLOUD_ID_PREFIX}List/1",
        )

        val remote = listOf(
            RDeletedItem(
                guid = "Reminder/keep",
                listGuid = "List/1",
                title = "Buy milk",
                notes = "2% organic",
                dueAt = nowSec + 3600L,
                allDay = false,
                flagged = true,
                priority = 1L,
                completedAt = null,
                parentGuid = null,
                deletedAt = nowSec - 1L,
                createdAtMs = null,
            ),
            RDeletedItem(
                guid = "Reminder/subtask",
                listGuid = "List/1",
                title = "Deleted child",
                notes = null,
                dueAt = null,
                allDay = false,
                flagged = false,
                priority = 0L,
                completedAt = null,
                parentGuid = "Reminder/keep",
                deletedAt = nowSec - 1L,
                createdAtMs = 1_690_000_000_000L,
            ),
            RDeletedItem(
                guid = "Reminder/orphan-subtask",
                listGuid = "List/1",
                title = "Orphan subtask",
                notes = null,
                dueAt = null,
                allDay = false,
                flagged = false,
                priority = 0L,
                completedAt = null,
                parentGuid = "Reminder/live-parent",
                deletedAt = nowSec - 3L,
                createdAtMs = 1_695_000_000_000L,
            ),
            RDeletedItem(
                guid = "Reminder/pending",
                listGuid = "List/1",
                title = "Being recovered right now",
                notes = null,
                dueAt = null,
                allDay = false,
                flagged = false,
                priority = 0L,
                completedAt = null,
                parentGuid = null,
                deletedAt = nowSec - 1L,
                createdAtMs = null,
            ),
        )

        val merged = mergeICloudRecentlyDeleted(
            localDeleted = listOf(localNonICloud, staleICloud, existingICloud),
            remoteDeleted = remote,
            pendingExcludedIds = setOf("${ICLOUD_ID_PREFIX}Reminder/pending"),
            now = now,
            detailsByGuid = mapOf(
                "Reminder/keep" to RDetail(
                    guid = "Reminder/keep",
                    tags = listOf("milk", "home"),
                    url = "https://example.com",
                    images = emptyList(),
                    sectionGuid = "ListSection/S1",
                    timeZone = "America/New_York",
                    earlyAlertMinutes = 30L,
                    repeatFrequency = null,
                    repeatInterval = null,
                    repeatEndAt = null,
                    repeatDays = emptyList(),
                    repeatPattern = null,
                    locationKind = null,
                    locationTitle = null,
                    locationProximity = null,
                    locationLat = null,
                    locationLng = null,
                    locationEvent = null,
                    messagingHandle = null,
                ),
            ),
        )

        assertEquals(
            listOf(
                "${ICLOUD_ID_PREFIX}Reminder/keep",
                "${ICLOUD_ID_PREFIX}Reminder/orphan-subtask",
                "local-1",
            ),
            merged.map { it.reminder.id },
        )
        val synced = merged.first()
        assertEquals("Buy milk", synced.reminder.title)
        assertEquals("2% organic", synced.reminder.notes)
        assertTrue(synced.reminder.flagged)
        assertEquals(3, synced.reminder.priority)
        assertEquals("${ICLOUD_ID_PREFIX}List/1", synced.originalListId)
        assertEquals(1_700_000_000_000L, synced.reminder.createdAt)
        assertEquals(listOf("milk", "home"), synced.reminder.tags)
        assertEquals("https://example.com", synced.reminder.url)
        assertEquals("America/New_York", synced.reminder.timeZoneId)
        assertEquals(30, synced.reminder.earlyReminderMinutes)
        assertEquals("${ICLOUD_ID_PREFIX}ListSection/S1", synced.reminder.sectionId)
        assertEquals(listOf("${ICLOUD_ID_PREFIX}Reminder/subtask"), synced.reminder.subtasks.map { it.id })
        assertEquals(1_690_000_000_000L, synced.reminder.subtasks.single().details?.createdAt)
        assertEquals(1_695_000_000_000L, merged[1].reminder.createdAt)
    }
}
