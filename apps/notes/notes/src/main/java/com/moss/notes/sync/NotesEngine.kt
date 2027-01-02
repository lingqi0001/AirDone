package com.moss.notes.sync

import android.content.Context
import uniffi.quince_mobile.Account
import uniffi.quince_mobile.DataAccessNow
import uniffi.quince_mobile.NAttachment
import uniffi.quince_mobile.NPart
import uniffi.quince_mobile.Reopened
import uniffi.quince_mobile.SessionState
import uniffi.quince_mobile.start

/**
 * Single Skykeep Account handle per process, shared between UI screens and background sync.
 */
object NotesEngine {
    @Volatile
    private var account: Account? = null

    @Volatile
    private var started = false

    fun isInitialized(): Boolean = account != null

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

    /** Immediately locks all decrypted locked notes in memory (called on background / lock button). */
    fun lockNotes() {
        runCatching { account?.notesLockNow() }
    }

    fun hasSession(context: Context): Boolean = runCatching {
        account(context).hasSession()
    }.getOrDefault(false)

    fun reopen(context: Context): Reopened = account(context).reopen()

    fun resume(context: Context): Boolean = runCatching {
        account(context).resume()
    }.getOrDefault(false)

    fun accountTag(context: Context): String? = runCatching {
        account(context).accountTag()
    }.getOrNull()

    fun forgetAccount(context: Context) {
        runCatching { account(context).forgetAccount() }
    }

    fun ensureSession(context: Context): SessionState = account(context).ensureSession()

    fun dataAccessStanding(context: Context): DataAccessNow = account(context).dataAccessStanding()

    fun dataAccessAsk(context: Context): DataAccessNow = account(context).dataAccessAsk()

    fun dataAccessFollow(context: Context): DataAccessNow = account(context).dataAccessFollow()

    fun unsentChanges(context: Context): Int = runCatching {
        account(context).unsentChanges().toInt()
    }.getOrDefault(0)

    fun noteAttachment(context: Context, attachmentId: String): NAttachment =
        account(context).noteAttachment(attachmentId)

    fun noteAttachmentFile(context: Context, attachmentId: String, part: NPart, destPath: String) {
        account(context).noteAttachmentFile(attachmentId, part, destPath)
    }
}
