package com.todo.app

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Serializes large store payloads off the main thread. With thousands of reminders a full JSON
 * rebuild takes hundreds of milliseconds, and the UI used to pay that on every edit.
 *
 * Saves for the same key coalesce (only the newest snapshot is written), and a generation check
 * under [TodoPersistenceLock] stops an older snapshot from landing after a newer synchronous save.
 */
internal object TodoBackgroundSaver {
    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "todo-save").apply { isDaemon = true } }
    private val pending = ConcurrentHashMap<String, Runnable>()
    private val generations = ConcurrentHashMap<String, AtomicLong>()

    fun nextGeneration(key: String): Long = generations.getOrPut(key) { AtomicLong() }.incrementAndGet()

    fun isCurrent(key: String, generation: Long): Boolean = generations[key]?.get() == generation

    /** [work] receives its generation and must write only while [isCurrent] holds. */
    @Synchronized
    fun enqueue(key: String, work: (Long) -> Unit) {
        val generation = nextGeneration(key)
        pending[key] = Runnable { work(generation) }
        executor.execute { pending.remove(key)?.run() }
    }

    /** Non-coalescing mutations share the snapshot queue. */
    fun execute(work: () -> Unit) = executor.execute { work() }

    /** A transaction already holding the store lock can only read committed data.
     * Waiting there would block the writer it needs. Drain before entering transactions. */
    fun awaitIdle() {
        if (Thread.holdsLock(TodoPersistenceLock) || Thread.currentThread().name == "todo-save") return
        try {
            executor.submit { }.get(10, TimeUnit.SECONDS)
        } catch (timeout: java.util.concurrent.TimeoutException) {
            android.util.Log.e("TodoBackgroundSaver", "Timed out draining pending saves", timeout)
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }
}

/** Keep the last submitted list visible until SharedPreferences has published it in memory. */
internal class PendingListSave<T>(private val prefs: String, private val key: String, private val encode: (List<T>) -> String) {
    @Volatile private var pending: List<T>? = null

    fun current(): List<T>? = pending

    @Synchronized
    fun save(context: Context, items: List<T>) {
        val app = context.applicationContext
        val snapshot = items.toList()
        pending = snapshot
        TodoBackgroundSaver.enqueue(prefs) { generation ->
            val raw = encode(snapshot)
            synchronized(TodoPersistenceLock) {
                synchronized(this) {
                    if (TodoBackgroundSaver.isCurrent(prefs, generation)) {
                        app.getSharedPreferences(prefs, Context.MODE_PRIVATE).edit().putString(key, raw).apply()
                        pending = null
                    }
                }
            }
        }
    }

    @Synchronized
    fun invalidate() {
        TodoBackgroundSaver.nextGeneration(prefs)
        pending = null
    }
}
