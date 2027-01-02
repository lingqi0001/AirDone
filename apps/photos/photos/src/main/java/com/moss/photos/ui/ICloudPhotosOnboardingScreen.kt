package com.moss.photos.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moss.photos.AppLanguage
import com.moss.photos.LocalAppLanguageController
import com.moss.photos.data.PhotosUiState
import com.moss.photos.theme.PhotosPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator

internal object ICloudPhotosOnboardingPrefs {
    private const val PREFS = "icloud_photos_onboarding_prefs"
    private const val KEY_SEEN = "onboarding_seen_v1"

    fun shouldShow(context: Context, alreadySignedIn: Boolean): Boolean {
        if (alreadySignedIn) return false
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return !p.getBoolean(KEY_SEEN, false)
    }

    fun markSeen(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SEEN, true).apply()
    }
}

private enum class PhotosOnboardingStep { Ask, Contents, Connect, Done }

/**
 * Skykeep first-run onboarding flow matching sibling apps (`Notes` & `Calendar`) 1:1:
 * - Top-right language switcher (`OnboardingLanguageButton`)
 * - Single-line auto-fitted bold titles
 * - Authentic `AppleICloudIcon`
 * - Terracotta (`#D07252`) primary buttons with cream (`#F5F1E3`) text
 * - Red-bordered SRP security notice card
 */
@Composable
fun ICloudPhotosOnboardingScreen(
    uiState: PhotosUiState,
    onRequestLocalPermission: () -> Unit,
    onSyncNow: () -> Unit,
    onSessionChanged: () -> Unit,
    onFinish: () -> Unit,
) {
    val bg = GlasmioTheme.colors.groupedBackground
    GlasmioBackdropProvider(rememberCanvasBackdrop(bg)) {
        PhotosOnboardingContent(
            uiState = uiState,
            onRequestLocalPermission = onRequestLocalPermission,
            onSyncNow = onSyncNow,
            onSessionChanged = onSessionChanged,
            onFinish = onFinish,
        )
    }
}

