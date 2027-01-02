package com.moss.photos.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.ActivityCompat
import com.moss.photos.data.MediaStoreRepository

object LocalPermissionPrefs {
    private const val PREFS = "photos_permission_prefs"
    private const val KEY_ASKED_ONCE = "local_media_perm_asked_once"

    fun hasAskedOnce(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ASKED_ONCE, false)

    fun markAsked(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ASKED_ONCE, true).apply()
    }
}

enum class LocalPermissionAlertKind {
    /** System already blocked the permission prompt (USER_FIXED / permanently denied). */
    DENIED_OPEN_SETTINGS,
    /** Permission is currently granted; guide user to App Settings to revoke or manage it. */
    GRANTED_MANAGE_SETTINGS,
}

fun findHostActivity(context: Context): Activity? {
    var cur: Context? = context
    while (cur is ContextWrapper) {
        if (cur is Activity) return cur
        cur = cur.baseContext
    }
    return null
}

fun isLocalPermissionPermanentlyBlocked(context: Context): Boolean {
    if (MediaStoreRepository.hasReadPermission(context)) return false
    if (!LocalPermissionPrefs.hasAskedOnce(context)) return false
    val activity = findHostActivity(context) ?: return true
    val perms = MediaStoreRepository.requiredPermissions()
    // If none of the required media permissions allows rationale anymore after asking once,
    // Android silently drops launcher.launch() calls.
    return perms.none { perm -> ActivityCompat.shouldShowRequestPermissionRationale(activity, perm) }
}

fun openAppPermissionSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}
