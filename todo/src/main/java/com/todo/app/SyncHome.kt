package com.todo.app

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.Offset
import androidx.core.graphics.PathParser
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.icons.SfIcon
import java.time.Instant

internal fun syncPageTitle(route: String) = when (route) {
    "sync/lan/content" -> R.string.sync_content_title
    "sync/lan/devices" -> R.string.lan_auto_devices
    "sync/lan/records" -> R.string.sync_conflicts_auto
    "sync/lan" -> R.string.lan_section_title
    "sync/cloud" -> R.string.sync_cloud_title
    "sync/icloud" -> R.string.icloud_reminders_title
    "sync/watch" -> R.string.wear_sync_title
    "sync/web" -> R.string.web_sync_title
    "sync/backup" -> R.string.sync_section_backup
    else -> R.string.sync_title
}

internal data class SyncCard(
    val symbol: String,
    val title: String,
    val detail: String,
    val status: String,
    val active: Boolean,
    val route: String,
)

@Composable
private fun pairedCount(): Int {
    val context = LocalContext.current
    return remember(context, LanSyncManager.pairRevision) { LanSyncManager.pairedDevices(context).size }
}

@Composable
private fun iCloudRemindersCard(): SyncCard {
    val context = LocalContext.current
    remember(context) { ICloudRemindersController.initialize(context) }
    val account = ICloudRemindersController.account
    val status = ICloudRemindersController.status
    val active = account != null && ICloudRemindersController.enabled && status !is ICloudSyncStatus.Error
    val statusText = when {
        account == null -> stringResource(R.string.icloud_status_not_connected)
        status is ICloudSyncStatus.Syncing -> stringResource(R.string.icloud_status_syncing)
        status is ICloudSyncStatus.AdpBlocked -> stringResource(R.string.icloud_status_adp_short)
        status is ICloudSyncStatus.Error -> stringResource(R.string.icloud_status_error_short)
        !ICloudRemindersController.enabled -> stringResource(R.string.sync_c_off)
        status is ICloudSyncStatus.Pending || ICloudRemindersController.hasPendingChanges -> stringResource(R.string.icloud_status_pending)
        ICloudRemindersController.lastSyncedAt > 0L -> stringResource(R.string.icloud_status_synced)
        else -> stringResource(R.string.sync_never)
    }
    return SyncCard(
            symbol = "icloud",
            title = stringResource(R.string.icloud_reminders_title),
            detail = stringResource(R.string.icloud_reminders_card_detail),
            status = statusText,
            active = active,
            route = "icloud-reminders",
    )
}

@Composable
internal fun ICloudRemindersCard(onOpen: () -> Unit) {
    SyncHomeCard(iCloudRemindersCard(), onOpen = onOpen)
}

@Composable
internal fun SyncAcrossDevicesCard(onOpen: () -> Unit) {
    val active = listOfNotNull(
        stringResource(R.string.lan_section_title).takeIf { pairedCount() > 0 },
        stringResource(R.string.sync_cloud_title).takeIf { AccountSessionStore.current != null && CloudSyncManager.enabled },
    )
    SyncHomeCard(SyncCard("arrow.triangle.2.circlepath", stringResource(R.string.settings_ui_sync_devices),
        stringResource(R.string.sync_devices_detail), active.joinToString(" · ").ifEmpty { stringResource(R.string.sync_c_off) },
        active.isNotEmpty(), "sync"), onOpen = onOpen)
}

