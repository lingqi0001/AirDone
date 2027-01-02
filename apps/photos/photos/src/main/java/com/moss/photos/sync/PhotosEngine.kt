package com.moss.photos.sync

import android.content.Context
import uniffi.quince_mobile.Account
import uniffi.quince_mobile.CodeOptions
import uniffi.quince_mobile.DataAccessNow
import uniffi.quince_mobile.PAlbum
import uniffi.quince_mobile.PBackup
import uniffi.quince_mobile.PFlag
import uniffi.quince_mobile.PIndex
import uniffi.quince_mobile.PItem
import uniffi.quince_mobile.PLibrary
import uniffi.quince_mobile.PLibraryChoice
import uniffi.quince_mobile.PSharedAlbum
import uniffi.quince_mobile.PSize
import uniffi.quince_mobile.PSync
import uniffi.quince_mobile.PView
import uniffi.quince_mobile.Reopened
import uniffi.quince_mobile.SessionState
import uniffi.quince_mobile.SignIn
import uniffi.quince_mobile.start

/**
 * Process-wide singleton wrapper around Skykeep's Rust [Account] engine (`quince-mobile`).
 */
object PhotosEngine {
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
            Account(app.filesDir.resolve("skykeep_photos_account").apply { mkdirs() }.path).also {
                account = it
            }
        }
    }

    fun hasSession(context: Context): Boolean = runCatching {
        account(context).hasSession()
    }.getOrDefault(false)

    fun appleId(context: Context): String? = runCatching {
        account(context).appleId()
    }.getOrNull()

    fun reopen(context: Context): Reopened = account(context).reopen()

    fun ensureSession(context: Context): SessionState = account(context).ensureSession()

    fun signIn(context: Context, appleId: String, password: String): SignIn =
        account(context).signIn(appleId, password)

    fun codeOptions(context: Context): CodeOptions = account(context).codeOptions()

    fun submitCode(context: Context, code: String) = account(context).submitCode(code)

    fun resendToDevices(context: Context) = account(context).resendToDevices()

    fun sendSms(context: Context, phoneId: ULong) = account(context).sendSms(phoneId)

    fun submitSmsCode(context: Context, phoneId: ULong, code: String) =
        account(context).submitSmsCode(phoneId, code)

    fun signOut(context: Context) {
        account(context).signOut()
    }

    fun forgetAccount(context: Context) {
        runCatching { account(context).forgetAccount() }
    }

    fun accountTag(context: Context): String? = runCatching {
        account(context).accountTag()
    }.getOrNull()

    fun dataAccessStanding(context: Context): DataAccessNow = account(context).dataAccessStanding()

    fun dataAccessAsk(context: Context): DataAccessNow = account(context).dataAccessAsk()

    fun dataAccessFollow(context: Context): DataAccessNow = account(context).dataAccessFollow()

    fun photosSync(context: Context): PSync = account(context).photosSync()

    fun photoIndex(context: Context, view: PView): PIndex = account(context).photoIndex(view)

    fun photoItem(context: Context, id: String): PItem? = account(context).photoItem(id)

    fun photoAlbums(context: Context): List<PAlbum> = account(context).photoAlbums()

    fun photoSharedAlbums(context: Context): List<PSharedAlbum> = account(context).photoSharedAlbums()

    fun photoLibrary(context: Context): PLibraryChoice = account(context).photoLibrary()

    fun photoSetLibrary(context: Context, which: PLibrary) = account(context).photoSetLibrary(which)

    fun photoAccepts(context: Context, name: String, size: ULong): Boolean =
        runCatching { account(context).photoAccepts(name, size) }.getOrDefault(true)

    fun photoSetDate(context: Context, id: String, takenAtSec: Long) =
        account(context).photoSetDate(id, takenAtSec)

    fun photoSetCaption(context: Context, id: String, title: String?, caption: String?) =
        account(context).photoSetCaption(id, title, caption)

    fun photoSetRating(context: Context, id: String, rating: Long) =
        account(context).photoSetRating(id, rating)

    fun photoSetKeywords(context: Context, id: String, keywords: List<String>): List<String> =
        account(context).photoSetKeywords(id, keywords)

    fun photoAlbumCreate(context: Context, name: String, parent: String? = null): PAlbum =
        account(context).photoAlbumCreate(name, parent)

    fun photoAlbumRename(context: Context, id: String, name: String) =
        account(context).photoAlbumRename(id, name)

    fun photoAlbumDelete(context: Context, id: String) =
        account(context).photoAlbumDelete(id)

    fun photoAlbumAdd(context: Context, albumId: String, assetIds: List<String>): UInt =
        account(context).photoAlbumAdd(albumId, assetIds)

    fun photoAlbumRemove(context: Context, albumId: String, assetIds: List<String>) =
        account(context).photoAlbumRemove(albumId, assetIds)

    fun photosSetFlag(context: Context, ids: List<String>, flag: PFlag, on: Boolean): UInt =
        account(context).photosSetFlag(ids, flag, on)

    fun photoLinksPrefetch(context: Context, ids: List<String>): List<String> =
        account(context).photoLinksPrefetch(ids)

    fun photoFile(context: Context, id: String, size: PSize, path: String): Boolean =
        account(context).photoFile(id, size, path)

    fun photoBackup(context: Context, key: String, path: String, name: String): PBackup =
        account(context).photoBackup(key, path, name)

    fun photoBackupDone(context: Context, key: String): Boolean =
        account(context).photoBackupDone(key)
}
