package com.moss.notes.ui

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moss.notes.data.NotesRepository
import com.moss.notes.data.SyncBannerState
import com.moss.notes.theme.NotesPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.moss.notes.R

private enum class AuthStep { Credentials, TwoFactor, SignedIn }

/**
 * iCloud Notes sign-in & 2FA sheet matching Todo-reminders' `ICloudSignInSheet` 1:1,
 * with single BasicTextField 6-box OTP input and working multi-phone SMS selection.
 */
@Composable
fun ICloudAccountSheet(
    repository: NotesRepository,
    onDismiss: () -> Unit,
    visible: Boolean = true,
    skipEnterAnimation: Boolean = false,
    onReopenOnboarding: (() -> Unit)? = null,
) {
    val colors = GlasmioTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val scroll = rememberScrollState()

    var step by remember(repository.icloudSignedIn) {
        mutableStateOf(if (repository.icloudSignedIn) AuthStep.SignedIn else AuthStep.Credentials)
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
            repository.syncState == SyncBannerState.ERROR || repository.syncState == SyncBannerState.ADP_PAUSED -> {
                waitingSyncDismiss = false
            }
            repository.lastSyncCompletedAt > syncBaselineAt &&
                repository.syncState == SyncBannerState.IDLE &&
                !repository.adpStatus.isPaused -> {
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

    val blurProgress = (scroll.value / 48f).coerceIn(0f, 1f)
    val context = LocalContext.current
    val title = stringResource(R.string.icloud_notes_title)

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
                        SfIcon("xmark", stringResource(R.string.action_close))
                    }
                },
                actions = {
                    if (step == AuthStep.SignedIn) {
                        val base = LocalGlassColors.current
                        CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = NotesPalette.Terracotta)) {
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
                                    tint = NotesPalette.TerracottaOnPrimary,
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
                .verticalScroll(scroll)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = sheetPadding.calculateTopPadding() + 8.dp,
                    bottom = sheetPadding.calculateBottomPadding() + 28.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (step != AuthStep.SignedIn) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    listOf(AuthStep.Credentials, AuthStep.TwoFactor).forEach { entry ->
                        Box(
                            Modifier
                                .size(width = if (entry == step) 22.dp else 7.dp, height = 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (entry == step) NotesPalette.Terracotta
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
                label = "icloudNotesStep",
            ) { currentStep ->
                when (currentStep) {
                    AuthStep.SignedIn -> Column(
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
                                        stringResource(R.string.icloud_connected_apple),
                                        style = IosTypography.footnote,
                                        color = colors.secondaryContent,
                                    )
                                    Text(
                                        text = repository.icloudAppleId ?: "iCloud",
                                        style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.content,
                                    )
                                }
                                if (repository.syncState == SyncBannerState.SYNCING) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = NotesPalette.Terracotta,
                                    )
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                            val statusLabel = when (repository.syncState) {
                                SyncBannerState.SYNCING -> stringResource(R.string.settings_icloud_syncing)
                                SyncBannerState.ADP_PAUSED -> stringResource(R.string.settings_icloud_subtitle_adp)
                                SyncBannerState.ERROR -> repository.syncMessage ?: stringResource(R.string.icloud_sync_failed)
                                SyncBannerState.IDLE -> if (repository.pendingChanges > 0) {
                                    stringResource(R.string.icloud_pending_changes, repository.pendingChanges)
                                } else {
                                    stringResource(R.string.icloud_synced_summary, repository.icloudFolders.size, repository.icloudNotes.size)
                                }
                                SyncBannerState.OFFLINE_LOCAL -> stringResource(R.string.icloud_offline_mode)
                            }
                            Text(statusLabel, style = IosTypography.subheadline, color = colors.secondaryContent)
                        }

                        NotesICloudPrimaryButton(
                            text = if (waitingSyncDismiss) stringResource(R.string.icloud_entering_home) else stringResource(R.string.icloud_sync_and_open),
                            enabled = repository.syncState != SyncBannerState.SYNCING,
                            busy = repository.syncState == SyncBannerState.SYNCING,
                        ) {
                            syncBaselineAt = repository.lastSyncCompletedAt
                            waitingSyncDismiss = true
                            repository.syncICloud()
                        }

                        GlasmioButton(
                            onClick = {
                                waitingSyncDismiss = false
                                onDismiss()
                            },
                            style = GlassSurfaceStyle.Navigation,
                            size = GlasmioButtonSize.Large,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.icloud_open_notes))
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
                                step = AuthStep.Credentials
                            },
                            style = GlassSurfaceStyle.Navigation,
                            size = GlasmioButtonSize.Large,
                            destructive = true,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.icloud_sign_out))
                        }
                    }

                    AuthStep.Credentials -> Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AppleICloudIcon(size = 64.dp, cornerRadius = 18.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.settings_icloud_sign_in),
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.content,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.icloud_sign_in_subtitle),
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(18.dp))

                        // Security notice matching Todo-reminders: transparent fill + thick red border + red shield
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(2.dp, NotesPalette.DestructiveRed, RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SfIcon("lock.shield", null, tint = NotesPalette.DestructiveRed, size = 20.dp)
                            Text(
                                text = stringResource(R.string.icloud_srp_security_note),
                                style = IosTypography.footnote,
                                color = colors.content,
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        GlasmioGroupedList {
                            GlasmioTextField(
                                value = appleId,
                                onValueChange = { appleId = it; errorText = null },
                                placeholder = stringResource(R.string.icloud_account_placeholder),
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
                                        text = if (showPassword) stringResource(R.string.action_hide) else stringResource(R.string.action_show),
                                        style = IosTypography.footnote,
                                        color = NotesPalette.Terracotta,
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
                                color = NotesPalette.DestructiveRed,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(Modifier.height(22.dp))
                        NotesICloudPrimaryButton(
                            text = stringResource(R.string.action_continue),
                            enabled = appleId.isNotBlank() && password.isNotBlank(),
                            busy = busy,
                        ) {
                            if (appleId.isBlank() || password.isBlank()) {
                                errorText = context.getString(R.string.icloud_enter_credentials)
                                return@NotesICloudPrimaryButton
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
                                        step = AuthStep.TwoFactor
                                    } else {
                                        syncBaselineAt = repository.lastSyncCompletedAt
                                        waitingSyncDismiss = true
                                        step = AuthStep.SignedIn
                                    }
                                }.onFailure { err -> errorText = err.message ?: context.getString(R.string.icloud_sign_in_failed) }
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

                    AuthStep.TwoFactor -> Column(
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
                            SfIcon("lock.shield", null, tint = NotesPalette.Terracotta, size = 32.dp)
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
                            text = smsSentLabel ?: stringResource(R.string.icloud_2fa_subtitle),
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(22.dp))

                        // Single BasicTextField wrapping 6 visual OTP boxes (supports full typing, paste, backspace)
                        BasicTextField(
                            value = twoFactorCode,
                            onValueChange = { raw ->
                                twoFactorCode = raw.filter { it.isDigit() }.take(6)
                                errorText = null
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            cursorBrush = SolidColor(NotesPalette.Terracotta),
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
                                                    color = if (focused) NotesPalette.Terracotta else colors.secondaryContent.copy(alpha = 0.22f),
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

                        // Multi-phone SMS selection cards (fixes 2-phone SMS click & send)
                        val phones = codeOptions?.phones.orEmpty()
                        if (phones.isNotEmpty()) {
                            Spacer(Modifier.height(18.dp))
                            Text(
                                text = stringResource(R.string.icloud_sms_hint),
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
                                                color = if (isSelected) NotesPalette.Terracotta else colors.secondaryContent.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(16.dp),
                                            )
                                            .clickable(enabled = canTap) {
                                                errorText = null
                                                selectedPhoneId = phone.id
                                                sendingSmsPhoneId = phone.id
                                                scope.launch {
                                                    runCatching {
                                                        repository.sendSmsCode(phone.id)
                                                        smsSentLabel = context.getString(R.string.icloud_sms_sent, phone.maskedNumber)
                                                        resendCooldown = 60
                                                    }.onFailure { err ->
                                                        errorText = err.message ?: context.getString(R.string.icloud_sms_failed)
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
                                                text = stringResource(R.string.icloud_send_sms_to, phone.maskedNumber),
                                                style = IosTypography.body.copy(fontWeight = FontWeight.Medium),
                                                color = if (canTap) colors.content else colors.secondaryContent,
                                            )
                                            if (isSelected && resendCooldown > 0) {
                                                Text(
                                                    text = stringResource(R.string.icloud_resend_cooldown, resendCooldown),
                                                    style = IosTypography.footnote,
                                                    color = NotesPalette.Terracotta,
                                                )
                                            }
                                        }
                                        if (isSending) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = NotesPalette.Terracotta,
                                            )
                                        } else if (isSelected) {
                                            SfIcon("checkmark", null, tint = NotesPalette.Terracotta, size = 16.dp)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        val canResendDevice = !busy && !resendingDevice && resendCooldown == 0 && sendingSmsPhoneId == null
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
                                            smsSentLabel = context.getString(R.string.icloud_resend_to_devices_sent)
                                            resendCooldown = 60
                                        }.onFailure { err ->
                                            errorText = err.message ?: context.getString(R.string.icloud_resend_failed)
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
                                    text = stringResource(R.string.icloud_resend_to_devices),
                                    style = IosTypography.body.copy(fontWeight = FontWeight.Medium),
                                    color = if (canResendDevice) colors.content else colors.secondaryContent,
                                )
                                if (selectedPhoneId == null && resendCooldown > 0) {
                                    Text(
                                        text = stringResource(R.string.icloud_resend_cooldown, resendCooldown),
                                        style = IosTypography.footnote,
                                        color = NotesPalette.Terracotta,
                                    )
                                }
                            }
                            if (resendingDevice) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = NotesPalette.Terracotta,
                                )
                            } else {
                                SfIcon(
                                    "arrow.clockwise",
                                    null,
                                    tint = if (canResendDevice) NotesPalette.Terracotta else colors.secondaryContent,
                                    size = 16.dp,
                                )
                            }
                        }

                        errorText?.let { msg ->
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = msg,
                                style = IosTypography.footnote,
                                color = NotesPalette.DestructiveRed,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(Modifier.height(22.dp))
                        NotesICloudPrimaryButton(
                            text = stringResource(R.string.icloud_verify_and_sync),
                            enabled = twoFactorCode.length == 6,
                            busy = busy,
                        ) {
                            if (twoFactorCode.length != 6) {
                                errorText = context.getString(R.string.icloud_enter_6_digits)
                                return@NotesICloudPrimaryButton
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
                                    step = AuthStep.SignedIn
                                }.onFailure { err -> errorText = err.message ?: context.getString(R.string.icloud_verify_failed) }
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
                                step = AuthStep.Credentials
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesICloudPrimaryButton(
    text: String,
    enabled: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    val base = LocalGlassColors.current
    val disabledText = GlasmioTheme.colors.content
    CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = NotesPalette.Terracotta)) {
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
                        color = NotesPalette.TerracottaOnPrimary,
                        strokeWidth = 2.dp,
                    )
                    Text(stringResource(R.string.action_please_wait), color = NotesPalette.TerracottaOnPrimary, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text(
                    text,
                    color = if (enabled) NotesPalette.TerracottaOnPrimary else disabledText,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
