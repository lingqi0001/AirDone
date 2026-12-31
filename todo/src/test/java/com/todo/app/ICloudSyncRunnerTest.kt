package com.todo.app

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.quince_mobile.RItem

class ICloudSyncRunnerTest {
    @Test
    fun unchangedPollPreservesParentAndSubtaskCreationTimes() {
        val remote = RItem(
            guid = "Reminder/parent", listGuid = "List/a", title = "Parent", notes = null,
            dueAt = null, allDay = false, flagged = false, priority = 0, completedAt = null,
            parentGuid = null, sectionGuid = null, repeats = false, createdAtMs = null,
        )
        val child = remote.copy(guid = "Reminder/child", parentGuid = remote.guid, title = "Child")
        val initial = remote.toLocalReminder(children = listOf(child))
        val subtask = initial.subtasks.single()
        val saved = initial.copy(
            createdAt = 10L,
            subtasks = listOf(subtask.copy(details = subtask.details!!.copy(createdAt = 20L))),
        )
        assertEquals(saved, remote.toLocalReminder(children = listOf(child), existingLocal = saved))
        // Original Apple CreationDate takes precedence when supplied.
        val withAppleCreated = remote.copy(createdAtMs = 1_650_000_000_000L)
        assertEquals(1_650_000_000_000L, withAppleCreated.toLocalReminder(existingLocal = saved).createdAt)
    }

    @Test
    fun cleanupWaitsForCancelledNativeCallAndOwnsProgress() = runBlocking {
        val runner = ICloudSyncRunner(this)
        val events = mutableListOf<String>()
        val release = CompletableDeferred<Unit>()
        runner.start({ throw it }, { events += "stale finish" }) {
            events += "poll"
            withContext(NonCancellable) { release.await() }
        }
        yield()
        runner.cancel()
        assertFalse(runner.busy)
        runner.start({ throw it }, { events += "finish" }) { events += "cleanup" }
        yield()
        assertTrue(runner.busy)
        runner.runIfFree { events += "background" }
        assertEquals(listOf("poll"), events)
        release.complete(Unit)
        withTimeout(2000) { while (runner.busy) yield() }
        assertEquals(listOf("poll", "cleanup", "finish"), events)
    }

    @Test
    fun failedPassReleasesLockAndAllowsRetry() = runBlocking {
        val runner = ICloudSyncRunner(this)
        val events = mutableListOf<String>()
        runner.start({ events += it.message.orEmpty() }, { events += "finish" }) {
            error("timeout")
        }
        yield()
        assertFalse(runner.busy)
        runner.start({ throw it }, { events += "finish" }) { events += "retry" }
        yield()
        runner.runIfFree { events += "background" }
        assertEquals(listOf("timeout", "finish", "retry", "finish", "background"), events)
    }
}
