package com.moss.calendar.sync

import android.content.Context
import uniffi.quince_mobile.Account
import uniffi.quince_mobile.AccountProfile
import uniffi.quince_mobile.DataAccessNow
import uniffi.quince_mobile.NotSent
import uniffi.quince_mobile.Reopened
import uniffi.quince_mobile.SessionState
import uniffi.quince_mobile.start

/**
 * Single Skykeep Account handle per process for Calendar (Apple Account SRP/2FA/ADP + iCloud Reminders sync).
 */
object CalendarEngine {
    @Volatile
    private var account: Account? = null

    @Volatile
    private var started = false

    fun account(context: Context): Account = account ?: synchronized(this) {
        account ?: run {
            val app = context.applicationContext
            if (!started) {
                start(KeystoreSecrets(app))
                started = true
            }
            Account(app.filesDir.resolve("skykeep_account").apply { mkdirs() }.path).also {
                account = it
            }
        }
    }

    fun hasSession(context: Context): Boolean = runCatching {
        account(context).hasSession()
    }.getOrDefault(false)

    fun reopen(context: Context): Reopened = account(context).reopen()

    fun ensureSession(context: Context): SessionState = account(context).ensureSession()

    fun resendToDevices(context: Context) = account(context).resendToDevices()

    fun accountProfile(context: Context): AccountProfile? = runCatching {
        account(context).accountProfile()
    }.getOrNull()

    fun dataAccessStanding(context: Context): DataAccessNow = account(context).dataAccessStanding()

    fun dataAccessAsk(context: Context): DataAccessNow = account(context).dataAccessAsk()

    fun dataAccessFollow(context: Context): DataAccessNow = account(context).dataAccessFollow()

    fun unsentChanges(context: Context): Int = runCatching {
        account(context).unsentChanges().toInt()
    }.getOrDefault(0)

    fun outboxRefused(context: Context): List<NotSent> = runCatching {
        account(context).outboxRefused()
    }.getOrDefault(emptyList())

    fun outboxResend(context: Context, id: Long): String? = runCatching {
        account(context).outboxResend(id)
    }.getOrNull()

    fun outboxDiscard(context: Context, id: Long) {
        runCatching { account(context).outboxDiscard(id) }
    }
}
