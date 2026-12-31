package com.todo.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.PathParser
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Port of ITD/TodoReminders/Features/Data/DownloadVersionsView.swift.

private val DownloadAccentClay = Color(0xFFD07252)

internal object ChronoDownload {
    const val appStore = "https://apps.apple.com/app/id6842751713"
    const val thisApp = appStore
    const val web = "https://chrono.lmo2027.xyz"
    const val allVersions = "https://chrono.lmo2027.xyz/download"

    fun otherAppleDevices(): List<DownloadTarget> =
        listOf(DownloadTarget.iPhone, DownloadTarget.iPad, DownloadTarget.Mac)
}

internal enum class DownloadTarget(val deviceName: String) {
    iPhone("iPhone"),
    iPad("iPad"),
    Mac("Mac"),
    Watch("Apple Watch"),
    Web(""),
    More(""),
    ;

    val symbol: String
        get() = when (this) {
            iPhone -> "iphone"
            iPad -> "ipad.landscape"
            Mac -> "laptopcomputer"
            Watch -> "applewatch"
            Web -> "globe"
            More -> "arrow.down.circle"
        }

    val link: String?
        get() = when (this) {
            iPhone, iPad, Mac -> ChronoDownload.thisApp
            Watch -> null
            Web -> ChronoDownload.web
            More -> ChronoDownload.allVersions
        }

    /** Matches ITD `DownloadTarget.sheetHeight`. */
    val sheetHeight: Dp
        get() = when (this) {
            iPhone, iPad -> 480.dp
            More -> 510.dp
            Mac -> 420.dp
            Watch -> 300.dp
            Web -> 350.dp
        }

    @Composable
    fun titleText(): String = when (this) {
        Web -> stringResource(R.string.dp_download_web_version)
        More -> stringResource(R.string.dp_download_more_devices)
        else -> deviceName
    }

    @Composable
    fun detailText(): String = when (this) {
        iPhone -> stringResource(R.string.dp_download_or_later, "iOS 17")
        iPad -> stringResource(R.string.dp_download_or_later, "iPadOS 17")
        Mac -> stringResource(R.string.dp_download_mac_req)
        Watch -> stringResource(R.string.dp_download_or_later, "watchOS 10")
        Web -> stringResource(R.string.dp_download_web_detail)
        More -> stringResource(R.string.dp_download_more_detail)
    }

    @Composable
    fun buttonText(): String = when (this) {
        Web -> stringResource(R.string.dp_download_address)
        More -> stringResource(R.string.dp_download_view)
        else -> stringResource(R.string.dp_download_get)
    }

    @Composable
    fun sheetTitleText(): String = when (this) {
        Web -> stringResource(R.string.dp_download_use_computer)
        More -> stringResource(R.string.dp_download_more_devices)
        else -> stringResource(R.string.dp_download_install_on, deviceName)
    }
}

// ─────────────────────────────── Settings card ───────────────────────────────

/** "Download Other Versions" under Sync Across Devices: the same card, with a picture of the app on a Mac and a Watch. */
@Composable
internal fun DownloadVersionsCard(
    onClick: () -> Unit,
    onRowSurface: Boolean = false,
) {
    val colors = GlasmioTheme.colors
    val config = LocalConfiguration.current
    val devices = remember {
        ChronoDownload.otherAppleDevices().map { it.deviceName }
    }
    val hideArt = LocalDensity.current.fontScale >= 1.6f
    val cardModifier = if (onRowSurface) {
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
            .fillMaxWidth()
            .reminderGroupedCard(Modifier.clip(ContinuousRoundedRectangle(26.dp)).background(colors.elevatedBackground))
            .clickable(role = Role.Button, onClick = onClick)
    }
    Row(
        modifier = cardModifier
            .heightIn(min = 128.dp)
            .padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = stringResource(R.string.dp_download_other_versions),
                color = colors.content,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.dp_download_available_for, "${devices[0]}, ${devices[1]}", devices[2]),
                color = colors.secondaryContent,
                fontSize = 15.sp,
                lineHeight = 20.sp,
            )
        }
        if (!hideArt) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    LaptopArt(width = 151.dp, modifier = Modifier.padding(end = 6.dp, bottom = 6.dp))
                    WatchArt(width = 37.dp)
                }
            }
        }
        SfIcon("chevron.forward", contentDescription = null, tint = colors.tertiaryContent, size = 13.dp, mirrored = true)
    }
}

// ─────────────────────────────── Page ───────────────────────────────

