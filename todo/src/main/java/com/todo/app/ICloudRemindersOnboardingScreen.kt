package com.todo.app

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator

private val OnboardingClay = Color(0xFFD07252)
private val OnboardingCream = Color(0xFFF5F1E3)
private val OnboardingRed = Color(0xFFFF3B30)

internal object ICloudOnboardingPrefs {
    private const val PREFS = "icloud_reminders_prefs"
    private const val KEY_SEEN = "onboarding_seen_v1"

    fun shouldShow(context: Context): Boolean {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getBoolean(KEY_SEEN, false)) return false
        return p.getString("email", null).isNullOrBlank()
    }

    fun markSeen(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SEEN, true).apply()
    }
}

private enum class ICloudOnboardingStep { Ask, Contents, Mode, Done }

/**
 * First-run onboarding flow for Sync with iCloud Reminders, modeled after
 * ITD's `AppleOnboardingView.swift` in Chrono's Liquid Glass + Terracotta Clay style.
 */
@Composable
internal fun ICloudRemindersOnboardingScreen(
    onFinish: () -> Unit,
) {
    // This screen can start before TodoApp has installed the scaffold's backdrop.
    GlasmioBackdropProvider(rememberCanvasBackdrop(GlasmioTheme.colors.groupedBackground)) {
        OnboardingContent(onFinish)
    }
}