@Composable
internal fun TodoSyncScreen(pageBackgroundColor: Color, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    remember(context) { CloudSyncManager.initialize(context) }
    val paired = pairedCount()
    val signedIn = AccountSessionStore.current != null
    val cloud = signedIn && CloudSyncManager.enabled
    val export = context.getSharedPreferences("backup_history", Context.MODE_PRIVATE).getLong("last_export", 0L)
    val lanStatus = LanSyncManager.statusText ?: if (paired > 0) stringResource(R.string.lan_paired_count, paired)
        else stringResource(R.string.lan_no_pairs)
    val backupStatus = if (export > 0) {
        android.text.format.DateUtils.getRelativeTimeSpanString(
            export, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS,
        ).toString()
    } else stringResource(R.string.backup_none_yet)
    val watch by produceState(PhoneWearState.Checking, context) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { probePhoneWearStatus(context).state }
    }
    val cards = listOf(
        iCloudRemindersCard(),
        SyncCard("wifi", stringResource(R.string.lan_section_title), stringResource(R.string.sync_lan_detail),
            lanStatus, paired > 0, "sync/lan"),
        SyncCard("cloud", stringResource(R.string.sync_cloud_title), stringResource(R.string.sync_cloud_detail),
            stringResource(if (!signedIn) R.string.cloud_logged_out else if (cloud) R.string.cloud_auto_on else R.string.cloud_auto_off),
            cloud, "sync/cloud"),
        SyncCard("globe", stringResource(R.string.web_sync_title), stringResource(R.string.sync_web_detail),
            if (LanSyncManager.readWebMode(context) == WebSyncMode.Wifi) "Wi-Fi" else stringResource(R.string.web_sync_mode_bluetooth),
            false, "sync/web"),
        SyncCard("applewatch", stringResource(R.string.wear_sync_title), stringResource(R.string.sync_watch_detail),
            stringResource(watch.titleRes), watch == PhoneWearState.Connected, "sync/watch"),
        SyncCard("archivebox", stringResource(R.string.sync_section_backup), stringResource(R.string.sync_backup_detail),
            backupStatus, false, "sync/backup"),
    )
    AboutPageShell(stringResource(R.string.sync_title), pageBackgroundColor) {
        item {
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val columns = when {
                    maxWidth >= 900.dp -> 3
                    maxWidth >= 568.dp -> 2
                    else -> 1
                }
                val gap = if (columns == 1) 10.dp else 16.dp
                Column(Modifier.widthIn(max = 1080.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
                    cards.chunked(columns).forEach { group ->
                        if (columns == 1) {
                            val card = group.first()
                            SyncHomeCard(card) { onOpen(card.route) }
                        } else {
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                                group.forEach { card ->
                                    SyncHomeCard(card, Modifier.weight(1f).fillMaxHeight(), tile = true) { onOpen(card.route) }
                                }
                                repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SyncHomeCard(card: SyncCard, modifier: Modifier = Modifier, tile: Boolean = false, onOpen: () -> Unit) {
    val colors = GlasmioTheme.colors
    val pixel = reminderPixelOn()
    val surface = modifier.fillMaxWidth().heightIn(min = 104.dp)
        .reminderGroupedCard(Modifier.clip(ContinuousRoundedRectangle(26.dp)).background(colors.elevatedBackground)).clickable(role = Role.Button, onClick = onOpen)
    val badge: @Composable () -> Unit = {
        Box(Modifier.size(48.dp).calendarChip(colors.groupedBackground, CircleShape), contentAlignment = Alignment.Center) {
            SyncGlyph(card.symbol, tile, pixel, colors.content)
        }
    }
    val arrow: @Composable () -> Unit = {
        SfIcon("chevron.forward", null, tint = colors.tertiaryContent, size = 14.dp, mirrored = true)
    }
    val text: @Composable () -> Unit = {
        Text(card.title, color = colors.content, fontSize = if (tile) 19.sp else 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(if (tile) 4.dp else 3.dp))
        Text(card.detail, color = colors.secondaryContent, fontSize = 15.sp, lineHeight = 20.sp)
    }
    val status: @Composable () -> Unit = {
        if (card.status.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Spacer(Modifier.size(7.dp).calendarChip(if (card.active) Color(0xFF34C759) else colors.tertiaryContent, CircleShape))
            if (card.status.isNotBlank()) {
                Text(card.status, color = colors.secondaryContent, fontSize = 13.sp, lineHeight = 17.sp)
            }

        }
    }
    if (tile) {
        Column(surface.padding(22.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                badge()
                Box(Modifier.padding(top = 4.dp)) { arrow() }
            }
            Spacer(Modifier.height(16.dp))
            text()
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(14.dp))
            status()
        }
    } else {
        Row(surface.padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            badge()
            Column(Modifier.weight(1f)) {
                text()
                if (card.status.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    status()
                }
            }
            arrow()
        }
    }
}

// The bundled symbol font may lack these glyphs. Keep the same outlines on all devices.
@Composable
private fun SyncGlyph(symbol: String, tile: Boolean, pixel: Boolean, tint: Color) {
    val size = if (tile) 22.dp else 24.dp
    val path = remember(symbol) {
        val data = when (symbol) {
            "applewatch" -> "M7 5L8 1H16L17 5 M7 19L8 23H16L17 19 M9 5H15Q19 5 19 9V15Q19 19 15 19H9Q5 19 5 15V9Q5 5 9 5Z M21 9V11"
            "archivebox" -> "M3 4H21Q22 4 22 5V8H2V5Q2 4 3 4Z M4 8V18Q4 20 6 20H18Q20 20 20 18V8 M9 12H15"
            "cloud" -> "M6 19C0 19 0 10 5 10C6 2 17 2 18 10C24 10 24 19 18 19Z"
            "arrow.triangle.2.circlepath" -> "M3 11C4 2 16 0 20 8 M20 3V8H15 M21 13C20 22 8 24 4 16 M4 21V16H9"
            else -> null
        }
        data?.let { PathParser.createPathFromPathData(it).asComposePath() }
    }
    when {
        pixel && path == null -> PixelSymbol(symbol, tint, rows = 11, cell = 2.dp)
        path == null -> SfIcon(symbol, null, tint = tint, size = size, weight = FontWeight.Normal)
        else -> Canvas(Modifier.size(size)) {
            scale(this.size.width / 24f, pivot = Offset.Zero) {
                drawPath(path, tint, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