@Composable
internal fun DownloadVersionsScreen(
    pageBackgroundColor: Color,
    onOpenSync: () -> Unit = {},
) {
    val colors = GlasmioTheme.colors
    val otherDevices = remember { ChronoDownload.otherAppleDevices() }
    var selectedTarget by remember { mutableStateOf<DownloadTarget?>(null) }
    // On Android, Wear OS pairing does NOT mean Apple Watch is installed; keep false so the Apple Watch row stays truthful.
    val watchInstalled = false

    AboutPageShell(
        title = stringResource(R.string.dp_download_other_versions),
        pageBackgroundColor = pageBackgroundColor,
        overlayContent = {
            DownloadInstallSheet(
                target = selectedTarget,
                onDismiss = { selectedTarget = null },
            )
        },
    ) {
        item(key = "download-hero") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DeviceLineup(Modifier.padding(bottom = 14.dp))
                Text(
                    text = stringResource(R.string.dp_download_pick_up),
                    color = colors.content,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.dp_download_once_synced),
                    color = colors.secondaryContent,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }

        item(key = "download-full-features") {
            SecondaryPageSectionTitle("完整版 Chrono 包含的功能")
            GlasmioGroupedList {
                val features = listOf(
                    Triple("calendar", "日历与日程", "月 / 周 / 日视图、节假日、生日与系统日历双向同步"),
                    Triple("hourglass", "时刻与倒数日", "重要日子卡片、多种海报排版与纪念手账"),
                    Triple("timer", "专注计时器", "多款表盘皮肤、正计时、倒计时与分段计时"),
                    Triple("square.grid.2x2", "四象限矩阵", "按重要与紧急自动归类任务，高效聚焦"),
                    Triple("book", "课程表", "支持图片 OCR 导入课表、调休与上课提醒"),
                    Triple("rectangle.3.group", "全套桌面小组件与手账", "日历、倒数日、计时器、课表、四象限等丰富桌面组件"),
                    Triple("arrow.triangle.2.circlepath", "全平台同步", "iPhone、iPad、Mac、Apple Watch、Android 与网页端数据互通"),
                )
                features.forEachIndexed { idx, (symbol, title, desc) ->
                    GlasmioListRow(
                        title = title,
                        subtitle = desc,
                        leading = {
                            SfIcon(symbol, null, tint = DownloadAccentClay, size = 20.dp)
                        },
                        leadingSpacing = 14.dp,
                        separatorUnderLeading = true,
                        showTopSeparator = idx > 0,
                        showDisclosure = false,
                    )
                }
            }
            GlasmioGroupedTableFooter("当前版本为精简的「纯提醒事项」版本，专注与苹果官方 iCloud 提醒事项深度同步。如需完整效率套件，请前往下方下载完整版。")
            Spacer(Modifier.height(24.dp))
        }

        item(key = "download-apple") {
            SecondaryPageSectionTitle(stringResource(R.string.dp_download_apple_devices))
            GlasmioGroupedList {
                otherDevices.forEachIndexed { index, device ->
                    DownloadTargetRow(
                        target = device,
                        installed = false,
                        showTopSeparator = index > 0,
                        onAction = { selectedTarget = device },
                    )
                }
                DownloadTargetRow(
                    target = DownloadTarget.Watch,
                    installed = watchInstalled,
                    showTopSeparator = otherDevices.isNotEmpty(),
                    onAction = { selectedTarget = DownloadTarget.Watch },
                )
            }
            Spacer(Modifier.height(24.dp))
        }

        item(key = "download-other") {
            SecondaryPageSectionTitle(stringResource(R.string.dp_download_other_devices))
            GlasmioGroupedList {
                DownloadTargetRow(
                    target = DownloadTarget.Web,
                    installed = false,
                    showTopSeparator = false,
                    onAction = { selectedTarget = DownloadTarget.Web },
                )
                DownloadTargetRow(
                    target = DownloadTarget.More,
                    installed = false,
                    showTopSeparator = true,
                    onAction = { selectedTarget = DownloadTarget.More },
                )
            }
            Spacer(Modifier.height(24.dp))
        }

        item(key = "download-after") {
            SecondaryPageSectionTitle(stringResource(R.string.dp_download_after_installing))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.dp_download_sync_devices),
                    leading = {
                        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                            DownloadGlyph("arrow.triangle.2.circlepath", colors.content, size = 21.dp)
                        }
                    },
                    leadingSpacing = 12.dp,
                    separatorUnderLeading = true,
                    showTopSeparator = false,
                    onClick = onOpenSync,
                    trailing = {
                        SfIcon("chevron.forward", contentDescription = null, tint = colors.tertiaryContent, size = 13.dp, mirrored = true)
                    },
                )
            }
            GlasmioGroupedTableFooter(stringResource(R.string.dp_download_icloud_footer))
        }
    }
}

