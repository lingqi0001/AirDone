package com.todo.app

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.TabletAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter

private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

internal fun shouldAskForLanAccess(syncPageOpen: Boolean, asked: Boolean, granted: Boolean) =
    syncPageOpen && !asked && !granted

private val LanClay = Color(0xFFD07252)

/**
 * Runs local network sync while [active] (the app is in front and discovery is on, or the Sync
 * page is open), so local edits can reach the devices chosen for auto sync.
 */
@Composable
internal fun LanSyncLifecycle(
    active: Boolean,
    syncPageOpen: Boolean,
    snapshotProvider: suspend () -> AppSnapshot,
    onApplied: (AppSnapshot) -> Unit,
) {
    val context = LocalContext.current
    val provider by rememberUpdatedState(snapshotProvider)
    val applied by rememberUpdatedState(onApplied)
    fun startService(granted: Boolean) {
        LanSyncManager.start(
            context = context,
            provider = { provider() },
            applied = { applied(it) },
            permissionGranted = granted,
        )
    }
    // Permission dialogs pause the activity. Do not prompt again on every resume.
    var asked by androidx.compose.runtime.saveable.rememberSaveable(syncPageOpen) { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (active) startService(granted)
    }
    LaunchedEffect(active, syncPageOpen) {
        if (!active) {
            LanSyncManager.stop()
            return@LaunchedEffect
        }
        val granted = android.os.Build.VERSION.SDK_INT < 37 ||
            ContextCompat.checkSelfPermission(context, LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED
        if (shouldAskForLanAccess(syncPageOpen, asked, granted)) {
            asked = true
            permissionLauncher.launch(LOCAL_NETWORK_PERMISSION)
        } else {
            startService(granted)
        }
    }
    DisposableEffect(Unit) { onDispose { LanSyncManager.stop() } }
}

/** MIUI/HyperOS freezes the app on screen-off, which left a browser waiting on /sync forever. */
@Composable
internal fun LanSyncKeepScreenOn() {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

private fun lanSyncTime(millis: Long): String {
    val t = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault())
    val today = java.time.LocalDate.now()
    val pattern = when {
        t.toLocalDate() == today -> "HH:mm"
        t.year == today.year -> "M/d HH:mm"
        else -> "yyyy/M/d"
    }
    return t.format(java.time.format.DateTimeFormatter.ofPattern(pattern))
}

private fun lanKindIcon(kind: String) = when (kind) {
    "tablet" -> Icons.Outlined.TabletAndroid
    "computer" -> Icons.Outlined.Laptop
    else -> Icons.Outlined.Smartphone
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LanSyncSection(onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val accent = LocalReminderPixel.current?.accent ?: LanClay
    val busy = LanSyncManager.busy
    val peers = LanSyncManager.peers
    @Suppress("UNUSED_VARIABLE")
    val pairRevision = LanSyncManager.pairRevision
    @Suppress("UNUSED_VARIABLE")
    val autoRevision = LanSyncManager.autoRevision
    val discoverable = LanSyncManager.discoverable(context)
    val autoSync = LanSyncManager.autoSyncEnabled(context)
    var forgetTarget by remember { mutableStateOf<LanPeer?>(null) }

    GlasmioGroupedList {
        if (peers.isEmpty()) {
            Text(
                text = stringResource(R.string.lan_no_devices),
                color = colors.secondaryContent,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 22.dp),
            )
        } else {
            peers.sortedBy { it.name.lowercase() }.forEachIndexed { index, peer ->
                val paired = LanSyncManager.isPaired(context, peer.deviceId)
                val last = LanSyncManager.lastSyncAt(context, peer.deviceId)
                GlasmioListRow(
                    title = LanSyncManager.peerName(context, peer.deviceId) ?: peer.name,
                    subtitle = when {
                        !paired -> stringResource(R.string.lan_row_not_paired)
                        last != null -> stringResource(R.string.lan_row_last_sync, lanSyncTime(last))
                        else -> stringResource(R.string.lan_row_never)
                    },
                    leading = {
                        Icon(lanKindIcon(peer.kind), contentDescription = null, tint = colors.secondaryContent, modifier = Modifier.size(22.dp))
                    },
                    showTopSeparator = index > 0,
                    showDisclosure = false,
                    enabled = !busy,
                    onClick = if (paired) null else ({ LanSyncManager.syncWith(peer) }),
                    trailing = {
                        Text(
                            text = stringResource(R.string.lan_row_sync),
                            color = accent,
                            fontSize = 16.sp,
                            modifier = Modifier.alpha(if (busy) 0.45f else 1f),
                        )
                    },
                    modifier = if (paired) Modifier.combinedClickable(
                        enabled = !busy,
                        onClick = { LanSyncManager.syncWith(peer) },
                        onLongClick = { forgetTarget = peer },
                    ) else Modifier,
                )
            }
        }
    }
    val footer = when {
        LanSyncManager.statusText != null -> LanSyncManager.statusText.orEmpty()
        LanSyncManager.permissionDenied && peers.isEmpty() -> stringResource(R.string.lan_error_permission)
        else -> null
    }
    if (footer != null) GlasmioGroupedTableFooter(footer)
    if (busy) {
        GlasmioGroupedList {
            GlasmioListRow(title = stringResource(R.string.action_cancel), showTopSeparator = false,
                showDisclosure = false, onClick = LanSyncManager::cancelSession)
        }
    }
    Spacer(Modifier.height(16.dp))

    // Conflicts waiting for a choice open the conflicts page; otherwise the same row shows the sync records.
    SyncConflictsEntry(onOpen)
    Spacer(Modifier.height(16.dp))

    GlasmioGroupedList {
        GlasmioListRow(
            title = stringResource(R.string.sync_content_title),
            detail = syncContentSummary(context, LanSyncManager.enabledCategoryCount(context)),
            showTopSeparator = false,
            onClick = { onOpen("sync/lan/content") },
        )
        GlasmioListRow(
            title = stringResource(R.string.lan_discoverable),
            showDisclosure = false,
            trailing = {
                GlasmioSwitch(
                    checked = discoverable,
                    onCheckedChange = { LanSyncManager.setDiscoverable(context, it) },
                )
            },
        )
        GlasmioListRow(
            title = stringResource(R.string.lan_auto_sync),
            showDisclosure = false,
            trailing = {
                GlasmioSwitch(
                    checked = autoSync,
                    onCheckedChange = { LanSyncManager.setAutoSyncEnabled(context, it) },
                )
            },
        )
        if (autoSync) {
            val paired = LanSyncManager.pairedDevices(context).map { it.first }.toSet()
            val count = LanSyncManager.autoPeers(context).count { it in paired }
            GlasmioListRow(
                title = stringResource(R.string.lan_auto_devices),
                detail = if (count == 0) stringResource(R.string.lan_auto_none) else stringResource(R.string.lan_auto_count, count),
                onClick = { onOpen("sync/lan/devices") },
            )
        }
    }
    GlasmioGroupedTableFooter(stringResource(R.string.lan_auto_footer_short))
    if (peers.any { LanSyncManager.isPaired(context, it.deviceId) }) {
        Spacer(Modifier.height(12.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .swipeActionSurface(accent, RoundedCornerShape(24.dp))
                .alpha(if (busy) 0.6f else 1f)
                .clickable(enabled = !busy) { LanSyncManager.syncAll(context) },
        ) {
            Text(stringResource(R.string.lan_sync_all), color = LocalReminderPixel.current?.onAccent ?: Color.White, fontSize = 16.sp)
        }
    }
    GlasmioGroupedTableFooter(stringResource(R.string.lan_footer))

    val target = forgetTarget
    GlasmioAlertDialog(
        visible = target != null,
        onDismissRequest = { forgetTarget = null },
        title = stringResource(R.string.lan_forget_title, target?.let { LanSyncManager.peerName(context, it.deviceId) ?: it.name }.orEmpty()),
        message = stringResource(R.string.lan_forget_message),
        messageColor = colors.secondaryContent,
        buttons = listOf(
            GlasmioAlertButtonSpec(stringResource(R.string.action_cancel), { forgetTarget = null }, GlasmioAlertButtonRole.Cancel),
            GlasmioAlertButtonSpec(stringResource(R.string.lan_forget), {
                target?.let { LanSyncManager.forget(context, it.deviceId) }
                forgetTarget = null
            }, GlasmioAlertButtonRole.Destructive),
        ),
    )
}

/** Chooses which paired devices get automatic syncs; devices that are away are listed too. */
@Composable
internal fun LanAutoDevicesPage(pageBackgroundColor: Color) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    @Suppress("UNUSED_VARIABLE")
    val autoRevision = LanSyncManager.autoRevision
    val chosen = LanSyncManager.autoPeers(context)
    val title = stringResource(R.string.lan_auto_devices)
    AboutPageShell(title, pageBackgroundColor) {
        item {
            val devices = LanSyncManager.pairedDevices(context)
            if (devices.isEmpty()) {
                GlasmioGroupedTableFooter(stringResource(R.string.lan_auto_empty))
            } else {
                GlasmioGroupedList {
                    devices.forEachIndexed { index, (id, name) ->
                        val nearby = LanSyncManager.peers.firstOrNull { it.deviceId == id }
                        val last = LanSyncManager.lastSyncAt(context, id)
                        GlasmioListRow(
                            title = name,
                            subtitle = when {
                                nearby == null -> stringResource(R.string.lan_row_away)
                                last != null -> stringResource(R.string.lan_row_last_sync, lanSyncTime(last))
                                else -> stringResource(R.string.lan_row_never)
                            },
                            leading = {
                                Icon(lanKindIcon(nearby?.kind ?: LanSyncManager.peerKind(context, id)), contentDescription = null, tint = colors.secondaryContent, modifier = Modifier.size(22.dp))
                            },
                            showTopSeparator = index > 0,
                            showDisclosure = false,
                            onClick = {
                                LanSyncManager.setAutoPeers(context, if (id in chosen) chosen - id else chosen + id)
                            },
                            trailing = {
                                if (id in chosen) SfIcon("checkmark", contentDescription = null, tint = LocalReminderPixel.current?.accent ?: LanClay)
                            },
                        )
                    }
                }
                GlasmioGroupedTableFooter(stringResource(R.string.lan_auto_pick_footer))
            }
        }
    }
}

@Composable
internal fun LanSyncConfirmDialog() {
    val request = LanSyncManager.confirmRequest
    val colors = GlasmioTheme.colors
    GlasmioAlertDialog(
        visible = request != null,
        onDismissRequest = { LanSyncManager.answerConfirm(false) },
        title = stringResource(R.string.lan_confirm_title, request?.peerName.orEmpty()),
        message = stringResource(R.string.lan_confirm_message, request?.code.orEmpty()),
        messageColor = colors.secondaryContent,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                stringResource(R.string.action_cancel),
                { LanSyncManager.answerConfirm(false) },
                GlasmioAlertButtonRole.Cancel,
            ),
            GlasmioAlertButtonSpec(
                stringResource(R.string.lan_confirm_action),
                { LanSyncManager.answerConfirm(true) },
                GlasmioAlertButtonRole.Default,
            ),
        ),
    )
}
