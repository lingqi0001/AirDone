package com.moss.calendar.ui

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.moss.calendar.R
import androidx.compose.ui.unit.sp
import com.moss.calendar.data.CalendarRepository
import com.moss.calendar.data.CalendarSyncState
import com.moss.calendar.theme.CalendarPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uniffi.quince_mobile.CodeOptions
import uniffi.quince_mobile.SignIn

private enum class CalendarAuthStep { Credentials, TwoFactor, SignedIn }

/**
 * Full Skykeep Apple Account SRP + 2FA + SMS + ADP + Sync sheet for Calendar.
 */
@Composable
fun ICloudAccountSheet(
    repository: CalendarRepository,
    visible: Boolean,
    onReopenOnboarding: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val scroll = rememberScrollState()

    var step by remember(repository.icloudSignedIn) {
        mutableStateOf(if (repository.icloudSignedIn) CalendarAuthStep.SignedIn else CalendarAuthStep.Credentials)
    }
    var appleId by remember { mutableStateOf("") }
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
    var waitingSyncDismiss by remember { mutableStateOf(false) }
    var syncBaselineAt by remember { mutableStateOf(0L) }

    LaunchedEffect(repository.lastSyncCompletedAt, repository.syncState, waitingSyncDismiss, visible) {
        if (!visible || !waitingSyncDismiss) return@LaunchedEffect
        when {
            repository.syncState == CalendarSyncState.ERROR || repository.syncState == CalendarSyncState.ADP_PAUSED -> {
                waitingSyncDismiss = false
            }
            repository.lastSyncCompletedAt > syncBaselineAt &&
                repository.syncState == CalendarSyncState.IDLE &&
                !repository.adpPaused -> {
                delay(350)
                waitingSyncDismiss = false
                onDismiss()
            }
        }
    }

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
            waitingSyncDismiss = false
        }
    }

    LaunchedEffect(resendCooldown) {
        if (resendCooldown > 0) {
            delay(1000)
            resendCooldown -= 1
        }
    }

    val blurProgress = sheetScrollBlurProgress(scroll)

    GlasmioBottomSheet(
        visible = visible,
        sheetState = sheetState,
        onDismissRequest = { if (!busy) onDismiss() },
        onDismissAttempt = if (busy) ({}) else null,
        dismissOnBackPress = !busy,
        dismissOnClickOutside = !busy,
        showGrabber = false,
        title = stringResource(R.string.settings_icloud_section),
        topBarBlurProgress = blurProgress,
        topBar = {
            GlasmioSheetTopToolbar(
                title = stringResource(R.string.settings_icloud_section),
                navigation = {
                    GlasmioSheetToolbarButton(onClick = onDismiss, enabled = !busy) {
                        SfIcon("xmark", stringResource(R.string.action_close))
                    }
                },
                actions = {
                    if (step == CalendarAuthStep.SignedIn) {
                        val base = LocalGlassColors.current
                        CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = CalendarPalette.Terracotta)) {
                            GlasmioIconButton(
                                onClick = {
                                    waitingSyncDismiss = false
                                    onDismiss()
                                },
                                enabled = !busy,
                                size = 38.dp,
                                style = GlassSurfaceStyle.Navigation,
                                emphasis = GlassEmphasis.Prominent,
                            ) {
                                SfIcon(
                                    "checkmark",
                                    stringResource(R.string.action_close),
                                    size = 18.dp,
                                    tint = CalendarPalette.TerracottaOnPrimary,
                                )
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
                .scrollEdgeContentFade(
                    progress = { blurProgress },
                    headerHeight = sheetPadding.calculateTopPadding(),
                    headerTop = 0.dp,
                    solidBackgroundColor = colors.groupedBackground,
                )
                .verticalScroll(scroll)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = sheetPadding.calculateTopPadding() + 8.dp,
                    bottom = sheetPadding.calculateBottomPadding() + 28.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (step != CalendarAuthStep.SignedIn) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    listOf(CalendarAuthStep.Credentials, CalendarAuthStep.TwoFactor).forEach { entry ->
                        Box(
                            Modifier
                                .size(width = if (entry == step) 22.dp else 7.dp, height = 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (entry == step) CalendarPalette.Terracotta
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
                label = "icloudCalendarStep",
            ) { currentStep ->
                when (currentStep) {
                    CalendarAuthStep.SignedIn -> Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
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
                                        text = stringResource(R.string.icloud_connected_account),
                                        style = IosTypography.footnote,
                                        color = colors.secondaryContent,
                                    )
                                    Text(
                                        text = repository.accountDisplayName?.let { "$it · ${repository.icloudAppleId ?: "iCloud"}" }
                                            ?: (repository.icloudAppleId ?: "iCloud"),
                                        style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.content,
                                    )
                                }
                                if (repository.syncState == CalendarSyncState.SYNCING) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = CalendarPalette.Terracotta,
                                    )
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                            val statusLabel = when (repository.syncState) {
                                CalendarSyncState.SYNCING -> "正在通过 Skykeep 同步 iCloud 数据…"
                                CalendarSyncState.ADP_PAUSED -> "高级数据保护等待受信任设备批准"
                                CalendarSyncState.ERROR -> repository.syncMessage ?: "同步失败，请稍后重试"
                                CalendarSyncState.IDLE -> if (repository.pendingChanges > 0) {
                                    "有 ${repository.pendingChanges} 项更改待同步"
                                } else {
                                    "已同步 ${repository.syncedReminderLists.size} 个提醒列表、${repository.reminders.size} 条计划的提醒事项"
                                }
                                CalendarSyncState.OFFLINE_LOCAL -> "当前为本地离线模式"
                            }
                            Text(statusLabel, style = IosTypography.subheadline, color = colors.secondaryContent)
                        }

                        CalendarICloudPrimaryButton(
                            text = stringResource(if (waitingSyncDismiss) R.string.settings_icloud_syncing else R.string.settings_icloud_sync_now),
                            enabled = repository.syncState != CalendarSyncState.SYNCING,
                            busy = repository.syncState == CalendarSyncState.SYNCING,
                        ) {
                            syncBaselineAt = repository.lastSyncCompletedAt
                            waitingSyncDismiss = true
                            repository.syncICloud()
                        }

                        if (repository.refusedChanges.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(colors.elevatedBackground)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "未发送的更改 (${repository.refusedChanges.size})",
                                    style = IosTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
                                    color = CalendarPalette.Red,
                                )
                                repository.refusedChanges.take(5).forEach { refused ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = refused.what.ifBlank { refused.service },
                                                style = IosTypography.footnote.copy(fontWeight = FontWeight.Medium),
                                                color = colors.content,
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = refused.reason,
                                                style = IosTypography.caption,
                                                color = colors.secondaryContent,
                                                maxLines = 2,
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "重试",
                                                style = IosTypography.footnote.copy(fontWeight = FontWeight.SemiBold),
                                                color = CalendarPalette.Terracotta,
                                                modifier = Modifier
                                                    .clickable { repository.resendRefusedChange(refused.id) }
                                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                            )
                                            Text(
                                                text = "丢弃",
                                                style = IosTypography.footnote,
                                                color = CalendarPalette.Red,
                                                modifier = Modifier
                                                    .clickable { repository.discardRefusedChange(refused.id) }
                                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (repository.adpPaused) {
                            GlasmioButton(
                                onClick = { repository.requestDataAccessApproval() },
                                style = GlassSurfaceStyle.Navigation,
                                size = GlasmioButtonSize.Large,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("向受信任设备请求数据访问批准", color = CalendarPalette.Terracotta, fontWeight = FontWeight.Medium)
                            }
                        }

                        if (onReopenOnboarding != null) {
                            GlasmioGroupedList {
                                GlasmioListRow(
                                    title = "查看首次配置引导",
                                    systemName = "sparkles",
                                    iconTint = colors.content,
                                    showTopSeparator = false,
                                    showDisclosure = true,
                                    onClick = {
                                        onDismiss()
                                        onReopenOnboarding()
                                    },
                                )
                            }
                        }

                        GlasmioButton(
                            onClick = {
                                repository.signOutICloud()
                                step = CalendarAuthStep.Credentials
                            },
                            style = GlassSurfaceStyle.Navigation,
                            size = GlasmioButtonSize.Large,
                            destructive = true,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.icloud_sign_out))
                        }
                    }

                    CalendarAuthStep.Credentials -> Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AppleICloudIcon(size = 64.dp, cornerRadius = 18.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.icloud_sign_in_title),
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.content,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.icloud_sign_in_desc),
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(18.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(2.dp, CalendarPalette.Red, RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SfIcon("lock.shield", null, tint = CalendarPalette.Red, size = 20.dp)
                            Text(
                                text = "采用本地 SRP 零知识认证协议直接与 Apple 服务器通信，会话凭据经 Android Keystore AES-256-GCM 加密保存，不经过任何第三方服务器。",
                                style = IosTypography.footnote,
                                color = colors.content,
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        GlasmioGroupedList {
                            GlasmioTextField(
                                value = appleId,
                                onValueChange = { appleId = it; errorText = null },
                                placeholder = stringResource(R.string.icloud_apple_id_placeholder),
                                enabled = !busy,
                                showTopSeparator = false,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            )
                            GlasmioTextField(
                                value = password,
                                onValueChange = { password = it; errorText = null },
                                placeholder = stringResource(R.string.icloud_password_placeholder),
                                enabled = !busy,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailing = {
                                    Text(
                                        text = stringResource(if (showPassword) R.string.icloud_hide else R.string.icloud_show),
                                        style = IosTypography.footnote,
                                        color = CalendarPalette.Terracotta,
                                        modifier = Modifier
                                            .clickable(enabled = !busy) { showPassword = !showPassword }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                    )
                                },
                            )
                        }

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
                                            repository.resendTwoFactorToDevices()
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
                                if (selectedPhoneId == null && resendCooldown > 0) {
                                    Text(
                                        text = "${resendCooldown} 秒后可重新发送",
                                        style = IosTypography.footnote,
                                        color = CalendarPalette.Terracotta,
                                    )
                                }
                            }
                            if (resendingDevice) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = CalendarPalette.Terracotta,
                                )
                            } else {
                                SfIcon(
                                    "arrow.clockwise",
                                    null,
                                    tint = if (canResendDevice) CalendarPalette.Terracotta else colors.secondaryContent,
                                    size = 16.dp,
                                )
                            }
                        }

                        errorText?.let { msg ->
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = msg,
                                style = IosTypography.footnote,
                                color = CalendarPalette.Red,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(Modifier.height(22.dp))
                        CalendarICloudPrimaryButton(
                            text = stringResource(R.string.action_continue),
                            enabled = appleId.isNotBlank() && password.isNotBlank(),
                            busy = busy,
                        ) {
                            if (appleId.isBlank() || password.isBlank()) {
                                errorText = "请输入 Apple 账户和密码"
                                return@CalendarICloudPrimaryButton
                            }
                            busy = true
                            errorText = null
                            scope.launch {
                                runCatching {
                                    val result = repository.signInICloud(appleId, password)
                                    if (result == SignIn.NEEDS_CODE) {
                                        codeOptions = runCatching { repository.codeOptions() }.getOrNull()
                                        twoFactorCode = ""
                                        selectedPhoneId = null
                                        smsSentLabel = null
                                        resendCooldown = 0
                                        step = CalendarAuthStep.TwoFactor
                                    } else {
                                        syncBaselineAt = repository.lastSyncCompletedAt
                                        waitingSyncDismiss = true
                                        step = CalendarAuthStep.SignedIn
                                    }
                                }.onFailure { err -> errorText = err.message ?: "登录失败，请检查账户和密码" }
                                busy = false
                            }
                        }
                        if (onReopenOnboarding != null) {
                            Spacer(Modifier.height(16.dp))
                            GlasmioGroupedList {
                                GlasmioListRow(
                                    title = "首次配置引导",
                                    systemName = "sparkles",
                                    iconTint = colors.content,
                                    showTopSeparator = false,
                                    showDisclosure = true,
                                    onClick = {
                                        onDismiss()
                                        onReopenOnboarding()
                                    },
                                )
                            }
                        }
                    }

                    CalendarAuthStep.TwoFactor -> Column(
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
                            SfIcon("lock.shield", null, tint = CalendarPalette.Terracotta, size = 32.dp)
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.icloud_2fa_title),
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.content,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = smsSentLabel ?: stringResource(R.string.icloud_2fa_desc),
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
                            cursorBrush = SolidColor(CalendarPalette.Terracotta),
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
                                                    color = if (focused) CalendarPalette.Terracotta else colors.secondaryContent.copy(alpha = 0.22f),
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
                                text = "或者通过短信接收验证码",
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
                                                color = if (isSelected) CalendarPalette.Terracotta else colors.secondaryContent.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(16.dp),
                                            )
                                            .clickable(enabled = canTap) {
                                                errorText = null
                                                selectedPhoneId = phone.id
                                                sendingSmsPhoneId = phone.id
                                                scope.launch {
                                                    runCatching {
                                                        repository.sendSmsCode(phone.id)
                                                        smsSentLabel = "验证码已发送至 ${phone.maskedNumber}"
                                                        resendCooldown = 60
                                                    }.onFailure { err ->
                                                        errorText = err.message ?: "发送短信验证码失败"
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
                                                    color = CalendarPalette.Terracotta,
                                                )
                                            }
                                        }
                                        if (isSending) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = CalendarPalette.Terracotta,
                                            )
                                        } else if (isSelected) {
                                            SfIcon("checkmark", null, tint = CalendarPalette.Terracotta, size = 16.dp)
                                        }
                                    }
                                }
                            }
                        }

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
                                            repository.resendTwoFactorToDevices()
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
                                if (selectedPhoneId == null && resendCooldown > 0) {
                                    Text(
                                        text = "${resendCooldown} 秒后可重新发送",
                                        style = IosTypography.footnote,
                                        color = CalendarPalette.Terracotta,
                                    )
                                }
                            }
                            if (resendingDevice) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = CalendarPalette.Terracotta,
                                )
                            } else {
                                SfIcon(
                                    "arrow.clockwise",
                                    null,
                                    tint = if (canResendDevice) CalendarPalette.Terracotta else colors.secondaryContent,
                                    size = 16.dp,
                                )
                            }
                        }

                        errorText?.let { msg ->
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = msg,
                                style = IosTypography.footnote,
                                color = CalendarPalette.Red,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(Modifier.height(22.dp))
                        CalendarICloudPrimaryButton(
                            text = stringResource(R.string.icloud_verify_and_sync),
                            enabled = twoFactorCode.length == 6,
                            busy = busy,
                        ) {
                            if (twoFactorCode.length != 6) {
                                errorText = "请输入完整的 6 位验证码"
                                return@CalendarICloudPrimaryButton
                            }
                            busy = true
                            errorText = null
                            scope.launch {
                                runCatching {
                                    val phoneId = selectedPhoneId
                                    if (phoneId != null) {
                                        repository.submitSmsCode(phoneId, twoFactorCode)
                                    } else {
                                        repository.submitTwoFactorCode(twoFactorCode)
                                    }
                                    syncBaselineAt = repository.lastSyncCompletedAt
                                    waitingSyncDismiss = true
                                    step = CalendarAuthStep.SignedIn
                                }.onFailure { err -> errorText = err.message ?: "验证码校验失败" }
                                busy = false
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.icloud_back_to_account),
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                            modifier = Modifier.clickable(enabled = !busy) {
                                errorText = null
                                step = CalendarAuthStep.Credentials
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarICloudPrimaryButton(
    text: String,
    enabled: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    val base = LocalGlassColors.current
    val disabledText = GlasmioTheme.colors.content
    CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = CalendarPalette.Terracotta)) {
        GlasmioButton(
            onClick = { if (!busy) onClick() },
            enabled = enabled || busy,
            modifier = Modifier.fillMaxWidth(),
            size = GlasmioButtonSize.Large,
            emphasis = GlassEmphasis.Prominent,
        ) {
            if (busy) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        Modifier.size(18.dp),
                        color = CalendarPalette.TerracottaOnPrimary,
                        strokeWidth = 2.dp,
                    )
                    Text(stringResource(R.string.icloud_please_wait), color = CalendarPalette.TerracottaOnPrimary, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text(
                    text,
                    color = if (enabled) CalendarPalette.TerracottaOnPrimary else disabledText,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