@Composable
private fun DownloadTargetRow(
    target: DownloadTarget,
    installed: Boolean,
    showTopSeparator: Boolean,
    onAction: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val title = target.titleText()
    val buttonLabel = target.buttonText()
    val pixel = reminderPixelOn()
    Column(Modifier.fillMaxWidth()) {
        if (showTopSeparator) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 62.dp)
                    .glasmioGroupedListSeparator(colors.separator, visible = true),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                DownloadGlyph(target.symbol, colors.content, size = 23.dp)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(title, color = colors.content, fontSize = 17.sp)
                Text(target.detailText(), color = colors.secondaryContent, fontSize = 13.sp, lineHeight = 17.sp)
            }
            if (installed) {
                Text(
                    text = stringResource(R.string.dp_download_installed),
                    color = colors.secondaryContent,
                    fontSize = 15.sp,
                )
            } else if (pixel) {
                val px = LocalReminderPixel.current!!
                PixelButton(
                    onClick = onAction,
                    modifier = Modifier.semantics { contentDescription = "$buttonLabel, $title" },
                    fill = px.panel,
                    hi = px.panelHi,
                    shade = px.panelShade,
                ) {
                    Text(
                        text = buttonLabel,
                        color = px.ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(CircleShape)
                        .border(0.8.dp, colors.separator, CircleShape)
                        .background(colors.content.copy(alpha = if (colors.isDark) 0.14f else 0.06f))
                        .clickable(role = Role.Button, onClick = onAction)
                        .semantics { contentDescription = "$buttonLabel, $title" }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = buttonLabel,
                        color = colors.content,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadGlyph(symbol: String, tint: Color, size: Dp) {
    if (reminderPixelOn() && symbol != "iphone" && symbol != "ipad.landscape" && symbol != "laptopcomputer" && symbol != "applewatch" && symbol != "arrow.down.circle") {
        PixelSymbol(symbol, tint, rows = 11, cell = 1.9.dp)
        return
    }
    val pathData = remember(symbol) {
        when (symbol) {
            "iphone" -> "M8 2H16Q18 2 18 4V20Q18 22 16 22H8Q6 22 6 20V4Q6 2 8 2Z M10.5 19H13.5"
            "ipad.landscape" -> "M4 5H20Q22 5 22 7V17Q22 19 20 19H4Q2 19 2 17V7Q2 5 4 5Z M19.5 10.5V13.5"
            "laptopcomputer" -> "M4 5H20Q21 5 21 6V16H3V6Q3 5 4 5Z M1 16H23L22 18.5Q21.7 19 21 19H3Q2.3 19 2 18.5Z"
            "applewatch" -> "M7 5L8 1H16L17 5 M7 19L8 23H16L17 19 M9 5H15Q19 5 19 9V15Q19 19 15 19H9Q5 19 5 15V9Q5 5 9 5Z M21 9V11"
            "globe" -> "M12 2A10 10 0 1 0 12 22A10 10 0 1 0 12 2Z M2 12H22 M12 2C15 5 16.5 8.5 16.5 12C16.5 15.5 15 19 12 22 M12 2C9 5 7.5 8.5 7.5 12C7.5 15.5 9 19 12 22"
            "arrow.down.circle" -> "M12 2A10 10 0 1 0 12 22A10 10 0 1 0 12 2Z M12 7V16 M8 12.5L12 16.5L16 12.5"
            "arrow.triangle.2.circlepath" -> "M3 11C4 2 16 0 20 8 M20 3V8H15 M21 13C20 22 8 24 4 16 M4 21V16H9"
            else -> null
        }
    }
    if (pathData == null) {
        SfIcon(symbol, contentDescription = null, tint = tint, size = size)
        return
    }
    val path = remember(pathData) { PathParser.createPathFromPathData(pathData).asComposePath() }
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            drawPath(path, tint, style = Stroke(1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

// ─────────────────────────────── Install sheet ───────────────────────────────

@Composable
private fun DownloadInstallSheet(
    target: DownloadTarget?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val scroll = rememberScrollState()
    var copied by remember(target) { mutableStateOf(false) }
    val active = target
    val title = active?.sheetTitleText().orEmpty()

    GlasmioBottomSheet(
        visible = active != null,
        sheetState = sheetState,
        onDismissRequest = onDismiss,
        fitContent = true,
        showGrabber = true,
        title = title,
        topBarBlurProgress = sheetScrollBlurProgress(scroll),
        topBar = {
            GlasmioSheetTopToolbar(
                title = title,
                actions = {
                    GlasmioSheetToolbarButton(onClick = onDismiss) {
                        SfIcon("xmark", contentDescription = stringResource(R.string.dp_download_close), tint = colors.content)
                    }
                },
            )
        },
    ) {
        val current = active ?: return@GlasmioBottomSheet
        val pad = LocalGlasmioSheetContentPadding.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = current.sheetHeight)
                .verticalScroll(scroll)
                .padding(top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (current) {
                    DownloadTarget.iPhone, DownloadTarget.iPad -> {
                        QRCodeImage(ChronoDownload.thisApp)
                        InstallNote(stringResource(R.string.dp_download_scan_store, current.deviceName))
                    }
                    DownloadTarget.Mac -> {
                        InstallSteps(
                            listOf(
                                stringResource(R.string.dp_download_mac_step1),
                                stringResource(R.string.dp_download_mac_step2),
                                stringResource(R.string.dp_download_mac_step3),
                            ),
                        )
                    }
                    DownloadTarget.Watch -> {
                        InstallSteps(
                            listOf(
                                stringResource(R.string.dp_download_watch_step1),
                                stringResource(R.string.dp_download_watch_step2),
                                stringResource(R.string.dp_download_watch_step3),
                            ),
                        )
                    }
                    DownloadTarget.Web -> {
                        InstallAddress(
                            url = ChronoDownload.web,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                        InstallNote(stringResource(R.string.dp_download_web_note))
                    }
                    DownloadTarget.More -> {
                        QRCodeImage(ChronoDownload.allVersions)
                        InstallNote(stringResource(R.string.dp_download_more_note), bottom = 2.dp)
                        InstallAddress(
                            url = ChronoDownload.allVersions,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                            modifier = Modifier.padding(bottom = 20.dp),
                        )
                    }
                }
                current.link?.let { link ->
                    InstallActions(
                        link = link,
                        copied = copied,
                        onShare = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, link)
                            }
                            runCatching { context.startActivity(Intent.createChooser(send, null)) }
                        },
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Reminders", link))
                            copied = true
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun InstallNote(text: String, bottom: Dp = 20.dp) {
    Text(
        text = text,
        color = GlasmioTheme.colors.secondaryContent,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 12.dp, bottom = bottom),
    )
}

@Composable
private fun InstallAddress(
    url: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
) {
    val display = remember(url) { url.removePrefix("https://").removePrefix("http://") }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        SelectionContainer(modifier = modifier) {
            Text(
                text = display,
                color = GlasmioTheme.colors.content,
                fontSize = fontSize,
                fontWeight = fontWeight,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = fontSize * 0.6f, maxFontSize = fontSize),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun InstallSteps(items: List<String>) {
    val colors = GlasmioTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items.forEachIndexed { index, text ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = (index + 1).toString(),
                    color = colors.secondaryContent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.widthIn(min = 16.dp).alignByBaseline(),
                )
                Text(
                    text = text,
                    color = colors.content,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    modifier = Modifier.weight(1f).alignByBaseline(),
                )
            }
        }
    }
}

@Composable
private fun InstallActions(
    link: String,
    copied: Boolean,
    onShare: () -> Unit,
    onCopy: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val px = LocalReminderPixel.current
    val fill = px?.accent ?: DownloadAccentClay
    val ink = px?.onAccent ?: Color(0xFFF5F1E3)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .swipeActionSurface(fill, RoundedCornerShape(25.dp))
                .clickable(role = Role.Button, onClick = onShare),
        ) {
            Text(
                text = stringResource(R.string.dp_download_send_link),
                color = ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clickable(role = Role.Button, onClick = onCopy),
        ) {
            Text(
                text = stringResource(if (copied) R.string.dp_download_copied else R.string.dp_download_copy_link),
                color = colors.secondaryContent,
                fontSize = 15.sp,
            )
        }
    }
}

// ─────────────────────────────── QR Code ───────────────────────────────

/** A link as a QR code, always black on white so cameras read it in dark mode too. */
@Composable
private fun QRCodeImage(url: String) {
    val colors = GlasmioTheme.colors
    val pixel = reminderPixelOn()
    val matrix = remember(url) { runCatching { QrCodeM.encode(url) }.getOrNull() }
    val shape = if (pixel) RoundedCornerShape(0.dp) else ContinuousRoundedRectangle(20.dp)
    val qrLabel = stringResource(R.string.dp_download_qr_code)
    Box(
        modifier = Modifier
            .size(184.dp)
            .clip(shape)
            .background(Color.White)
            .border(0.5.dp, colors.separator, shape)
            .padding(14.dp)
            .semantics { contentDescription = qrLabel },
        contentAlignment = Alignment.Center,
    ) {
        if (matrix != null) {
            Canvas(Modifier.fillMaxSize()) {
                val n = matrix.size
                val cellW = size.width / n
                val cellH = size.height / n
                for (r in 0 until n) {
                    val row = matrix[r]
                    var c = 0
                    while (c < n) {
                        if (!row[c]) { c++; continue }
                        val start = c
                        while (c < n && row[c]) c++
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(start * cellW, r * cellH),
                            size = Size((c - start) * cellW + 0.5f, cellH + 0.5f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Self-contained ISO/IEC 18004 QR Code encoder: byte mode, Error Correction level M, versions 1..6.
 * Zero external dependencies.
 */
internal object QrCodeM {
    private class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val dataCodewords: Int,
        val ecPerBlock: Int,
        val blocks: Int,
        val align: IntArray,
    )

    private val SPECS = arrayOf(
        VersionSpec(1, 26, 16, 10, 1, intArrayOf()),
        VersionSpec(2, 44, 28, 16, 1, intArrayOf(6, 18)),
        VersionSpec(3, 70, 44, 26, 1, intArrayOf(6, 22)),
        VersionSpec(4, 100, 64, 18, 2, intArrayOf(6, 26)),
        VersionSpec(5, 134, 86, 24, 2, intArrayOf(6, 30)),
        VersionSpec(6, 172, 108, 16, 4, intArrayOf(6, 34)),
    )

    private val EXP = IntArray(512)
    private val LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            EXP[i] = x
            LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) EXP[i] = EXP[i - 255]
    }

    private fun gfMul(a: Int, b: Int): Int = if (a == 0 || b == 0) 0 else EXP[LOG[a] + LOG[b]]

    private fun rsGenerator(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val factor = EXP[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], factor)
            }
            poly = next
        }
        return poly
    }

    private fun rsRemainder(data: IntArray, ecLen: Int): IntArray {
        val gen = rsGenerator(ecLen)
        val rem = IntArray(ecLen)
        for (b in data) {
            val factor = b xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            if (factor != 0) {
                for (j in 0 until ecLen) {
                    rem[j] = rem[j] xor gfMul(gen[j + 1], factor)
                }
            }
        }
        return rem
    }

    /** Format info for EC level M (bits 00) and mask 0..7, BCH(15,5) masked with 0x5412. */
    private fun formatBits(mask: Int): Int {
        val data = (0b00 shl 3) or mask
        var rem = data shl 10
        val poly = 0b10100110111
        for (bit in 14 downTo 10) {
            if ((rem and (1 shl bit)) != 0) rem = rem xor (poly shl (bit - 10))
        }
        return ((data shl 10) or rem) xor 0x5412
    }

    fun encode(text: String): Array<BooleanArray> {
        val bytes = text.toByteArray(Charsets.UTF_8)
        // Header: 4 bits mode (0100) + 8 bits byte count (valid for versions 1..9).
        val spec = SPECS.firstOrNull { bytes.size + 2 <= it.dataCodewords }
            ?: error("URL too long for QR v1..6 EC-M (${bytes.size} bytes)")

        val bits = ArrayList<Int>(spec.dataCodewords * 8)
        fun pushBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits += (value ushr i) and 1
        }
        pushBits(0b0100, 4)
        pushBits(bytes.size, 8)
        for (b in bytes) pushBits(b.toInt() and 0xFF, 8)
        val capBits = spec.dataCodewords * 8
        repeat(minOf(4, capBits - bits.size)) { bits += 0 }
        while (bits.size % 8 != 0) bits += 0
        val dataBytes = IntArray(spec.dataCodewords)
        var idx = 0
        var bi = 0
        while (bi < bits.size) {
            var v = 0
            for (k in 0 until 8) v = (v shl 1) or bits[bi++]
            dataBytes[idx++] = v
        }
        val pads = intArrayOf(0xEC, 0x11)
        var pi = 0
        while (idx < dataBytes.size) {
            dataBytes[idx++] = pads[pi and 1]
            pi++
        }

        // Split into equal blocks (all v1..6 EC-M specs have equal block sizes).
        val blockLen = spec.dataCodewords / spec.blocks
        val dataBlocks = Array(spec.blocks) { b -> dataBytes.copyOfRange(b * blockLen, (b + 1) * blockLen) }
        val ecBlocks = Array(spec.blocks) { b -> rsRemainder(dataBlocks[b], spec.ecPerBlock) }
        val stream = IntArray(spec.totalCodewords)
        var si = 0
        for (i in 0 until blockLen) for (b in 0 until spec.blocks) stream[si++] = dataBlocks[b][i]
        for (i in 0 until spec.ecPerBlock) for (b in 0 until spec.blocks) stream[si++] = ecBlocks[b][i]

        val n = spec.version * 4 + 17
        val base = Array(n) { BooleanArray(n) }
        val isFunc = Array(n) { BooleanArray(n) }

        fun setFunc(r: Int, c: Int, dark: Boolean) {
            if (r !in 0 until n || c !in 0 until n) return
            base[r][c] = dark
            isFunc[r][c] = true
        }

        fun placeFinder(top: Int, left: Int) {
            for (dr in -1..7) for (dc in -1..7) {
                val r = top + dr
                val c = left + dc
                if (r !in 0 until n || c !in 0 until n) continue
                val dark = dr in 0..6 && dc in 0..6 && (
                    dr == 0 || dr == 6 || dc == 0 || dc == 6 || (dr in 2..4 && dc in 2..4)
                    )
                setFunc(r, c, dark)
            }
        }

        placeFinder(0, 0)
        placeFinder(0, n - 7)
        placeFinder(n - 7, 0)

        // Timing patterns.
        for (i in 8 until n - 8) {
            val dark = (i and 1) == 0
            setFunc(6, i, dark)
            setFunc(i, 6, dark)
        }

        // Alignment patterns (skip corners overlapping finders).
        val align = spec.align
        for (ar in align) for (ac in align) {
            if ((ar <= 8 && ac <= 8) || (ar <= 8 && ac >= n - 9) || (ar >= n - 9 && ac <= 8)) continue
            for (dr in -2..2) for (dc in -2..2) {
                val dark = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc)) != 1
                setFunc(ar + dr, ac + dc, dark)
            }
        }

        // Reserve format info strips & dark module.
        for (i in 0..8) {
            if (i != 6) {
                isFunc[8][i] = true
                isFunc[i][8] = true
            }
        }
        for (i in 0..7) isFunc[8][n - 1 - i] = true
        for (i in 0..6) isFunc[n - 1 - i][8] = true
        setFunc(4 * spec.version + 9, 8, true)

        // Place data + EC bits in standard upward/downward zigzag (skipping col 6).
        val totalBits = stream.size * 8
        var bitPos = 0
        var col = n - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col--
            for (step in 0 until n) {
                val row = if (upward) n - 1 - step else step
                for (dx in 0..1) {
                    val c = col - dx
                    if (isFunc[row][c]) continue
                    val dark = if (bitPos < totalBits) {
                        ((stream[bitPos ushr 3] ushr (7 - (bitPos and 7))) and 1) == 1
                    } else {
                        false
                    }
                    base[row][c] = dark
                    bitPos++
                }
            }
            upward = !upward
            col -= 2
        }

        var bestMask = 0
        var bestScore = Int.MAX_VALUE
        var bestGrid = base
        for (mask in 0..7) {
            val grid = Array(n) { r -> base[r].clone() }
            for (r in 0 until n) for (c in 0 until n) {
                if (isFunc[r][c]) continue
                val invert = when (mask) {
                    0 -> (r + c) % 2 == 0
                    1 -> r % 2 == 0
                    2 -> c % 3 == 0
                    3 -> (r + c) % 3 == 0
                    4 -> ((r / 2) + (c / 3)) % 2 == 0
                    5 -> (r * c) % 2 + (r * c) % 3 == 0
                    6 -> ((r * c) % 2 + (r * c) % 3) % 2 == 0
                    else -> ((r + c) % 2 + (r * c) % 3) % 2 == 0
                }
                if (invert) grid[r][c] = !grid[r][c]
            }
            writeFormat(grid, n, formatBits(mask))
            val score = penalty(grid, n)
            if (score < bestScore) {
                bestScore = score
                bestMask = mask
                bestGrid = grid
            }
        }
        @Suppress("UNUSED_VARIABLE") val chosen = bestMask
        return bestGrid
    }

    private fun writeFormat(grid: Array<BooleanArray>, n: Int, fmt: Int) {
        // Bit 14 is MSB, bit 0 is LSB.
        fun bit(i: Int) = ((fmt ushr i) and 1) == 1
        // Copy 1: around top-left finder.
        val tl = arrayOf(
            8 to 0, 8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5, 8 to 7, 8 to 8,
            7 to 8, 5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8,
        )
        for (k in 0..14) {
            val (r, c) = tl[k]
            grid[r][c] = bit(14 - k)
        }
        // Copy 2: bottom-left vertical (bits 14..8) and top-right horizontal (bits 7..0).
        for (k in 0..6) grid[n - 1 - k][8] = bit(14 - k)
        for (k in 0..7) grid[8][n - 8 + k] = bit(7 - k)
    }

    private fun penalty(grid: Array<BooleanArray>, n: Int): Int {
        var score = 0
        // N1: runs of >= 5 same-color modules in rows and columns.
        for (r in 0 until n) {
            var run = 1
            for (c in 1 until n) {
                if (grid[r][c] == grid[r][c - 1]) run++ else {
                    if (run >= 5) score += 3 + (run - 5)
                    run = 1
                }
            }
            if (run >= 5) score += 3 + (run - 5)
        }
        for (c in 0 until n) {
            var run = 1
            for (r in 1 until n) {
                if (grid[r][c] == grid[r - 1][c]) run++ else {
                    if (run >= 5) score += 3 + (run - 5)
                    run = 1
                }
            }
            if (run >= 5) score += 3 + (run - 5)
        }
        // N2: 2x2 same-color blocks.
        for (r in 0 until n - 1) for (c in 0 until n - 1) {
            val v = grid[r][c]
            if (grid[r][c + 1] == v && grid[r + 1][c] == v && grid[r + 1][c + 1] == v) score += 3
        }
        // N3: finder-like 1:1:3:1:1 patterns with 4 light modules on either side.
        fun isFinderLike(get: (Int) -> Boolean): Int {
            var count = 0
            for (i in 0..n - 11) {
                val p1 = get(i) && !get(i + 1) && get(i + 2) && get(i + 3) && get(i + 4) && !get(i + 5) && get(i + 6) &&
                    !get(i + 7) && !get(i + 8) && !get(i + 9) && !get(i + 10)
                val p2 = !get(i) && !get(i + 1) && !get(i + 2) && !get(i + 3) &&
                    get(i + 4) && !get(i + 5) && get(i + 6) && get(i + 7) && get(i + 8) && !get(i + 9) && get(i + 10)
                if (p1 || p2) count += 40
            }
            return count
        }
        for (r in 0 until n) score += isFinderLike { grid[r][it] }
        for (c in 0 until n) score += isFinderLike { grid[it][c] }
        // N4: dark module balance.
        var dark = 0
        for (r in 0 until n) for (c in 0 until n) if (grid[r][c]) dark++
        val pct = dark * 100 / (n * n)
        val prev5 = (pct / 5) * 5
        val next5 = prev5 + 5
        score += minOf(kotlin.math.abs(prev5 - 50), kotlin.math.abs(next5 - 50)) * 2
        return score
    }
}

// ─────────────────────────────── Devices artwork ───────────────────────────────

/** Chrono on a Mac, an iPad, an iPhone and a Watch. Real devices keep their round corners in the Pixel skin. */
@Composable
private fun DeviceLineup(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.dp_download_lineup_a11y)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(206.dp)
            .semantics {
                contentDescription = label
                role = Role.Image
            },
        contentAlignment = Alignment.Center,
    ) {
        val scale = (maxWidth / 361.dp).coerceAtMost(1f)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .requiredSize(361.dp, 206.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                LaptopArt(
                    width = 278.dp,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp),
                )
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    PadArt()
                    Spacer(Modifier.weight(1f))
                    PhoneArt(Modifier.padding(end = 6.dp))
                    WatchArt(width = 44.dp)
                }
            }
        }
    }
}