@Composable
private fun OnboardingContent(onFinish: () -> Unit) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    remember(context) { ICloudRemindersController.initialize(context) }

    var step by remember { mutableStateOf(ICloudOnboardingStep.Ask) }
    var selectedMode by remember { mutableStateOf(ICloudRemindersController.syncMode) }
    var showSignInSheet by remember { mutableStateOf(false) }

    val connectedAccount = ICloudRemindersController.account
    LaunchedEffect(connectedAccount, showSignInSheet) {
        if (connectedAccount != null && !showSignInSheet && step == ICloudOnboardingStep.Mode) {
            step = ICloudOnboardingStep.Done
        }
    }

    BackHandler {
        when (step) {
            ICloudOnboardingStep.Ask -> {
                ICloudOnboardingPrefs.markSeen(context)
                onFinish()
            }
            ICloudOnboardingStep.Contents -> step = ICloudOnboardingStep.Ask
            ICloudOnboardingStep.Mode -> step = ICloudOnboardingStep.Contents
            ICloudOnboardingStep.Done -> {
                ICloudOnboardingPrefs.markSeen(context)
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
            label = "icloudOnboardingStep",
        ) { current ->
            when (current) {
                ICloudOnboardingStep.Ask -> OnboardingPageShell(
                    title = "同步你的 iCloud 提醒事项",
                    subtitle = "直接连接苹果官方 iCloud 提醒事项，无需重新录入。",
                    buttons = {
                        OnboardingPrimaryButton("继续") {
                            step = ICloudOnboardingStep.Contents
                        }
                        OnboardingSecondaryButton("暂不设置") {
                            ICloudOnboardingPrefs.markSeen(context)
                            onFinish()
                        }
                    },
                ) {
                    OnboardingCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(OnboardingClay.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon("icloud", null, tint = OnboardingClay, size = 22.dp)
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Apple 提醒事项",
                                    style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.content,
                                )
                                Text(
                                    text = "保留 iCloud 中的自定义列表、优先级、旗标、备注、截止时间与子任务",
                                    style = IosTypography.footnote,
                                    color = colors.secondaryContent,
                                )
                            }
                        }
                    }

                    // Matches the user's explicit security reminder style: no fill, thick red border, red shield.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(2.dp, OnboardingRed, RoundedCornerShape(18.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SfIcon("lock.shield", null, tint = OnboardingRed, size = 20.dp)
                        Text(
                            text = "通过 Apple SRP 协议直连官方服务器，密码不以明文传输；会话凭证仅加密保存在本机 Android Keystore，不经过任何第三方服务器。之后可在「设置 → iCloud 提醒事项」随时修改或退出。",
                            style = IosTypography.footnote,
                            color = colors.content,
                        )
                    }
                }

                ICloudOnboardingStep.Contents -> OnboardingPageShell(
                    title = "将同步的内容",
                    subtitle = null,
                    buttons = {
                        OnboardingPrimaryButton("知道了") {
                            step = ICloudOnboardingStep.Mode
                        }
                    },
                ) {
                    OnboardingGroup(
                        title = "完整同步",
                        symbol = "checkmark",
                        items = listOf(
                            "标题、备注与完成状态",
                            "截止日期、具体时间、全天与时区",
                            "优先级（高 / 中 / 低 / 无）与旗标",
                            "自定义列表名称与配色",
                            "子任务层级结构",
                        ),
                    )
                    OnboardingGroup(
                        title = "注意事项",
                        symbol = "info.circle",
                        items = listOf(
                            "若开启了 iCloud 高级数据保护（ADP），需在 iPhone 上开启「在网页上访问 iCloud 数据」",
                            "如同时启用了「账号同步」或「局域网同步」，请避免在两边同时修改同一条提醒",
                        ),
                    )
                }

                ICloudOnboardingStep.Mode -> OnboardingPageShell(
                    title = "选择同步方式",
                    subtitle = null,
                    buttons = {
                        OnboardingPrimaryButton("连接 Apple 账号") {
                            ICloudRemindersController.setSyncMode(context, selectedMode)
                            showSignInSheet = true
                        }
                    },
                ) {
                    OnboardingCard {
                        val options = listOf(
                            Triple(ICloudSyncMode.Bidirectional, "双向同步", "在 Reminders 和苹果设备上修改都会保持一致"),
                            Triple(ICloudSyncMode.DownloadOnly, "仅从 iCloud 下载", "只读查看与提醒，不改动苹果端数据"),
                            Triple(ICloudSyncMode.UploadOnly, "仅上传到 iCloud", "把本机变更推送到 iCloud 提醒事项"),
                        )
                        options.forEachIndexed { idx, (mode, title, desc) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .glasmioGroupedListSeparator(
                                        colors.secondaryContent.copy(alpha = 0.16f),
                                        visible = idx > 0,
                                        horizontalInset = 0.dp,
                                    )
                                    .clickable { selectedMode = mode }
                                    .padding(vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = title,
                                        style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.content,
                                    )
                                    Text(
                                        text = desc,
                                        style = IosTypography.footnote,
                                        color = colors.secondaryContent,
                                    )
                                }
                                if (selectedMode == mode) {
                                    SfIcon("checkmark", null, tint = OnboardingClay, size = 18.dp)
                                }
                            }
                        }
                    }
                    Text(
                        text = "点击「连接 Apple 账号」后，将弹出原生液态玻璃登录与 6 位双重认证（2FA）验证窗口。",
                        style = IosTypography.footnote,
                        color = colors.secondaryContent,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                ICloudOnboardingStep.Done -> {
                    val connected = ICloudRemindersController.account != null
                    val lists = ICloudRemindersController.listCount
                    val items = ICloudRemindersController.reminderCount
                    OnboardingPageShell(
                        title = if (connected) "已连接" else "未连接",
                        subtitle = null,
                        header = {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(if (connected) OnboardingClay else colors.elevatedBackground),
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon(
                                    if (connected) "checkmark" else "xmark",
                                    null,
                                    tint = if (connected) OnboardingCream else colors.secondaryContent,
                                    size = 30.dp,
                                )
                            }
                        },
                        buttons = {
                            OnboardingPrimaryButton("开始使用") {
                                ICloudOnboardingPrefs.markSeen(context)
                                onFinish()
                            }
                        },
                    ) {
                        if (connected) {
                            OnboardingCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    SfIcon("checklist", null, tint = OnboardingClay, size = 18.dp)
                                    Text(
                                        text = "iCloud 提醒事项：$lists 个列表 · $items 条提醒",
                                        style = IosTypography.body.copy(fontWeight = FontWeight.Medium),
                                        color = OnboardingClay,
                                    )
                                }
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 4.dp),
                            ) {
                                OnboardingHint("来自 iCloud 的列表会直接显示在首页「我的列表」中")
                                OnboardingHint("随时可以在「设置 → iCloud 提醒事项」里立即同步、切换模式或退出")
                            }
                        } else {
                            Text(
                                text = "稍后你可以在「设置 → iCloud 提醒事项」中随时登录连接。",
                                style = IosTypography.footnote,
                                color = colors.secondaryContent,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    ICloudSignInSheet(
        visible = showSignInSheet,
        onDismiss = {
            showSignInSheet = false
            if (ICloudRemindersController.account != null) {
                step = ICloudOnboardingStep.Done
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
                .padding(top = topInset + 28.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            header()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = title,
                    fontSize = 32.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Bold,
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
                        tint = if (symbol == "checkmark") OnboardingClay else colors.secondaryContent,
                        size = 16.dp,
                    )
                    Text(text = item, style = IosTypography.subheadline, color = colors.content)
                }
            }
        }
    }
}

@Composable
private fun OnboardingHint(text: String) {
    val colors = GlasmioTheme.colors
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SfIcon("arrow.turn.down.right", null, tint = colors.secondaryContent, size = 14.dp)
        Text(text = text, style = IosTypography.subheadline, color = colors.secondaryContent)
    }
}

@Composable
private fun OnboardingPrimaryButton(text: String, onClick: () -> Unit) {
    val base = LocalGlassColors.current
    CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = OnboardingClay)) {
        GlasmioButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            size = GlasmioButtonSize.Large,
            emphasis = GlassEmphasis.Prominent,
        ) {
            Text(text, color = OnboardingCream, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun OnboardingSecondaryButton(text: String, onClick: () -> Unit) {
    val colors = GlasmioTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = IosTypography.body.copy(fontWeight = FontWeight.Medium), color = colors.secondaryContent)
    }
}
