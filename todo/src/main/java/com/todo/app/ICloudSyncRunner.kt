package com.todo.app

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Foreground operations are submitted on Main. A cancelled UniFFI call can still be
 * running on IO, so keep the lock until it actually returns. Only the current owner
 * may reset UI state. The headless job shares the same lock.
 */
internal class ICloudSyncRunner(private val scope: CoroutineScope) {
    private val gate = Mutex()
    private var owner: Job? = null
    val busy get() = owner != null

    fun cancel() {
        val previous = owner
        owner = null
        previous?.cancel()
    }

    fun start(
        onError: (Throwable) -> Unit,
        onFinish: () -> Unit,
        work: suspend () -> Unit,
    ) {
        check(!busy)
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                gate.withLock { work() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (owner === coroutineContext[Job]) onError(error)
            } finally {
                if (owner === coroutineContext[Job]) {
                    owner = null
                    onFinish()
                }
            }
        }
        owner = job
        job.start()
    }

    // A confirmed purge must wait for a poll that may still apply an older snapshot.
    suspend fun runExclusive(work: suspend () -> Unit) {
        gate.withLock { work() }
    }

    suspend fun runIfFree(work: suspend () -> Unit) {
        if (!gate.tryLock()) return
        try {
            work()
        } finally {
            gate.unlock()
        }
    }
}