private object DeviceArt {
    val bezel = Color(0xFF1B1B1D)
    /** Hairline that keeps the dark frames visible on a black page. */
    fun edge(isDark: Boolean) = if (isDark) Color.White.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.35f)
    fun metal(isDark: Boolean) = if (isDark) Color(0.48f, 0.48f, 0.48f) else Color(0.80f, 0.80f, 0.80f)
    fun metalShade(isDark: Boolean) = if (isDark) Color(0.35f, 0.35f, 0.35f) else Color(0.68f, 0.68f, 0.68f)
    fun band(isDark: Boolean) = if (isDark) Color(0.29f, 0.29f, 0.29f) else Color(0.23f, 0.23f, 0.23f)

    @Composable
    fun Screen(resId: Int, width: Dp, height: Dp, modifier: Modifier = Modifier) {
        Image(
            painter = painterResource(resId),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = modifier.size(width, height),
        )
    }

    /** A screenshot in an even dark frame. */
    @Composable
    fun Slab(resId: Int, screenW: Dp, screenH: Dp, bezelWidth: Dp, radius: Dp, modifier: Modifier = Modifier) {
        val isDark = GlasmioTheme.colors.isDark
        val outer = ContinuousRoundedRectangle(radius)
        val inner = ContinuousRoundedRectangle(radius - bezelWidth)
        Box(
            modifier = modifier
                .background(bezel, outer)
                .border(0.7.dp, edge(isDark), outer)
                .padding(bezelWidth),
        ) {
            Screen(resId, screenW, screenH, Modifier.clip(inner))
        }
    }
}

