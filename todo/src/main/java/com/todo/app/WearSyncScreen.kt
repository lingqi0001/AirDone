package com.todo.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.chronotask.wear.model.WearPaths
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.Wearable
import com.todo.app.wear.WearPublisher
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

internal enum class PhoneWearState {
    Checking,
    Unsupported,
    Unpaired,
    MissingApp,
    Unreachable,
    Connected,
    ;

    fun tint(isDark: Boolean, secondary: Color): Color = when (this) {
        Connected -> if (isDark) Color(0xFF30D158) else Color(0xFF34C759)
        Unreachable -> if (isDark) Color(0xFFFF9F0A) else Color(0xFFFF9500)
        else -> secondary
    }

    val titleRes: Int
        get() = when (this) {
            Checking -> R.string.wear_sync_checking
            Unsupported -> R.string.wear_sync_unavailable
            Unpaired -> R.string.wear_sync_not_paired
            MissingApp -> R.string.wear_sync_missing_app
            Unreachable -> R.string.wear_sync_unreachable
            Connected -> R.string.wear_sync_connected
        }

    val subtitleRes: Int?
        get() = when (this) {
            Connected -> R.string.wear_sync_subtitle_connected
            MissingApp, Unreachable -> R.string.wear_sync_subtitle_paired
            Unpaired -> R.string.wear_sync_subtitle_unpaired
            Checking, Unsupported -> null
        }
}

internal data class PhoneWearStatus(
    val state: PhoneWearState = PhoneWearState.Checking,
    val pairedNames: List<String> = emptyList(),
    val lastSyncAtMs: Long? = null,
    val diagnostics: String = "",
)

internal fun probePhoneWearStatus(context: Context): PhoneWearStatus {
    val app = context.applicationContext
    val lastSync = WearPublisher.lastWatchSyncAtMs(app)
    val publishStatus = WearPublisher.lastPublishStatus(app)
    val localCheck = runCatching {
        Tasks.await(Wearable.getNodeClient(app).localNode, 4, TimeUnit.SECONDS)
    }
    if (localCheck.isFailure) {
        val reason = localCheck.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName } ?: "unavailable"
        return PhoneWearStatus(
            state = PhoneWearState.Unsupported,
            lastSyncAtMs = lastSync,
            diagnostics = "DataLayer ✗ ($reason)",
        )
    }

    val connectedNodes = runCatching {
        Tasks.await(Wearable.getNodeClient(app).connectedNodes, 4, TimeUnit.SECONDS)
    }.getOrDefault(emptyList())

    val reachableWear = runCatching {
        Tasks.await(
            Wearable.getCapabilityClient(app).getCapability(WearPaths.CAPABILITY_WEAR, CapabilityClient.FILTER_REACHABLE),
            4,
            TimeUnit.SECONDS,
        ).nodes
    }.getOrDefault(emptySet())

    val allWear = runCatching {
        Tasks.await(
            Wearable.getCapabilityClient(app).getCapability(WearPaths.CAPABILITY_WEAR, CapabilityClient.FILTER_ALL),
            4,
            TimeUnit.SECONDS,
        ).nodes
    }.getOrDefault(emptySet())

    val state = when {
        reachableWear.isNotEmpty() -> PhoneWearState.Connected
        allWear.isNotEmpty() -> PhoneWearState.Unreachable
        connectedNodes.isNotEmpty() -> PhoneWearState.MissingApp
        else -> PhoneWearState.Unpaired
    }

    val pairedNodes = (allWear + connectedNodes).distinctBy { it.id }
    val pairedNames = pairedNodes.mapNotNull { it.displayName.takeIf(String::isNotBlank) }
    val mark = { ok: Boolean -> if (ok) "✓" else "✗" }
    val deviceSuffix = if (pairedNames.isNotEmpty()) " (${pairedNames.joinToString(", ")})" else ""
    val diag = buildString {
        append("DataLayer ✓")
        append(" · paired ").append(mark(pairedNodes.isNotEmpty())).append(deviceSuffix)
        append(" · watchApp ").append(mark(allWear.isNotEmpty()))
        append(" · reachable ").append(mark(reachableWear.isNotEmpty()))
        append(" · last ").append(publishStatus)
    }

    return PhoneWearStatus(
        state = state,
        pairedNames = pairedNames,
        lastSyncAtMs = lastSync,
        diagnostics = diag,
    )
}

/**
 * Sync -> Sync with Watch page (mirrors iOS WatchSyncView in WatchLANHost.swift, adapted for
 * Wear OS Wearable Data Layer without LAN sharing).
 */
