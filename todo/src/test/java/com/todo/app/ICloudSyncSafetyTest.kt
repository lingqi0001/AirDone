package com.todo.app

import androidx.compose.ui.graphics.Color
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.quince_mobile.AccountInterface
import uniffi.quince_mobile.RDetail
import uniffi.quince_mobile.RItem
import uniffi.quince_mobile.RList

class ICloudSyncSafetyTest {
    private val item = RItem("Reminder/1", "List/A", "Title", null, null, false, false, 0L, null, null, null, false, null)

    private fun account(read: () -> List<RDetail>): AccountInterface =
        Proxy.newProxyInstance(AccountInterface::class.java.classLoader, arrayOf(AccountInterface::class.java)) { _, method, _ ->
            check(method.name == "reminderDetailsAll")
            read()
        } as AccountInterface

    @Test
    fun failedReadStopsMergeButConfirmedEmptyDetailsClearFields() {
        val before = ListReminder(id = "icloud:Reminder/1", title = "Title", tags = listOf("School"),
            locationEnabled = true, locationName = "Office", imageUris = listOf("existing"))
        var saved = before
        fun sync(source: AccountInterface) {
            saved = item.toLocalReminder(detailsByGuid = source.requiredReminderDetails(), existingLocal = saved)
        }
        assertThrows(IllegalStateException::class.java) { sync(account { error("not available") }) }
        assertEquals(before, saved)
        sync(account { emptyList() })
        assertFalse(saved.locationEnabled)
        assertTrue(saved.tags.isEmpty())
        assertTrue(saved.imageUris.isEmpty())
    }

    @Test
    fun urgentAssetTimeoutPreservesValueUntilDefiniteResponse() {
        val local = ListReminder(id = "icloud:Reminder/1", title = "Title", urgent = true)
        assertTrue(item.toLocalReminder(existingLocal = local, unknownUrgentGuids = setOf(item.guid)).urgent)
        assertFalse(item.toLocalReminder(existingLocal = local).urgent)
        assertTrue(item.toLocalReminder(urgentGuids = setOf(item.guid)).urgent)
    }

    @Test
    fun downloadOnlyDisablesSending() {
        assertFalse(ICloudSyncMode.of("download").allowsUpload)
        assertTrue(ICloudSyncMode.Bidirectional.allowsUpload)
        assertTrue(ICloudSyncMode.UploadOnly.allowsUpload)
    }

    @Test
    fun stageOwnerRemainsActiveAfterInitialSyncWhenPaused() {
        assertNull(resolveICloudStageOwner(false, "user@icloud.com", activated = false, enabled = false, lastSyncedAt = 0L))
        assertEquals(
            "user@icloud.com",
            resolveICloudStageOwner(false, "user@icloud.com", activated = true, enabled = false, lastSyncedAt = 0L),
        )
        assertEquals(
            "user@icloud.com",
            resolveICloudStageOwner(false, "user@icloud.com", activated = false, enabled = false, lastSyncedAt = 1L),
        )
        assertEquals(
            "user@icloud.com",
            resolveICloudStageOwner(false, "user@icloud.com", activated = false, enabled = true, lastSyncedAt = 0L),
        )
        assertNull(resolveICloudStageOwner(true, "user@icloud.com", activated = true, enabled = true, lastSyncedAt = 1L))
        assertNull(resolveICloudStageOwner(false, "   ", activated = true, enabled = true, lastSyncedAt = 1L))
    }

    @Test
    fun pausedEditsAndNewLocalListsSurviveDownloadPullAndStayPending() {
        val oldRem1 = ListReminder(id = "icloud:Reminder/1", title = "Old")
        val oldRem2 = ListReminder(id = "icloud:Reminder/2", title = "Remote old")
        val listBefore = UserList(
            id = "icloud:List/A",
            name = "Work",
            color = Color.Blue,
            icon = "list.bullet",
            reminders = listOf(oldRem1, oldRem2),
            count = 2,
        )
        val existingLocal = UserList(
            id = "local-existing",
            name = "Keep Local",
            color = Color.Green,
            icon = "list.bullet",
        )
        val newLocal = UserList(
            id = "local-new",
            name = "Created Offline",
            color = Color.Red,
            icon = "list.bullet",
            reminders = listOf(ListReminder(id = "r-new", title = "Draft item")),
            count = 1,
        )
        val listAfter = listBefore.copy(
            reminders = listOf(oldRem1.copy(title = "Edited while paused"), oldRem2),
        )
        val change = CloudChangeSet(
            token = "t1",
            revision = 1L,
            before = listOf(listBefore, existingLocal),
            after = listOf(listAfter, existingLocal, newLocal),
            oldPins = emptyList(),
            pins = emptyList(),
        )
        val remoteList = RList("List/A", "Work", null, 2u, null, null, null, false, null, false)
        val remoteItems = listOf(
            RItem("Reminder/1", "List/A", "Stale remote", null, null, false, false, 0L, null, null, null, false, null),
            RItem("Reminder/2", "List/A", "Remote updated", null, null, false, false, 0L, null, null, null, false, null),
        )

        val merged = mergeRemoteWhileUploadPending(
            change = change,
            remoteLists = listOf(remoteList),
            openItems = remoteItems,
            completedItems = emptyList(),
            strategy = ICloudMergeStrategy.MergeWithLocal,
            unconfirmedSteps = listOf(
                "icloud:Reminder/1" to CloudField.Edit,
                "local-new" to CloudField.List,
            ),
        )

        val afterWork = merged.newAfter.single { it.id == "icloud:List/A" }
        assertEquals("Edited while paused", afterWork.reminders.single { it.id == "icloud:Reminder/1" }.title)
        assertEquals("Remote updated", afterWork.reminders.single { it.id == "icloud:Reminder/2" }.title)
        assertTrue(merged.newAfter.any { it.id == "local-existing" })
        assertEquals(listOf("Draft item"), merged.newAfter.single { it.id == "local-new" }.reminders.map { it.title })

        val baseWork = merged.newBase.single { it.id == "icloud:List/A" }
        assertEquals("Old", baseWork.reminders.single { it.id == "icloud:Reminder/1" }.title)
        assertEquals("Remote updated", baseWork.reminders.single { it.id == "icloud:Reminder/2" }.title)
        assertTrue(merged.newBase.any { it.id == "local-existing" })
        assertFalse(merged.newBase.any { it.id == "local-new" })
    }

    @Test
    fun missingOrAmbiguousAttachmentCannotBeAcknowledged() {
        var calls = 0
        for ((ids, receipt) in listOf(
            emptyList<String>() to null,
            emptyList<String>() to "Reminder/1",
            emptyList<String>() to "Attachment/",
            listOf("Attachment/a", "Attachment/b") to "Attachment/b",
        )) {
            val error = assertThrows(IllegalStateException::class.java) {
                removeCloudImage(ids, receipt, { "missing" }) { calls++ }
            }
            assertEquals("missing", error.message)
        }
        assertEquals(0, calls)
    }

    @Test
    fun exactAttachmentAndStoredReceiptBothRequireSuccessfulRemoval() {
        val removed = mutableListOf<String>()
        removeCloudImage(listOf("Attachment/a"), null, { "missing" }) { removed += it }
        removeCloudImage(emptyList(), "Attachment/b", { "missing" }) { removed += it }
        assertEquals(listOf("Attachment/a", "Attachment/b"), removed)
        assertThrows(IllegalStateException::class.java) {
            removeCloudImage(listOf("Attachment/c"), null, { "missing" }) { error("offline") }
        }
    }
}