@Composable
private fun LaptopArt(width: Dp, modifier: Modifier = Modifier) {
    val isDark = GlasmioTheme.colors.isDark
    val u = width / 270f
    val lidShape = ContinuousRoundedRectangle(topStart = 10.dp * u.value, topEnd = 10.dp * u.value)
    val screenShape = ContinuousRoundedRectangle(topStart = 5.dp * u.value, topEnd = 5.dp * u.value)
    val baseShape = ContinuousRoundedRectangle(bottomStart = 8.dp * u.value, bottomEnd = 8.dp * u.value)
    val notchShape = ContinuousRoundedRectangle(bottomStart = 3.dp * u.value, bottomEnd = 3.dp * u.value)
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .background(DeviceArt.bezel, lidShape)
                .border(0.7.dp, DeviceArt.edge(isDark), lidShape)
                .padding(5.dp * u.value),
        ) {
            DeviceArt.Screen(
                resId = R.drawable.download_mac,
                width = 216.dp * u.value,
                height = 135.dp * u.value,
                modifier = Modifier.clip(screenShape),
            )
        }
        Box(
            modifier = Modifier
                .size(width, 9.dp * u.value)
                .background(DeviceArt.metal(isDark), baseShape),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp * u.value, 3.dp * u.value)
                    .background(DeviceArt.metalShade(isDark), notchShape),
            )
        }
    }
}