@Composable
private fun PhotosOnboardingContent(
    uiState: PhotosUiState,
    onRequestLocalPermission: () -> Unit,
    onSyncNow: () -> Unit,
    onSessionChanged: () -> Unit,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    var step by remember { mutableStateOf(PhotosOnboardingStep.Ask) }
    var showSignInSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.hasICloudSession, showSignInSheet) {
        if (uiState.hasICloudSession && !showSignInSheet && step == PhotosOnboardingStep.Connect) {
            step = PhotosOnboardingStep.Done
        }
    }

    BackHandler {
        when (step) {
            PhotosOnboardingStep.Ask -> {
                ICloudPhotosOnboardingPrefs.markSeen(context)
                onFinish()
            }
            PhotosOnboardingStep.Contents -> step = PhotosOnboardingStep.Ask
            PhotosOnboardingStep.Connect -> step = PhotosOnboardingStep.Contents
            PhotosOnboardingStep.Done -> {
                ICloudPhotosOnboardingPrefs.markSeen(context)
                onFinish()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.groupedBackground),
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 4 } + fadeOut())
            },
            label = "icloudPhotosOnboardingStep",
        ) { current ->
            when (current) {
                PhotosOnboardingStep.Ask -> OnboardingPageShell(
                    title = "连接 iCloud 照片",
                    subtitle = "由 Skykeep Rust 引擎驱动，同时管理 iCloud 云端照片与本机相册。",
                    buttons = {
                        PhotosTerracottaButton(
                            text = "继续",
                            onClick = { step = PhotosOnboardingStep.Contents },
                        )
                        OnboardingSecondaryTextButton("暂时跳过，先用本机相册") {
                            ICloudPhotosOnboardingPrefs.markSeen(context)
                            onFinish()
                        }
                    },
                ) {
                    OnboardingCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            AppleICloudIcon(size = 40.dp, cornerRadius = 11.dp)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "Apple iCloud 照片",
                                    style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.content,
                                )
                                Text(
                                    text = "本地 SQLite 索引与 45 分钟直链缓存，按需拉取缩略图、原图、实况与视频",
                                    style = IosTypography.footnote,
                                    color = colors.secondaryContent,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .glasmioGroupedListSeparator(
                                    colors.secondaryContent.copy(alpha = 0.14f),
                                    visible = true,
                                    horizontalInset = 54.dp,
                                )
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(colors.content.copy(alpha = if (colors.isDark) 0.14f else 0.08f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon("iphone", null, tint = colors.content, size = 20.dp)
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "本机相册与双源上传",
                                    style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.content,
                                )
                                Text(
                                    text = "支持直接导入本机照片，上传时自由选择保存到 iCloud 或本机",
                                    style = IosTypography.footnote,
                                    color = colors.secondaryContent,
                                )
                            }
                        }
                    }

                    // Red-bordered SRP security notice (matching Notes & Calendar)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(2.dp, PhotosPalette.DestructiveRed, RoundedCornerShape(18.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SfIcon("lock.shield", null, tint = PhotosPalette.DestructiveRed, size = 20.dp)
                        Text(
                            text = "Apple ID 密码仅通过 SRP 协议直接发送给 Apple 服务器进行认证，绝不会上传至任何第三方服务器；会话凭据保存在 Android Keystore 加密存储中。",
                            style = IosTypography.footnote,
                            color = colors.content,
                        )
                    }
                }

                PhotosOnboardingStep.Contents -> OnboardingPageShell(
                    title = "同步内容说明",
                    subtitle = null,
                    buttons = {
                        PhotosTerracottaButton(
                            text = "知道了",
                            onClick = { step = PhotosOnboardingStep.Connect },
                        )
                    },
                ) {
                    OnboardingGroup(
                        title = "完整支持",
                        symbol = "checkmark",
                        items = listOf(
                            "双向增量同步 iCloud 照片与视频元数据到 Rust SQLite",
                            "支持收藏、隐藏、最近删除与彻底删除状态同步",
                            "已隐藏与最近删除受指纹 / 锁屏密码或独立密码保护",
                            "按需缓存缩略图、高清图、实况与视频流，节省本机空间",
                        ),
                    )
                    OnboardingGroup(
                        title = "注意事项",
                        symbol = "info.circle",
                        items = listOf(
                            "如果 Apple 账号开启了“高级数据保护 (ADP)”，请在设置中允许通过网页访问 iCloud 数据。",
                            "未登录 iCloud 时也可完全离线浏览与导入本机相册，后续随时可在「精选集」右上角设置中登录。",
                        ),
                    )
                }

                PhotosOnboardingStep.Connect -> OnboardingPageShell(
                    title = "连接你的图库",
                    subtitle = "可以同时授权本机相册与登录 iCloud，打造统一图库。",
                    buttons = {
                        PhotosTerracottaButton(
                            text = "登录 iCloud 账号",
                            onClick = { showSignInSheet = true },
                        )
                        OnboardingSecondaryTextButton(
                            text = if (uiState.hasLocalPermission) "管理本机相册权限（已授权）" else "授权读取本机相册",
                            tint = if (uiState.hasLocalPermission) colors.secondaryContent else PhotosPalette.Terracotta,
                            onClick = onRequestLocalPermission,
                        )
                        OnboardingSecondaryTextButton("稍后在设置中配置") {
                            ICloudPhotosOnboardingPrefs.markSeen(context)
                            onFinish()
                        }
                    },
                ) {
                    OnboardingCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SfIcon("lock.shield", null, tint = PhotosPalette.Terracotta, size = 22.dp)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "支持 Apple 双重认证",
                                    style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.content,
                                )
                                Text(
                                    text = "支持受信任设备 6 位验证码与多手机号短信验证码验证。",
                                    style = IosTypography.footnote,
                                    color = colors.secondaryContent,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .glasmioGroupedListSeparator(
                                    colors.secondaryContent.copy(alpha = 0.14f),
                                    visible = true,
                                    horizontalInset = 34.dp,
                                )
                                .clickable(onClick = onRequestLocalPermission)
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SfIcon(
                                if (uiState.hasLocalPermission) "checkmark.circle.fill" else "iphone",
                                null,
                                tint = if (uiState.hasLocalPermission) PhotosPalette.Terracotta else colors.secondaryContent,
                                size = 22.dp,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "本机相册权限",
                                    style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.content,
                                )
                                Text(
                                    text = if (uiState.hasLocalPermission) "已授权，点击可前往系统设置管理或取消" else "点击授权读取本机照片与相簿",
                                    style = IosTypography.footnote,
                                    color = colors.secondaryContent,
                                )
                            }
                        }
                    }
                }

                PhotosOnboardingStep.Done -> {
                    val connected = uiState.hasICloudSession
                    OnboardingPageShell(
                        title = if (connected) "iCloud 已连接" else "准备就绪",
                        subtitle = if (connected) "Rust 同步引擎正在后台拉取你的照片图库索引。" else null,
                        header = {
                            if (connected) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(PhotosPalette.Terracotta),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SfIcon(
                                        "checkmark",
                                        null,
                                        tint = PhotosPalette.TerracottaOnPrimary,
                                        size = 30.dp,
                                    )
                                }
                            } else {
                                AppleICloudIcon(size = 68.dp, cornerRadius = 18.dp)
                            }
                        },
                        buttons = {
                            PhotosTerracottaButton(
                                text = "开始使用",
                                onClick = {
                                    ICloudPhotosOnboardingPrefs.markSeen(context)
                                    onFinish()
                                },
                            )
                        },
                    ) {
                        OnboardingCard {
                            if (connected) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    AppleICloudIcon(size = 26.dp, cornerRadius = 7.dp)
                                    Text(
                                        text = uiState.appleId ?: "已连接 iCloud",
                                        style = IosTypography.body.copy(fontWeight = FontWeight.Medium),
                                        color = colors.content,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .glasmioGroupedListSeparator(
                                        colors.secondaryContent.copy(alpha = 0.14f),
                                        visible = connected,
                                        horizontalInset = 38.dp,
                                    )
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                SfIcon("iphone", null, tint = colors.content, size = 22.dp)
                                Text(
                                    text = if (uiState.hasLocalPermission) "本机相册已授权读取" else "本机相册尚未授权，可在设置中开启",
                                    style = IosTypography.body,
                                    color = colors.content,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    ICloudAccountSheet(
        visible = showSignInSheet,
        uiState = uiState,
        onRequestLocalPermission = onRequestLocalPermission,
        onSyncNow = onSyncNow,
        onSessionChanged = onSessionChanged,
        onReopenOnboarding = null,
        onDismiss = {
            showSignInSheet = false
            if (uiState.hasICloudSession) {
                step = PhotosOnboardingStep.Done
            }
        },
    )
}

@Composable
private fun OnboardingPageShell(
    title: String,
    subtitle: String?,
    header: @Composable () -> Unit = {},
    buttons: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = 24.dp)
                .padding(top = topInset + 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd,
            ) {
                PhotosOnboardingLanguageButton(foreground = colors.content)
            }
            header()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleLineOnboardingTitle(
                    text = title,
                    color = colors.content,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = IosTypography.body,
                        color = colors.secondaryContent,
                    )
                }
            }
            content()
        }
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 10.dp, bottom = bottomInset + 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            buttons()
        }
    }
}

