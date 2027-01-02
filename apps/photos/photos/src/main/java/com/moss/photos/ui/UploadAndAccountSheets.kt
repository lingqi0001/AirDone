package com.moss.photos.ui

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moss.photos.data.PhotoImageLoader
import com.moss.photos.data.PhotoSource
import com.moss.photos.data.PhotosUiState
import com.moss.photos.data.UploadDestination
import com.moss.photos.sync.PhotosEngine
import com.moss.photos.theme.PhotosPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioAlertFieldGroup
import io.github.neoruaa.glasmio.ui.GlasmioAlertTextField
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.quince_mobile.CodeOptions
import uniffi.quince_mobile.SignIn

@Composable
private fun TerracottaActionButton(
    text: String,
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    val base = LocalGlassColors.current
    val disabledText = GlasmioTheme.colors.content
    CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = PhotosPalette.Terracotta)) {
        GlasmioButton(
            onClick = { if (!busy) onClick() },
            enabled = enabled || busy,
            size = GlasmioButtonSize.Large,
            emphasis = GlassEmphasis.Prominent,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (busy) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        Modifier.size(18.dp),
                        color = PhotosPalette.TerracottaOnPrimary,
                        strokeWidth = 2.dp,
                    )
                    Text(text, color = PhotosPalette.TerracottaOnPrimary, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text(
                    text = text,
                    color = if (enabled) PhotosPalette.TerracottaOnPrimary else disabledText,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Upload / Import Source Picker Sheet matching sibling apps with AppleICloudIcon & Terracotta CTAs.
 */
@Composable
fun UploadSourceSheet(
    visible: Boolean,
    initialDestination: UploadDestination,
    hasICloudSession: Boolean,
    appleId: String?,
    onSelectAndLaunchPicker: (UploadDestination, rememberDefault: Boolean) -> Unit,
    onOpenAccountSheet: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    var selected by remember(initialDestination, visible) { mutableStateOf(initialDestination) }
    var rememberChoice by remember { mutableStateOf(true) }

    GlasmioBottomSheet(
        visible = visible,
        sheetState = sheetState,
        onDismissRequest = onDismiss,
        fitContent = true,
        showGrabber = true,
        title = "选择上传 / 导入源",
        topBar = {
            GlasmioSheetTopToolbar(
                title = "选择上传 / 导入源",
                navigation = {
                    GlasmioSheetToolbarButton(onClick = onDismiss) {
                        SfIcon("xmark", "关闭")
                    }
                },
            )
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = sheetPadding.calculateTopPadding() + 8.dp,
                    bottom = sheetPadding.calculateBottomPadding() + 20.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GlasmioSectionTitle("保存目标图库")
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "iCloud 照片",
                    subtitle = if (hasICloudSession) {
                        "通过 Rust 引擎上传至 ${appleId ?: "你的 Apple ID"}"
                    } else {
                        "尚未登录 Apple ID，点击先登录 iCloud"
                    },
                    leading = { AppleICloudIcon(size = 32.dp, cornerRadius = 8.dp) },
                    showTopSeparator = false,
                    onClick = { selected = UploadDestination.ICLOUD },
                    trailing = {
                        SfIcon(
                            systemName = if (selected == UploadDestination.ICLOUD) "checkmark.circle.fill" else "circle",
                            contentDescription = null,
                            size = 22.dp,
                            tint = if (selected == UploadDestination.ICLOUD) PhotosPalette.Terracotta else colors.secondaryContent,
                        )
                    },
                )
                GlasmioListRow(
                    title = "本机照片",
                    subtitle = "直接导入到本机相册 (Pictures/Photos)，离线可用",
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.content.copy(alpha = if (colors.isDark) 0.14f else 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            SfIcon("iphone", null, size = 18.dp, tint = colors.content)
                        }
                    },
                    onClick = { selected = UploadDestination.LOCAL },
                    trailing = {
                        SfIcon(
                            systemName = if (selected == UploadDestination.LOCAL) "checkmark.circle.fill" else "circle",
                            contentDescription = null,
                            size = 22.dp,
                            tint = if (selected == UploadDestination.LOCAL) PhotosPalette.Terracotta else colors.secondaryContent,
                        )
                    },
                )
            }

            GlasmioGroupedList {
                GlasmioListRow(
                    title = "记住为默认上传源",
                    subtitle = "下次点击上传时默认选中此目标",
                    showTopSeparator = false,
                    trailing = {
                        GlasmioSwitch(
                            checked = rememberChoice,
                            onCheckedChange = { rememberChoice = it },
                        )
                    },
                )
            }

            GlasmioGroupedTableFooter("选择后将打开系统相册选择器，最多支持一次选取 50 张照片或视频。")

            if (selected == UploadDestination.ICLOUD && !hasICloudSession) {
                TerracottaActionButton(
                    text = "先登录 iCloud 账号",
                    onClick = {
                        onDismiss()
                        onOpenAccountSheet()
                    },
                )
            } else {
                TerracottaActionButton(
                    text = if (selected == UploadDestination.ICLOUD) "选择照片并上传到 iCloud" else "选择照片并导入本机相册",
                    onClick = { onSelectAndLaunchPicker(selected, rememberChoice) },
                )
            }
        }
    }
}

