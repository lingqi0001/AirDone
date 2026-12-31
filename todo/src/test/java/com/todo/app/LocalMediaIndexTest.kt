package com.todo.app

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LocalMediaIndexTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun snapshot(vararg lists: UserList): AppSnapshot = AppSnapshot(
        lists = lists.toList(),
        pinnedListIds = emptyList(),
        smartListPreferences = UserListStore.defaultSmartListPreferences(),
        templates = emptyList(),
        recentlyDeleted = emptyList(),
        tagCatalog = emptyList(),
        todaySectionOrder = TodayTimeBucket.entries.map { it.name },
        groceryPreferences = emptyList(),
    )

    @Test
    fun reattachesLocalPhotosAfterSignOutRemovalAndReDownload() {
        val indexFile = File(tempFolder.root, "media_index.json")
        val photoFile = File(tempFolder.root, "photo_1.jpg").apply { writeText("img") }
        val subPhotoFile = File(tempFolder.root, "sub_1.jpg").apply { writeText("sub") }

        val original = snapshot(
            UserList(
                id = "l1",
                name = "提醒",
                color = Color.Blue,
                icon = "list.bullet",
                reminders = listOf(
                    ListReminder(
                        id = "r1",
                        title = "带照片的待办",
                        imageUris = listOf(photoFile.absolutePath),
                        subtasks = listOf(
                            ReminderSubtask(
                                id = "s1",
                                title = "子任务",
                                details = ListReminder(id = "s1", title = "子任务", imageUris = listOf(subPhotoFile.absolutePath)),
                            ),
                        ),
                    ),
                ),
            ),
        )

        // 1. Record before removing local reminders on sign-out
        LocalMediaIndex.recordToFile(indexFile, original)

        // 2. Simulate local cleared state + re-downloaded remote snapshot (without media)
        val localCleared = snapshot()
        val remoteDownloaded = snapshot(
            UserList(
                id = "l1",
                name = "提醒",
                color = Color.Blue,
                icon = "list.bullet",
                reminders = listOf(
                    ListReminder(
                        id = "r1",
                        title = "带照片的待办",
                        imageUris = emptyList(),
                        subtasks = listOf(
                            ReminderSubtask(
                                id = "s1",
                                title = "子任务",
                                details = ListReminder(id = "s1", title = "子任务", imageUris = emptyList()),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val result = LocalMediaIndex.restoreFromData(
            index = LocalMediaIndex.readFromFile(indexFile),
            target = remoteDownloaded,
            localSnapshot = localCleared,
        )

        assertTrue(result.mediaRestored)
        val restoredReminder = result.snapshot.lists.single().reminders.single()
        assertEquals(listOf(photoFile.absolutePath), restoredReminder.imageUris)
        assertEquals(listOf(subPhotoFile.absolutePath), restoredReminder.subtasks.single().details?.imageUris)
    }

    @Test
    fun doesNotResurrectPhotoExplicitlyRemovedLocally() {
        val indexFile = File(tempFolder.root, "media_index.json")
        val photoFile = File(tempFolder.root, "photo_2.jpg").apply { writeText("img") }

        val before = snapshot(
            UserList(
                id = "l1",
                name = "提醒",
                color = Color.Blue,
                icon = "list.bullet",
                reminders = listOf(ListReminder(id = "r1", title = "Task", imageUris = listOf(photoFile.absolutePath))),
            ),
        )
        LocalMediaIndex.recordToFile(indexFile, before)

        // User explicitly removed the photo locally; reminder r1 still exists locally with empty imageUris.
        val localWithPhotoRemoved = snapshot(
            UserList(
                id = "l1",
                name = "提醒",
                color = Color.Blue,
                icon = "list.bullet",
                reminders = listOf(ListReminder(id = "r1", title = "Task", imageUris = emptyList())),
            ),
        )

        val result = LocalMediaIndex.restoreFromData(
            index = LocalMediaIndex.readFromFile(indexFile),
            target = localWithPhotoRemoved,
            localSnapshot = localWithPhotoRemoved,
        )

        assertFalse(result.mediaRestored)
        assertTrue(result.snapshot.lists.single().reminders.single().imageUris.isEmpty())

        // Recording after local deletion also prunes the index entry.
        LocalMediaIndex.recordToFile(indexFile, localWithPhotoRemoved)
        assertTrue(LocalMediaIndex.readFromFile(indexFile).reminders.isEmpty())
    }
}