@Composable
internal fun WearSyncScreen(pageBackgroundColor: Color) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var status by remember {
        mutableStateOf(
            PhoneWearStatus(
                state = PhoneWearState.Checking,
                lastSyncAtMs = WearPublisher.lastWatchSyncAtMs(context),
                diagnostics = "Checking…",
            ),
        )
    }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var syncing by remember { mutableStateOf(false) }
    var diagExpanded by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val publishRevision = WearPublisher.syncRevision

    LaunchedEffect(refreshTrigger, publishRevision) {
        status = withContext(Dispatchers.IO) { probePhoneWearStatus(context) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nowMs = System.currentTimeMillis()
                refreshTrigger++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val capClient = Wearable.getCapabilityClient(context)
        val dataClient = Wearable.getDataClient(context)
        val capListener = CapabilityClient.OnCapabilityChangedListener { refreshTrigger++ }
        val dataListener = DataClient.OnDataChangedListener { events ->
            events.release()
            refreshTrigger++
        }
        runCatching { capClient.addListener(capListener, WearPaths.CAPABILITY_WEAR) }
        runCatching { dataClient.addListener(dataListener, Uri.parse("wear://*/chrono"), DataClient.FILTER_PREFIX) }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { capClient.removeListener(capListener, WearPaths.CAPABILITY_WEAR) }
            runCatching { dataClient.removeListener(dataListener) }
        }
    }

    fun triggerSyncNow() {
        if (syncing) return
        syncing = true
        scope.launch {
            val next = withContext(Dispatchers.IO) {
                runCatching { WearPublisher.publishNow(context) }
                probePhoneWearStatus(context)
            }
            nowMs = System.currentTimeMillis()
            status = next
            syncing = false
        }
    }

    AboutPageShell(
        title = stringResource(R.string.wear_sync_title),
        pageBackgroundColor = pageBackgroundColor,
    ) {
        item(key = "wear-status-card") {
            GlasmioGroupedList {
                PhoneWatchStatusCard(
                    status = status,
                    nowMs = nowMs,
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        item(key = "wear-diagnostics") {
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.wear_sync_connectivity),
                    showTopSeparator = false,
                    showDisclosure = false,
                    trailing = {
                        SfIcon(
                            systemName = if (diagExpanded) "chevron.down" else "chevron.forward",
                            contentDescription = null,
                            size = 14.dp,
                            tint = colors.secondaryContent,
                        )
                    },
                    onClick = { diagExpanded = !diagExpanded },
                )
                AnimatedVisibility(visible = diagExpanded) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glasmioGroupedListSeparator(colors.separator, visible = true, horizontalInset = 16.dp)
                            .clickable {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Watch Connectivity", status.diagnostics))
                                Toast.makeText(context, context.getString(R.string.license_copied_notice), Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        SelectionContainer {
                            Text(
                                text = status.diagnostics,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontFamily = FontFamily.Monospace,
                                color = colors.secondaryContent,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        item(key = "wear-sync-action") {
            val canSync = !syncing &&
                status.state != PhoneWearState.Checking &&
                status.state != PhoneWearState.Unsupported
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(if (syncing) R.string.sync_status_syncing else R.string.sync_now),
                    titleColor = if (canSync) colors.accent else colors.secondaryContent,
                    showTopSeparator = false,
                    showDisclosure = false,
                    enabled = canSync,
                    trailing = if (syncing) {
                        { ProgressDot() }
                    } else null,
                    onClick = ::triggerSyncNow,
                )
            }
            GlasmioGroupedTableFooter(stringResource(R.string.wear_sync_section_footer))
        }
    }
}

@Composable
private fun PhoneWatchStatusCard(
    status: PhoneWearStatus,
    nowMs: Long,
) {
    val colors = GlasmioTheme.colors
    val tint = status.state.tint(colors.isDark, colors.secondaryContent)
    val showFooter = status.state == PhoneWearState.Connected ||
        status.state == PhoneWearState.Unreachable ||
        status.state == PhoneWearState.MissingApp ||
        status.state == PhoneWearState.Unpaired

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(bottom = 14.dp),
        ) {
            PhoneGlyph(color = colors.content)
            Canvas(Modifier.width(34.dp).height(4.dp)) {
                drawLine(
                    color = tint,
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = if (status.state == PhoneWearState.Connected) null
                    else PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.alpha(if (status.state == PhoneWearState.Unpaired) 0.3f else 1f),
            ) {
                WatchGlyph(color = colors.content)
                if (status.state == PhoneWearState.Connected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(17.dp),
                    )
                } else {
                    Canvas(Modifier.size(6.dp)) {
                        drawCircle(color = tint)
                    }
                }
            }
        }

        SecondaryPageHeading(
            text = stringResource(status.state.titleRes),
            color = tint,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )

        status.state.subtitleRes?.let { subtitleRes ->
            Spacer(Modifier.height(4.dp))
            val subtitle = if (status.pairedNames.isNotEmpty() &&
                (status.state == PhoneWearState.Connected ||
                    status.state == PhoneWearState.Unreachable ||
                    status.state == PhoneWearState.MissingApp)
            ) {
                "${stringResource(subtitleRes)} · ${status.pairedNames.first()}"
            } else {
                stringResource(subtitleRes)
            }
            Text(
                text = subtitle,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = colors.secondaryContent,
                textAlign = TextAlign.Center,
            )
        }

        if (showFooter) {
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .glasmioGroupedListSeparator(colors.separator, visible = true)
                    .padding(top = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                val footerText = when (status.state) {
                    PhoneWearState.Unpaired -> stringResource(R.string.wear_sync_footer_unpaired)
                    PhoneWearState.MissingApp -> stringResource(R.string.wear_sync_footer_missing_app)
                    PhoneWearState.Connected, PhoneWearState.Unreachable -> {
                        val last = status.lastSyncAtMs
                        if (last != null) {
                            val rel = if (nowMs - last < 60_000L) {
                                stringResource(R.string.wear_sync_just_now)
                            } else {
                                DateUtils.getRelativeTimeSpanString(last, nowMs, DateUtils.MINUTE_IN_MILLIS).toString()
                            }
                            stringResource(R.string.wear_sync_last_sync, rel)
                        } else {
                            stringResource(R.string.wear_sync_awaiting_confirmation)
                        }
                    }
                    PhoneWearState.Checking, PhoneWearState.Unsupported -> ""
                }
                Text(
                    text = footerText,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = colors.secondaryContent,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Light-stroke smartphone outline matching iOS SF Symbol `iphone` at 50pt light. */
@Composable
private fun PhoneGlyph(color: Color) {
    Canvas(Modifier.width(29.dp).height(50.dp)) {
        val stroke = 2.dp.toPx()
        val inset = stroke / 2f
        val bodyW = size.width - stroke
        val bodyH = size.height - stroke
        drawRoundRect(
            color = color,
            topLeft = Offset(inset, inset),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(5.5.dp.toPx(), 5.5.dp.toPx()),
            style = Stroke(width = stroke),
        )
        // Top earpiece / pill
        val pillW = size.width * 0.30f
        drawLine(
            color = color,
            start = Offset((size.width - pillW) / 2f, size.height * 0.14f),
            end = Offset((size.width + pillW) / 2f, size.height * 0.14f),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
        // Bottom home bar
        val barW = size.width * 0.36f
        drawLine(
            color = color,
            start = Offset((size.width - barW) / 2f, size.height * 0.87f),
            end = Offset((size.width + barW) / 2f, size.height * 0.87f),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/** Light-stroke watch outline matching iOS SF Symbol `applewatch` at 50pt light, blank interior for status badge. */
@Composable
private fun WatchGlyph(color: Color) {
    Canvas(Modifier.width(34.dp).height(50.dp)) {
        val stroke = 2.dp.toPx()
        val caseW = size.width - 6.dp.toPx()
        val caseH = size.height * 0.60f
        val caseLeft = (size.width - caseW) / 2f - 1.dp.toPx()
        val caseTop = (size.height - caseH) / 2f

        // Top & bottom straps
        val strapW = caseW * 0.56f
        val strapLeft = caseLeft + (caseW - strapW) / 2f
        val strapInset = stroke / 2f
        drawRoundRect(
            color = color,
            topLeft = Offset(strapLeft, strapInset),
            size = Size(strapW, caseTop - strapInset + 1.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = 1.7.dp.toPx()),
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(strapLeft, caseTop + caseH - 1.dp.toPx()),
            size = Size(strapW, size.height - (caseTop + caseH) - strapInset + 1.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = 1.7.dp.toPx()),
        )

        // Watch body
        drawRoundRect(
            color = color,
            topLeft = Offset(caseLeft, caseTop),
            size = Size(caseW, caseH),
            cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
            style = Stroke(width = stroke),
        )

        // Digital crown on the right edge
        val crownX = caseLeft + caseW + stroke * 0.9f
        drawLine(
            color = color,
            start = Offset(crownX, caseTop + caseH * 0.28f),
            end = Offset(crownX, caseTop + caseH * 0.46f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}
