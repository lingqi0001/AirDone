package com.moss.notes.sync
import com.moss.notes.R

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import uniffi.quince_mobile.DataState
import uniffi.quince_mobile.SessionState

data class BackgroundSyncSnapshot(
    val lastSyncedEpochSec: Long = 0L,
    val waitingChanges: Int = 0,
    val adpPaused: Boolean = false,
    val refusedMessages: List<String> = emptyList(),
    val lastError: String? = null,
)

/**
 * Process-wide observable state emitted by [ICloudSyncJobService] so [com.moss.notes.data.NotesRepository]
 * can immediately reflect background sync outcomes, ADP pauses, and refused outbox messages.
 */
object ICloudSyncStateBus {
    private val _snapshot = MutableStateFlow(BackgroundSyncSnapshot())
    val snapshot: StateFlow<BackgroundSyncSnapshot> = _snapshot.asStateFlow()

    internal fun publish(next: BackgroundSyncSnapshot) {
        _snapshot.value = next
    }
}

/**
 * Schedules and cancels periodic & backoff-retry iCloud Notes sync jobs via Android [JobScheduler].
 */
object ICloudSyncScheduler {
    const val JOB_ID_PERIODIC = 40101
    const val JOB_ID_RETRY = 40102
    private const val PERIODIC_INTERVAL_MS = 15L * 60L * 1000L // 15 min minimum on Android
    private const val INITIAL_BACKOFF_MS = 30L * 1000L

    fun schedulePeriodic(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val component = ComponentName(context, ICloudSyncJobService::class.java)
        val info = JobInfo.Builder(JOB_ID_PERIODIC, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(PERIODIC_INTERVAL_MS)
            .setPersisted(false)
            .build()
        runCatching { scheduler.schedule(info) }
    }

    fun scheduleImmediateRetry(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val component = ComponentName(context, ICloudSyncJobService::class.java)
        val info = JobInfo.Builder(JOB_ID_RETRY, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setBackoffCriteria(INITIAL_BACKOFF_MS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .setOverrideDeadline(5L * 60L * 1000L)
            .setPersisted(false)
            .build()
        runCatching { scheduler.schedule(info) }
    }

    fun cancelAll(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        scheduler.cancel(JOB_ID_PERIODIC)
        scheduler.cancel(JOB_ID_RETRY)
    }
}

/**
 * Background [JobService] for Skykeep iCloud Notes sync:
 * - Verifies active session (`hasSession` / `ensureSession`)
 * - Checks Advanced Data Protection (ADP) standing (`dataAccessStanding`) and pauses cleanly when ADP blocks web access
 * - Runs `Account.notesSync()`, publishes pending/refused outbox counts, and requests JobScheduler exponential backoff on transient failures.
 */
class ICloudSyncJobService : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        activeJob?.cancel()
        activeJob = scope.launch {
            var needsReschedule = false
            try {
                val app = applicationContext
                val account = NotesEngine.account(app)
                if (!account.hasSession()) {
                    jobFinished(params, false)
                    return@launch
                }

                // Ensure session is valid before syncing.
                val session = runCatching { account.ensureSession() }.getOrNull()
                when (session) {
                    SessionState.SIGN_IN, SessionState.SIGNED_OUT -> {
                        ICloudSyncStateBus.publish(
                            BackgroundSyncSnapshot(
                                lastSyncedEpochSec = System.currentTimeMillis() / 1000L,
                                waitingChanges = NotesEngine.unsentChanges(app),
                                lastError = getString(R.string.sync_err_session_expired),
                            ),
                        )
                        return@launch
                    }
                    SessionState.CODE -> {
                        ICloudSyncStateBus.publish(
                            BackgroundSyncSnapshot(
                                lastSyncedEpochSec = System.currentTimeMillis() / 1000L,
                                waitingChanges = NotesEngine.unsentChanges(app),
                                lastError = getString(R.string.sync_err_2fa_required),
                            ),
                        )
                        return@launch
                    }
                    SessionState.AWAY -> {
                        needsReschedule = true
                        return@launch
                    }
                    SessionState.ALIVE, null -> Unit
                }

                // Check ADP (Advanced Data Protection) standing before pushing.
                val access = runCatching { account.dataAccessStanding() }.getOrNull()
                if (access != null && access.state != DataState.OPEN) {
                    ICloudSyncStateBus.publish(
                        BackgroundSyncSnapshot(
                            lastSyncedEpochSec = System.currentTimeMillis() / 1000L,
                            waitingChanges = NotesEngine.unsentChanges(app),
                            adpPaused = true,
                            lastError = access.problem ?: getString(R.string.sync_err_adp_approve),
                        ),
                    )
                    // Do not aggressively retry while waiting on user ADP approval.
                    return@launch
                }

                val report = account.notesSync()
                val now = System.currentTimeMillis() / 1000L
                ICloudSyncStateBus.publish(
                    BackgroundSyncSnapshot(
                        lastSyncedEpochSec = now,
                        waitingChanges = report.waiting.toInt(),
                        adpPaused = report.paused,
                        refusedMessages = report.refused,
                        lastError = report.refused.firstOrNull(),
                    ),
                )
                // If non-ADP waiting changes still remain, ask JobScheduler to back off and retry.
                needsReschedule = !report.paused && report.waiting > 0u
            } catch (err: Throwable) {
                ICloudSyncStateBus.publish(
                    BackgroundSyncSnapshot(
                        lastSyncedEpochSec = System.currentTimeMillis() / 1000L,
                        waitingChanges = NotesEngine.unsentChanges(applicationContext),
                        lastError = err.message ?: getString(R.string.sync_err_background_failed),
                    ),
                )
                needsReschedule = true
            } finally {
                jobFinished(params, needsReschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        activeJob?.cancel()
        // Reschedule if the system stopped us mid-sync.
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