@Composable
private fun PadArt(modifier: Modifier = Modifier) {
    DeviceArt.Slab(
        resId = R.drawable.download_pad,
        screenW = 112.dp,
        screenH = 84.dp,
        bezelWidth = 5.dp,
        radius = 10.dp,
        modifier = modifier,
    )
}

@Composable
private fun PhoneArt(modifier: Modifier = Modifier) {
    DeviceArt.Slab(
        resId = R.drawable.download_phone,
        screenW = 49.dp,
        screenH = 106.dp,
        bezelWidth = 2.5.dp,
        radius = 11.dp,
        modifier = modifier,
    )
}

@Composable
private fun WatchArt(width: Dp, modifier: Modifier = Modifier) {
    val isDark = GlasmioTheme.colors.isDark
    val u = width / 44f
    val caseShape = ContinuousRoundedRectangle(13.dp * u.value)
    val screenShape = ContinuousRoundedRectangle(10.dp * u.value)
    val bandShape = ContinuousRoundedRectangle(7.dp * u.value)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 7.dp * u.value)
                .background(DeviceArt.band(isDark), bandShape),
        )
        Box(modifier = Modifier.padding(vertical = 13.dp * u.value)) {
            Box(
                modifier = Modifier
                    .background(Color.Black, caseShape)
                    .border(1.2.dp * u.value, DeviceArt.metalShade(isDark), caseShape)
                    .padding(3.dp * u.value),
            ) {
                DeviceArt.Screen(
                    resId = R.drawable.download_watch,
                    width = 38.dp * u.value,
                    height = 45.dp * u.value,
                    modifier = Modifier.clip(screenShape),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp * u.value, y = 13.dp * u.value)
                    .size(2.5.dp * u.value, 9.dp * u.value)
                    .background(DeviceArt.metalShade(isDark), CircleShape),
            )
        }
    }
}
