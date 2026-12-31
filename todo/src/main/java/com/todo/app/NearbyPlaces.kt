package com.todo.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.location.LocationManagerCompat
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal fun Context.hasPlacePermission() =
    checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

// Permission and the user's switch are independent. Denying a system dialog
// must not persist an opt-out that survives a later grant in Settings.
internal data class NearbyPermission(
    val granted: Boolean,
    val preferred: Boolean = true,
    val asked: Boolean = false,
) {
    val enabled get() = preferred && granted
    val shouldRequest get() = preferred && !granted && !asked
}

/** One foreground fix per search session. Never store a device location with the reminder. */
@SuppressLint("MissingPermission")
internal suspend fun nearbyOrigin(context: Context): SearchOrigin? = withContext(Dispatchers.IO) {
    if (!context.hasPlacePermission()) return@withContext null
    val manager = context.getSystemService(LocationManager::class.java) ?: return@withContext null
    try {
        if (!manager.isLocationEnabled) return@withContext null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { manager.isProviderEnabled(it) }
        val cached = providers.mapNotNull { manager.getLastKnownLocation(it) }
            .maxByOrNull { it.elapsedRealtimeNanos }
            ?.takeIf { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos in 0L..300_000_000_000L }
        if (cached != null) return@withContext SearchOrigin(cached.latitude, cached.longitude)
        for (provider in providers) {
            val fix = withTimeoutOrNull(2200L) {
                suspendCancellableCoroutine<Location?> { result ->
                    val signal = CancellationSignal()
                    result.invokeOnCancellation { signal.cancel() }
                    LocationManagerCompat.getCurrentLocation(manager, provider, signal, context.mainExecutor) {
                        result.resume(it)
                    }
                }
            }
            if (fix != null) return@withContext SearchOrigin(fix.latitude, fix.longitude)
        }
        null
    } catch (_: SecurityException) {
        null // Permission revoked during the request.
    } catch (_: IllegalArgumentException) {
        null // Provider unavailable.
    }
}