private enum class PhotosAuthStep { Credentials, TwoFactor, SignedIn }

/**
 * Skykeep iCloud Photos Account Sheet matching sibling apps (`Notes/ICloudAccountSheet.kt`):
 * - Authentic `AppleICloudIcon`
 * - Terracotta (`#D07252`) CTA buttons with cream (`#F5F1E3`) text
 * - Clear live sync/download/prefetch/error telemetry in SignedIn card
 * - Full 2FA support including SMS phones AND resend-to-devices with 60s cooldown
 */
@Composable
fun ICloudAccountSheet(
    visible: Boolean,
    uiState: PhotosUiState,
    onRequestLocalPermission: () -> Unit,
    onSyncNow: () -> Unit,
    onSessionChanged: () -> Unit,
    onReopenOnboarding: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val scroll = rememberScrollState()

    val activeDownloads by PhotoImageLoader.activeCloudDownloads.collectAsState()
    val failedDownloads by PhotoImageLoader.failedCloudDownloads.collectAsState()
    val prefetchInFlight by PhotoImageLoader.prefetchInFlight.collectAsState()
    val lastCloudError by PhotoImageLoader.lastCloudError.collectAsState()

    var step by remember(uiState.hasICloudSession) {
        mutableStateOf(if (uiState.hasICloudSession) PhotosAuthStep.SignedIn else PhotosAuthStep.Credentials)
    }
    var appleId by remember { mutableStateOf(uiState.appleId ?: "") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var twoFactorCode by remember { mutableStateOf("") }
    var codeOptions by remember { mutableStateOf<CodeOptions?>(null) }
    var selectedPhoneId by remember { mutableStateOf<ULong?>(null) }
    var sendingSmsPhoneId by remember { mutableStateOf<ULong?>(null) }
    var resendingDevice by remember { mutableStateOf(false) }
    var smsSentLabel by remember { mutableStateOf<String?>(null) }
    var resendCooldown by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(visible) {
        if (!visible) {
            password = ""
            showPassword = false
            twoFactorCode = ""
            selectedPhoneId = null
            sendingSmsPhoneId = null
            resendingDevice = false
            smsSentLabel = null
            resendCooldown = 0
            busy = false
            errorText = null
        } else {
            step = if (uiState.hasICloudSession) PhotosAuthStep.SignedIn else PhotosAuthStep.Credentials
            if (appleId.isBlank() && !uiState.appleId.isNullOrBlank()) {
                appleId = uiState.appleId
            }
        }
    }

    LaunchedEffect(resendCooldown) {
        if (resendCooldown > 0) {
            delay(1000)
            resendCooldown -= 1
        }
    }

    val blurProgress = (scroll.value / 48f).coerceIn(0f, 1f)
    val title = "iCloud 照片"

    GlasmioBottomSheet(
        visible = visible,
        sheetState = sheetState,
        onDismissRequest = { if (!busy) onDismiss() },
        onDismissAttempt = if (busy) ({}) else null,
        dismissOnBackPress = !busy,
        dismissOnClickOutside = !busy,
        showGrabber = false,
        title = title,
        topBarBlurProgress = blurProgress,
        topBar = {
            GlasmioSheetTopToolbar(
                title = title,
                navigation = {
                    GlasmioSheetToolbarButton(onClick = onDismiss, enabled = !busy) {
                        SfIcon("xmark", "关闭")
                    }
                },
                actions = {
                    if (step == PhotosAuthStep.SignedIn) {
                        val base = LocalGlassColors.current
                        CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = PhotosPalette.Terracotta)) {
                            GlasmioIconButton(
                                onClick = onDismiss,
                                enabled = !busy,
                                size = 38.dp,
                                style = GlassSurfaceStyle.Navigation,
                                emphasis = GlassEmphasis.Prominent,
                            ) {
                                SfIcon("checkmark", "完成", size = 18.dp, tint = PhotosPalette.TerracottaOnPrimary)
                            }
                        }
                    }
                },
            )
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = sheetPadding.calculateTopPadding() + 8.dp,
                    bottom = sheetPadding.calculateBottomPadding() + 28.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (step != PhotosAuthStep.SignedIn) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    listOf(PhotosAuthStep.Credentials, PhotosAuthStep.TwoFactor).forEach { entry ->
                        Box(
                            Modifier
                                .size(width = if (entry == step) 22.dp else 7.dp, height = 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (entry == step) PhotosPalette.Terracotta
                                    else colors.secondaryContent.copy(alpha = 0.25f),
                                ),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 4 } + fadeOut())
                },
                label = "icloudPhotosAuthStep",
            ) { currentStep ->
                when (currentStep) {
                    PhotosAuthStep.SignedIn -> {
                        val cloudCount = remember(uiState.allAssets) { uiState.allAssets.count { it.source == PhotoSource.ICLOUD } }
                        val localCount = remember(uiState.allAssets) { uiState.allAssets.count { it.source == PhotoSource.LOCAL } }
                        val isBusySync = uiState.isSyncing || activeDownloads > 0 || prefetchInFlight

                        val statusSummary = when {
                            uiState.isSyncing -> uiState.syncStatusText ?: "正在同步 iCloud 图库索引…"
                            activeDownloads > 0 -> "正在从 iCloud 下载照片/视频（当前并发 $activeDownloads 项）…"
                            prefetchInFlight -> "正在批量请求 iCloud 下载直链…"
                            !lastCloudError.isNullOrBlank() -> "下载异常：$lastCloudError"
                            failedDownloads > 0 -> "有 $failedDownloads 个云端项目下载失败，可点击重试"
                            !uiState.syncStatusText.isNullOrBlank() -> uiState.syncStatusText
                            else -> "已同步 $cloudCount 张云端照片 · ${uiState.albums.size} 个相簿 · $localCount 个本机项目"
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            // Summary card matching Notes/ICloudAccountSheet.kt
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(colors.elevatedBackground)
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    AppleICloudIcon(size = 42.dp, cornerRadius = 11.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "已连接 Apple 账号",
                                            style = IosTypography.footnote,
                                            color = colors.secondaryContent,
                                        )
                                        Text(
                                            text = uiState.appleId ?: "iCloud",
                                            style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.content,
                                        )
                                    }
                                    if (isBusySync) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = PhotosPalette.Terracotta,
                                        )
                                    }
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                                Text(
                                    text = statusSummary,
                                    style = IosTypography.subheadline,
                                    color = if (!lastCloudError.isNullOrBlank() || failedDownloads > 0) {
                                        PhotosPalette.DestructiveRed
                                    } else {
                                        colors.secondaryContent
                                    },
                                )
                                Text(
                                    text = if (PrivateVaultPrefs.isLockEnabled(context)) {
                                        "已隐藏与最近删除受隐私锁保护"
                                    } else {
                                        "已隐藏：${uiState.hiddenAssets.size} · 最近删除：${uiState.deletedAssets.size}"
                                    },
                                    style = IosTypography.caption,
                                    color = colors.tertiaryContent,
                                )
                            }

                            TerracottaActionButton(
                                text = when {
                                    uiState.isSyncing -> "正在同步 iCloud…"
                                    failedDownloads > 0 -> "立即同步并重试下载"
                                    else -> "立即同步 iCloud 照片"
                                },
                                enabled = !uiState.isSyncing,
                                busy = uiState.isSyncing,
                                onClick = {
                                    PhotoImageLoader.resetErrorCount()
                                    onSyncNow()
                                },
                            )

                            GlasmioGroupedList {
                                GlasmioListRow(
                                    title = "本机相册权限",
                                    subtitle = if (uiState.hasLocalPermission) "已授权读取本机照片，点击管理或取消" else "未授权，点击申请或前往系统设置",
                                    systemName = "iphone",
                                    iconTint = colors.content,
                                    showTopSeparator = false,
                                    showDisclosure = true,
                                    onClick = onRequestLocalPermission,
                                    trailing = {
                                        Text(
                                            text = if (uiState.hasLocalPermission) "已授权" else "未授权",
                                            style = IosTypography.subheadline,
                                            color = if (uiState.hasLocalPermission) PhotosPalette.Terracotta else colors.secondaryContent,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    },
                                )
                                if (onReopenOnboarding != null) {
                                    GlasmioListRow(
                                        title = "查看首次配置引导",
                                        systemName = "sparkles",
                                        iconTint = colors.content,
                                        showDisclosure = true,
                                        onClick = {
                                            onDismiss()
                                            onReopenOnboarding()
                                        },
                                    )
                                }
                            }

                            if (uiState.syncStatusText?.contains("批准") == true) {
                                GlasmioButton(
                                    onClick = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                runCatching { PhotosEngine.dataAccessFollow(context) }
                                            }
                                            onSyncNow()
                                        }
                                    },
                                    style = GlassSurfaceStyle.Navigation,
                                    size = GlasmioButtonSize.Large,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("检查高级数据保护批准状态", color = PhotosPalette.Terracotta, fontWeight = FontWeight.Medium)
                                }
                            }

                            GlasmioButton(
                                onClick = onDismiss,
                                style = GlassSurfaceStyle.Navigation,
                                size = GlasmioButtonSize.Large,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("返回图库", color = colors.content, fontWeight = FontWeight.Medium)
                            }

                            GlasmioButton(
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            PhotosEngine.forgetAccount(context)
                                            PhotosEngine.signOut(context)
                                        }
                                        onSessionChanged()
                                        step = PhotosAuthStep.Credentials
                                    }
                                },
                                size = GlasmioButtonSize.Large,
                                style = GlassSurfaceStyle.Navigation,
                                destructive = true,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("退出 iCloud 登录", color = PhotosPalette.DestructiveRed, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    PhotosAuthStep.Credentials -> Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AppleICloudIcon(size = 64.dp, cornerRadius = 18.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "登录 iCloud 照片",
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.content,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "登录后自动通过 Rust 引擎增量同步你的 iCloud 照片、实况与视频。",
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(18.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(2.dp, PhotosPalette.DestructiveRed, RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SfIcon("lock.shield", null, tint = PhotosPalette.DestructiveRed, size = 20.dp)
                            Text(
                                text = "密码仅通过 Apple SRP 协议直连官方认证服务器，不经由任何第三方中转；会话安全保存在本机 Android Keystore 中。",
                                style = IosTypography.footnote,
                                color = colors.content,
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        GlasmioGroupedList {
                            GlasmioTextField(
                                value = appleId,
                                onValueChange = { appleId = it; errorText = null },
                                placeholder = "Apple ID（邮箱或手机号）",
                                enabled = !busy,
                                showTopSeparator = false,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            )
                            GlasmioTextField(
                                value = password,
                                onValueChange = { password = it; errorText = null },
                                placeholder = "密码",
                                enabled = !busy,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailing = {
                                    Text(
                                        text = if (showPassword) "隐藏" else "显示",
                                        style = IosTypography.footnote,
                                        color = PhotosPalette.Terracotta,
                                        modifier = Modifier
                                            .clickable(enabled = !busy) { showPassword = !showPassword }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                    )
                                },
                            )
                        }

                        errorText?.let { msg ->
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = msg,
                                style = IosTypography.footnote,
                                color = PhotosPalette.DestructiveRed,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(Modifier.height(22.dp))
                        TerracottaActionButton(
                            text = if (busy) "正在登录…" else "继续",
                            enabled = appleId.isNotBlank() && password.isNotBlank(),
                            busy = busy,
                            onClick = {
                                if (appleId.isBlank() || password.isBlank()) {
                                    errorText = "请输入 Apple ID 和密码"
                                    return@TerracottaActionButton
                                }
                                busy = true
                                errorText = null
                                scope.launch {
                                    runCatching {
                                        val res = withContext(Dispatchers.IO) {
                                            PhotosEngine.signIn(context, appleId.trim(), password)
                                        }
                                        if (res == SignIn.NEEDS_CODE) {
                                            codeOptions = runCatching {
                                                withContext(Dispatchers.IO) { PhotosEngine.codeOptions(context) }
                                            }.getOrNull()
                                            twoFactorCode = ""
                                            selectedPhoneId = null
                                            smsSentLabel = null
                                            resendCooldown = 0
                                            step = PhotosAuthStep.TwoFactor
                                        } else {
                                            onSessionChanged()
                                            onSyncNow()
                                            step = PhotosAuthStep.SignedIn
                                        }
                                    }.onFailure { err ->
                                        errorText = err.message ?: "登录失败，请检查账号或网络"
                                    }
                                    busy = false
                                }
                            },
                        )

                        Spacer(Modifier.height(16.dp))
                        GlasmioGroupedList {
                            GlasmioListRow(
                                title = "本机相册权限",
                                subtitle = if (uiState.hasLocalPermission) "已授权，点击管理或取消授权" else "未授权，点击申请读取本机相册",
                                systemName = "iphone",
                                iconTint = colors.content,
                                showTopSeparator = false,
                                showDisclosure = true,
                                onClick = onRequestLocalPermission,
                                trailing = {
                                    Text(
                                        text = if (uiState.hasLocalPermission) "已授权" else "未授权",
                                        style = IosTypography.subheadline,
                                        color = if (uiState.hasLocalPermission) PhotosPalette.Terracotta else colors.secondaryContent,
                                    )
                                },
                            )
                            if (onReopenOnboarding != null) {
                                GlasmioListRow(
                                    title = "首次配置引导",
                                    systemName = "sparkles",
                                    iconTint = colors.content,
                                    showDisclosure = true,
                                    onClick = {
                                        onDismiss()
                                        onReopenOnboarding()
                                    },
                                )
                            }
                        }
                    }

                    PhotosAuthStep.TwoFactor -> Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(colors.elevatedBackground),
                            contentAlignment = Alignment.Center,
                        ) {
                            SfIcon("lock.shield", null, tint = PhotosPalette.Terracotta, size = 32.dp)
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "双重认证",
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.content,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = smsSentLabel ?: "请输入受信任 Apple 设备上显示的 6 位验证码",
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(22.dp))

                        BasicTextField(
                            value = twoFactorCode,
                            onValueChange = { raw ->
                                twoFactorCode = raw.filter { it.isDigit() }.take(6)
                                errorText = null
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            cursorBrush = SolidColor(PhotosPalette.Terracotta),
                            enabled = !busy,
                            decorationBox = {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    repeat(6) { idx ->
                                        val ch = twoFactorCode.getOrNull(idx)?.toString() ?: ""
                                        val focused = idx == twoFactorCode.length.coerceAtMost(5)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(58.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(colors.elevatedBackground)
                                                .border(
                                                    width = if (focused) 2.dp else 1.dp,
                                                    color = if (focused) PhotosPalette.Terracotta else colors.secondaryContent.copy(alpha = 0.22f),
                                                    shape = RoundedCornerShape(14.dp),
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = ch,
                                                fontSize = 24.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = FontFamily.Monospace,
                                                color = colors.content,
                                            )
                                        }
                                    }
                                }
                            },
                        )

                        val phones = codeOptions?.phones.orEmpty()
                        if (phones.isNotEmpty()) {
                            Spacer(Modifier.height(18.dp))
                            Text(
                                text = "或发送短信验证码",
                                style = IosTypography.footnote,
                                color = colors.secondaryContent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp, bottom = 8.dp),
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                phones.forEach { phone ->
                                    val isSelected = selectedPhoneId == phone.id
                                    val isSending = sendingSmsPhoneId == phone.id
                                    val canTap = !busy && sendingSmsPhoneId == null && !resendingDevice && resendCooldown == 0
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(colors.elevatedBackground)
                                            .border(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) PhotosPalette.Terracotta else colors.secondaryContent.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(16.dp),
                                            )
                                            .clickable(enabled = canTap) {
                                                errorText = null
                                                selectedPhoneId = phone.id
                                                sendingSmsPhoneId = phone.id
                                                scope.launch {
                                                    runCatching {
                                                        withContext(Dispatchers.IO) { PhotosEngine.sendSms(context, phone.id) }
                                                        smsSentLabel = "已发送短信验证码至 ${phone.maskedNumber}"
                                                        resendCooldown = 60
                                                    }.onFailure { err ->
                                                        errorText = err.message ?: "发送短信失败"
                                                    }
                                                    sendingSmsPhoneId = null
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "发送短信至 ${phone.maskedNumber}",
                                                style = IosTypography.body.copy(fontWeight = FontWeight.Medium),
                                                color = if (canTap) colors.content else colors.secondaryContent,
                                            )
                                            if (isSelected && resendCooldown > 0) {
                                                Text(
                                                    text = "${resendCooldown} 秒后可重新发送",
                                                    style = IosTypography.footnote,
                                                    color = PhotosPalette.Terracotta,
                                                )
                                            }
                                        }
                                        if (isSending) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = PhotosPalette.Terracotta,
                                            )
                                        } else if (isSelected) {
                                            SfIcon("checkmark", null, tint = PhotosPalette.Terracotta, size = 16.dp)
                                        }
                                    }
                                }
                            }
                        }

                        // Resend to trusted Apple devices (matching Notes/ICloudAccountSheet.kt)
                        Spacer(Modifier.height(10.dp))
                        val canResendDevice = !busy && !resendingDevice && sendingSmsPhoneId == null && resendCooldown == 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.elevatedBackground)
                                .border(
                                    width = 1.dp,
                                    color = colors.secondaryContent.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                .clickable(enabled = canResendDevice) {
                                    errorText = null
                                    resendingDevice = true
                                    scope.launch {
                                        runCatching {
                                            withContext(Dispatchers.IO) { PhotosEngine.resendToDevices(context) }
                                            selectedPhoneId = null
                                            smsSentLabel = "已重新向受信任的 Apple 设备发送验证码"
                                            resendCooldown = 60
                                        }.onFailure { err ->
                                            errorText = err.message ?: "重新发送失败，请稍后重试"
                                        }
                                        resendingDevice = false
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "重新发送到受信任设备",
                                    style = IosTypography.body.copy(fontWeight = FontWeight.Medium),
                                    color = if (canResendDevice) colors.content else colors.secondaryContent,
                                )
                                if (resendCooldown > 0 && selectedPhoneId == null) {
                                    Text(
                                        text = "${resendCooldown} 秒后可重新发送",
                                        style = IosTypography.footnote,
                                        color = PhotosPalette.Terracotta,
                                    )
                                }
                            }
                            if (resendingDevice) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = PhotosPalette.Terracotta,
                                )
                            } else {
                                SfIcon("arrow.clockwise", null, tint = if (canResendDevice) PhotosPalette.Terracotta else colors.secondaryContent, size = 16.dp)
                            }
                        }

                        errorText?.let { msg ->
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = msg,
                                style = IosTypography.footnote,
                                color = PhotosPalette.DestructiveRed,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(Modifier.height(22.dp))
                        TerracottaActionButton(
                            text = if (busy) "验证中…" else "验证并开始同步",
                            enabled = twoFactorCode.length == 6,
                            busy = busy,
                            onClick = {
                                if (twoFactorCode.length != 6) {
                                    errorText = "请输入完整的 6 位验证码"
                                    return@TerracottaActionButton
                                }
                                busy = true
                                errorText = null
                                scope.launch {
                                    runCatching {
                                        val phoneId = selectedPhoneId
                                        withContext(Dispatchers.IO) {
                                            if (phoneId != null) {
                                                PhotosEngine.submitSmsCode(context, phoneId, twoFactorCode)
                                            } else {
                                                PhotosEngine.submitCode(context, twoFactorCode)
                                            }
                                        }
                                        onSessionChanged()
                                        onSyncNow()
                                        step = PhotosAuthStep.SignedIn
                                    }.onFailure { err ->
                                        errorText = err.message ?: "验证码校验失败"
                                    }
                                    busy = false
                                }
                            },
                        )

                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "返回重新输入账号",
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                            modifier = Modifier.clickable(enabled = !busy) {
                                errorText = null
                                step = PhotosAuthStep.Credentials
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Authentic iOS GlasmioAlertDialog for creating a custom album.
 */
@Composable
fun CreateAlbumDialog(
    visible: Boolean,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(visible) { mutableStateOf(TextFieldValue("")) }

    GlasmioAlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = "新建相簿",
        message = "为此相簿输入一个名称。",
        buttonLayout = GlasmioAlertButtonLayout.SideBySide,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = "取消",
                role = GlasmioAlertButtonRole.Cancel,
                onClick = onDismiss,
            ),
            GlasmioAlertButtonSpec(
                label = "创建",
                role = GlasmioAlertButtonRole.Default,
                enabled = title.text.isNotBlank(),
                onClick = {
                    val name = title.text.trim()
                    if (name.isNotEmpty()) onCreate(name)
                    onDismiss()
                },
            ),
        ),
    ) {
        GlasmioAlertFieldGroup {
            GlasmioAlertTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = "相簿名称",
            )
        }
    }
}
