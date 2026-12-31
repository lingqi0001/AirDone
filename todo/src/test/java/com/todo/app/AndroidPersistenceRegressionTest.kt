package com.todo.app

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class AndroidPersistenceRegressionTest {
    @Test
    fun localNetworkPromptOnlyOnSyncPageAndNotOnResumeAfterDenial() {
        assertFalse(shouldAskForLanAccess(syncPageOpen = false, asked = false, granted = false))
        assertTrue(shouldAskForLanAccess(syncPageOpen = true, asked = false, granted = false))
        assertFalse(shouldAskForLanAccess(syncPageOpen = true, asked = true, granted = false))
        assertFalse(shouldAskForLanAccess(syncPageOpen = true, asked = false, granted = true))
    }

    @Test(timeout = 4000)
    fun lockedReadDoesNotWaitForWriterBlockedOnSameLock() {
        val started = CountDownLatch(1)
        val saved = CountDownLatch(1)
        synchronized(TodoPersistenceLock) {
            TodoBackgroundSaver.enqueue("test-locked-read") {
                started.countDown()
                synchronized(TodoPersistenceLock) { saved.countDown() }
            }
            assertTrue(started.await(2, TimeUnit.SECONDS))
            TodoBackgroundSaver.awaitIdle()
            assertEquals(1L, saved.count)
        }
        TodoBackgroundSaver.awaitIdle()
        assertEquals(0L, saved.count)
    }
}