@Composable
private fun SingleLineOnboardingTitle(
    text: String,
    color: Color,
) {
    val textMeasurer = rememberTextMeasurer()
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth
        val fittedSizeSp = remember(text, maxWidthPx) {
            if (maxWidthPx <= 0) {
                32f
            } else {
                var low = 12f
                var high = 32f
                var best = low
                while (high - low > 0.25f) {
                    val mid = (low + high) / 2f
                    val measured = textMeasurer.measure(
                        text = AnnotatedString(text),
                        style = TextStyle(fontSize = mid.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        softWrap = false,
                    )
                    if (measured.size.width <= maxWidthPx && !measured.hasVisualOverflow) {
                        best = mid
                        low = mid
                    } else {
                        high = mid
                    }
                }
                best
            }
        }
        Text(
            text = text,
            fontSize = fittedSizeSp.sp,
            lineHeight = (fittedSizeSp * 1.18f).sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun OnboardingCard(content: @Composable () -> Unit) {
    val colors = GlasmioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(colors.elevatedBackground)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        content()
    }
}

@Composable
private fun OnboardingGroup(title: String, symbol: String, items: List<String>) {
    val colors = GlasmioTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = IosTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
            color = colors.secondaryContent,
            modifier = Modifier.padding(start = 4.dp),
        )
        OnboardingCard {
            items.forEachIndexed { idx, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glasmioGroupedListSeparator(
                            colors.secondaryContent.copy(alpha = 0.14f),
                            visible = idx > 0,
                            horizontalInset = 34.dp,
                        )
                        .padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SfIcon(
                        symbol,
                        null,
                        tint = if (symbol == "checkmark") PhotosPalette.Terracotta else colors.secondaryContent,
                        size = 16.dp,
                    )
                    Text(text = item, style = IosTypography.subheadline, color = colors.content)
                }
            }
        }
    }
}

@Composable
internal fun PhotosTerracottaButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val base = LocalGlassColors.current
    CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = PhotosPalette.Terracotta)) {
        GlasmioButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.fillMaxWidth(),
            size = GlasmioButtonSize.Large,
            emphasis = GlassEmphasis.Prominent,
        ) {
            Text(
                text = text,
                color = PhotosPalette.TerracottaOnPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun OnboardingSecondaryTextButton(
    text: String,
    tint: Color = GlasmioTheme.colors.secondaryContent,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = IosTypography.body.copy(fontWeight = FontWeight.Medium),
            color = tint,
        )
    }
}

@Composable
private fun PhotosOnboardingLanguageButton(foreground: Color) {
    val context = LocalContext.current
    val controller = LocalAppLanguageController.current
    val localeEntries = remember(context) { AppLanguage.entries(context) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Outlined.Translate,
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(4.dp))
        GlasmioPopUpButton(
            selected = controller.current,
            items = localeEntries,
            onSelected = { controller.setLanguage(it) },
            label = { lang ->
                if (lang.isSystem) "跟随系统"
                else AppLanguage.displayName(context, lang)
            },
            tint = foreground,
        )
    }
}
