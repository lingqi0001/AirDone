package com.todo.app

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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ICloudSignInStep { Credentials, TwoFactor, MergeConfirm }

private val SheetClay = Color(0xFFD07252)
private val SheetCream = Color(0xFFF5F1E3)
private val SheetRed = Color(0xFFFF3B30)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ICloudSignInSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val scroll = rememberScrollState()

    var step by remember { mutableStateOf(ICloudSignInStep.Credentials) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var twoFactorCode by remember { mutableStateOf("") }
    var resendCooldown by remember { mutableIntStateOf(0) }
    var mergeStrategy by remember { mutableStateOf(ICloudMergeStrategy.MergeWithLocal) }
    var preview by remember { mutableStateOf<ICloudPreviewSummary?>(null) }
    var busy by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(visible) {
        if (!visible) {
            step = ICloudSignInStep.Credentials
            password = ""
            showPassword = false
            twoFactorCode = ""
            resendCooldown = 0
            busy = false
            errorText = null
        }
    }

    LaunchedEffect(resendCooldown) {
        if (resendCooldown > 0) {
            delay(1000)
            resendCooldown -= 1
        }
    }

    val title = stringResource(R.string.icloud_reminders_title)

    GlasmioBottomSheet(
        visible = visible,
        sheetState = sheetState,
        onDismissRequest = { if (!busy) onDismiss() },
        onDismissAttempt = if (busy) ({}) else null,
        dismissOnBackPress = !busy,
        dismissOnClickOutside = !busy,
        showGrabber = false,
        title = title,
        topBarBlurProgress = sheetScrollBlurProgress(scroll),
        topBar = {
            GlasmioSheetTopToolbar(
                title = title,
                navigation = {
                    GlasmioSheetToolbarButton(onClick = onDismiss, enabled = !busy) {
                        SfIcon("xmark", stringResource(R.string.action_close))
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
            // Subtle step indicator dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                ICloudSignInStep.entries.forEach { entry ->
                    Box(
                        Modifier
                            .size(width = if (entry == step) 22.dp else 7.dp, height = 7.dp)
                            .clip(CircleShape)
                            .background(if (entry == step) SheetClay else colors.secondaryContent.copy(alpha = 0.25f)),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (slideInHorizontally { it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 4 } + fadeOut())
                },
                label = "icloudSignInStep",
            ) { currentStep ->
                when (currentStep) {
                    ICloudSignInStep.Credentials -> Column(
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
                            SfIcon("icloud", null, tint = SheetClay, size = 34.dp)
                        }
                        Spacer(Modifier.height(14.dp))
                        SecondaryPageHeading(
                            stringResource(R.string.icloud_signin_heading),
                            color = colors.content,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.icloud_signin_subtitle),
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(18.dp))

                        // Security reminder: no tinted/blue background, thick red border + red shield icon.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(2.dp, SheetRed, RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SfIcon("lock.shield", null, tint = SheetRed, size = 20.dp)
                            Text(
                                text = stringResource(R.string.icloud_signin_security_notice),
                                style = IosTypography.footnote,
                                color = colors.content,
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        GlasmioGroupedList {
                            GlasmioTextField(
                                value = email,
                                onValueChange = { email = it; errorText = null },
                                placeholder = stringResource(R.string.icloud_signin_email),
                                enabled = !busy,
                                showTopSeparator = false,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            )
                            GlasmioTextField(
                                value = password,
                                onValueChange = { password = it; errorText = null },
                                placeholder = stringResource(R.string.icloud_signin_password),
                                enabled = !busy,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailing = {
                                    Text(
                                        text = if (showPassword) "隐藏" else "显示",
                                        style = IosTypography.footnote,
                                        color = SheetClay,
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
                                color = SheetRed,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(Modifier.height(22.dp))
                        ICloudPrimaryButton(
                            text = stringResource(R.string.icloud_signin_continue),
                            enabled = email.isNotBlank() && password.isNotBlank(),
                            busy = busy,
                        ) {
                            if (email.isBlank() || password.isBlank()) {
                                errorText = context.getString(R.string.icloud_signin_error_empty)
                                return@ICloudPrimaryButton
                            }
                            busy = true
                            errorText = null
                            scope.launch {
                                val res = ICloudRemindersController.beginSignIn(context, email, password)
                                busy = false
                                when (res) {
                                    is ICloudAuthResult.NeedsTwoFactor -> {
                                        twoFactorCode = ""
                                        resendCooldown = 60
                                        step = ICloudSignInStep.TwoFactor
                                    }
                                    is ICloudAuthResult.Authenticated -> {
                                        preview = res.preview
                                        step = ICloudSignInStep.MergeConfirm
                                    }
                                    ICloudAuthResult.AdpBlocked ->
                                        errorText = context.getString(R.string.icloud_adp_body)
                                    is ICloudAuthResult.Failed ->
                                        errorText = res.message
                                }
                            }
                        }
                    }

                    ICloudSignInStep.TwoFactor -> Column(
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
                            SfIcon("lock.shield", null, tint = SheetClay, size = 32.dp)
                        }
                        Spacer(Modifier.height(14.dp))
                        SecondaryPageHeading(
                            stringResource(R.string.icloud_2fa_heading),
                            color = colors.content,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.icloud_2fa_subtitle),
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(24.dp))

                        // 6-digit OTP boxes backed by a single BasicTextField for paste & backspace ergonomics.
                        BasicTextField(
                            value = twoFactorCode,
                            onValueChange = { raw ->
                                twoFactorCode = raw.filter { it.isDigit() }.take(6)
                                errorText = null
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            cursorBrush = SolidColor(SheetClay),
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
                                                    color = if (focused) SheetClay else colors.secondaryContent.copy(alpha = 0.2f),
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

                        errorText?.let { msg ->
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = msg,
                                style = IosTypography.footnote,
                                color = SheetRed,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(Modifier.height(22.dp))
                        ICloudPrimaryButton(
                            text = stringResource(R.string.icloud_2fa_verify),
                            enabled = twoFactorCode.length == 6,
                            busy = busy,
                        ) {
                            if (twoFactorCode.length != 6) {
                                errorText = context.getString(R.string.icloud_2fa_invalid)
                                return@ICloudPrimaryButton
                            }
                            busy = true
                            errorText = null
                            scope.launch {
                                val res = ICloudRemindersController.submitTwoFactor(context, twoFactorCode)
                                busy = false
                                when (res) {
                                    is ICloudAuthResult.Authenticated -> {
                                        preview = res.preview
                                        step = ICloudSignInStep.MergeConfirm
                                    }
                                    ICloudAuthResult.AdpBlocked ->
                                        errorText = context.getString(R.string.icloud_adp_body)
                                    is ICloudAuthResult.Failed ->
                                        errorText = res.message
                                    is ICloudAuthResult.NeedsTwoFactor ->
                                        errorText = context.getString(R.string.icloud_2fa_invalid)
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            Text(
                                text = if (resendCooldown > 0) {
                                    stringResource(R.string.icloud_2fa_resend_wait, resendCooldown)
                                } else {
                                    stringResource(R.string.icloud_2fa_resend)
                                },
                                style = IosTypography.subheadline,
                                color = if (resendCooldown > 0 || busy) colors.secondaryContent else SheetClay,
                                modifier = Modifier.clickable(enabled = resendCooldown == 0 && !busy) {
                                    scope.launch {
                                        ICloudRemindersController.resendTwoFactor(context)
                                        resendCooldown = 60
                                    }
                                },
                            )
                            Text(
                                text = stringResource(R.string.icloud_2fa_back),
                                style = IosTypography.subheadline,
                                color = colors.secondaryContent,
                                modifier = Modifier.clickable(enabled = !busy) {
                                    errorText = null
                                    step = ICloudSignInStep.Credentials
                                },
                            )
                        }
                    }

                    ICloudSignInStep.MergeConfirm -> Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val summary = preview ?: ICloudRemindersController.pendingPreview
                            ?: ICloudPreviewSummary(0, 0)
                        SecondaryPageHeading(
                            stringResource(R.string.icloud_merge_heading),
                            color = colors.content,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(
                                R.string.icloud_merge_subtitle,
                                summary.listCount,
                                summary.reminderCount,
                            ),
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(18.dp))

                        // Preview card matching ChronoClay accent (no blue).
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.elevatedBackground)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "在 iCloud 发现",
                                    style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.content,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.icloud_stats_summary,
                                        summary.listCount,
                                        summary.reminderCount,
                                    ),
                                    style = IosTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
                                    color = SheetClay,
                                )
                            }
                            if (summary.lists.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    summary.lists.forEachIndexed { idx, item ->
                                        val dot = if (item.colorArgb != 0) Color(item.colorArgb) else defaultICloudPreviewColor(idx)
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(colors.groupedBackground)
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                                            Text(
                                                text = "${item.name} ${item.count}",
                                                fontSize = 13.sp,
                                                color = colors.content,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        MergeOptionCard(
                            title = stringResource(R.string.icloud_merge_combine_title),
                            description = stringResource(R.string.icloud_merge_combine_desc),
                            selected = mergeStrategy == ICloudMergeStrategy.MergeWithLocal,
                            onClick = { mergeStrategy = ICloudMergeStrategy.MergeWithLocal },
                        )
                        Spacer(Modifier.height(10.dp))
                        MergeOptionCard(
                            title = stringResource(R.string.icloud_merge_replace_title),
                            description = stringResource(R.string.icloud_merge_replace_desc),
                            selected = mergeStrategy == ICloudMergeStrategy.ReplaceFromICloud,
                            onClick = { mergeStrategy = ICloudMergeStrategy.ReplaceFromICloud },
                        )

                        Spacer(Modifier.height(22.dp))
                        ICloudPrimaryButton(
                            text = stringResource(R.string.icloud_merge_start),
                            enabled = true,
                            busy = false,
                        ) {
                            ICloudRemindersController.confirmInitialSync(context, mergeStrategy)
                            onDismiss()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MergeOptionCard(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.elevatedBackground)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) SheetClay else colors.secondaryContent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .border(2.dp, if (selected) SheetClay else colors.secondaryContent.copy(alpha = 0.4f), CircleShape)
                .background(if (selected) SheetClay else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) SfIcon("checkmark", null, tint = SheetCream, size = 12.dp)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.content,
            )
            Text(
                text = description,
                style = IosTypography.footnote,
                color = colors.secondaryContent,
            )
        }
    }
}

@Composable
private fun ICloudPrimaryButton(
    text: String,
    enabled: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    val base = LocalGlassColors.current
    CompositionLocalProviderSafe(base.copy(prominentContainer = SheetClay)) {
        GlasmioButton(
            onClick = { if (!busy) onClick() },
            enabled = enabled || busy,
            modifier = Modifier.fillMaxWidth(),
            size = GlasmioButtonSize.Large,
            emphasis = GlassEmphasis.Prominent,
        ) {
            if (busy) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = SheetCream, strokeWidth = 2.dp)
                    Text(stringResource(if (ICloudRemindersController.authDownloading) R.string.icloud_initial_downloading else R.string.icloud_auth_working), color = SheetCream)
                }
            } else Text(text, color = if (enabled) SheetCream else Color.Unspecified)
        }
    }
}

@Composable
private fun CompositionLocalProviderSafe(
    colors: io.github.neoruaa.glasmio.core.GlassColors,
    content: @Composable () -> Unit,
) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalGlassColors provides colors,
        content = content,
    )
}
