package com.moss.calendar.ui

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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moss.calendar.AppLanguage
import com.moss.calendar.LocalAppLanguageController
import com.moss.calendar.R
import com.moss.calendar.data.CalendarRepository
import com.moss.calendar.theme.CalendarPalette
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

internal object ICloudCalendarOnboardingPrefs {
    private const val PREFS = "icloud_calendar_onboarding_prefs"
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

private enum class CalendarOnboardingStep { Ask, Contents, Connect, Done }

/**
 * First-run iCloud Calendar onboarding flow unified with sibling apps:
 * top-right language switcher, single-line auto-fitted bold title,
 * authentic Apple iCloud icon, and Terracotta (#D07252) primary accents.
 */
@Composable
fun ICloudCalendarOnboardingScreen(
    repository: CalendarRepository,
    onFinish: () -> Unit,
) {
    GlasmioBackdropProvider(rememberCanvasBackdrop(GlasmioTheme.colors.groupedBackground)) {
        CalendarOnboardingContent(repository = repository, onFinish = onFinish)
    }
}

@Composable
private fun CalendarOnboardingContent(
    repository: CalendarRepository,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    var step by remember { mutableStateOf(CalendarOnboardingStep.Ask) }
    var showSignInSheet by remember { mutableStateOf(false) }

    LaunchedEffect(repository.icloudSignedIn, showSignInSheet) {
        if (repository.icloudSignedIn && !showSignInSheet && step == CalendarOnboardingStep.Connect) {
            step = CalendarOnboardingStep.Done
        }
    }

    BackHandler {
        when (step) {
            CalendarOnboardingStep.Ask -> {
                ICloudCalendarOnboardingPrefs.markSeen(context)
                onFinish()
            }
            CalendarOnboardingStep.Contents -> step = CalendarOnboardingStep.Ask
            CalendarOnboardingStep.Connect -> step = CalendarOnboardingStep.Contents
            CalendarOnboardingStep.Done -> {
                ICloudCalendarOnboardingPrefs.markSeen(context)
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
            label = "icloudCalendarOnboardingStep",
        ) { current ->
            when (current) {
                CalendarOnboardingStep.Ask -> CalendarOnboardingPageShell(
                    title = stringResource(R.string.onboarding_title),
                    subtitle = stringResource(R.string.onboarding_subtitle),
                    buttons = {
                        CalendarOnboardingPrimaryButton(stringResource(R.string.action_continue)) {
                            step = CalendarOnboardingStep.Contents
                        }
                        CalendarOnboardingSecondaryButton(stringResource(R.string.onboarding_skip)) {
                            ICloudCalendarOnboardingPrefs.markSeen(context)
                            onFinish()
                        }
                    },
                ) {
                    CalendarOnboardingCard {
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
                                    text = stringResource(R.string.onboarding_apple_calendar),
                                    style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.content,
                                )
                                Text(
                                    text = stringResource(R.string.onboarding_apple_calendar_desc),
                                    style = IosTypography.footnote,
                                    color = colors.secondaryContent,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(2.dp, CalendarPalette.Red, RoundedCornerShape(18.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SfIcon("lock.shield", null, tint = CalendarPalette.Red, size = 20.dp)
                        Text(
                            text = stringResource(R.string.onboarding_security_desc),
                            style = IosTypography.footnote,
                            color = colors.content,
                        )
                    }
                }

                CalendarOnboardingStep.Contents -> CalendarOnboardingPageShell(
                    title = stringResource(R.string.onboarding_what_syncs),
                    subtitle = null,
                    buttons = {
                        CalendarOnboardingPrimaryButton(stringResource(R.string.onboarding_got_it)) {
                            step = CalendarOnboardingStep.Connect
                        }
                    },
                ) {
                    CalendarOnboardingGroup(
                        title = stringResource(R.string.onboarding_full_sync),
                        symbol = "checkmark",
                        items = listOf(
                            stringResource(R.string.onboarding_sync_item_1),
                            stringResource(R.string.onboarding_sync_item_2),
                            stringResource(R.string.onboarding_sync_item_3),
                            stringResource(R.string.onboarding_sync_item_4),
                        ),
                    )
                    CalendarOnboardingGroup(
                        title = stringResource(R.string.onboarding_notes_section),
                        symbol = "info.circle",
                        items = listOf(
                            stringResource(R.string.onboarding_note_adp),
                            stringResource(R.string.onboarding_note_local),
                        ),
                    )
                }

                CalendarOnboardingStep.Connect -> CalendarOnboardingPageShell(
                    title = stringResource(R.string.onboarding_connect_title),
                    subtitle = stringResource(R.string.onboarding_connect_desc),
                    buttons = {
                        CalendarOnboardingPrimaryButton(stringResource(R.string.onboarding_sign_in_btn)) {
                            showSignInSheet = true
                        }
                        CalendarOnboardingSecondaryButton(stringResource(R.string.onboarding_later_settings)) {
                            ICloudCalendarOnboardingPrefs.markSeen(context)
                            onFinish()
                        }
                    },
                ) {
                    CalendarOnboardingCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SfIcon("lock.shield", null, tint = CalendarPalette.Terracotta, size = 22.dp)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.onboarding_2fa_title),
                                    style = IosTypography.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.content,
                                )
                                Text(
                                    text = stringResource(R.string.onboarding_2fa_desc),
                                    style = IosTypography.footnote,
                                    color = colors.secondaryContent,
                                )
                            }
                        }
                    }
                }

                CalendarOnboardingStep.Done -> {
                    val connected = repository.icloudSignedIn
                    CalendarOnboardingPageShell(
                        title = if (connected) {
                            stringResource(R.string.onboarding_connected)
                        } else {
                            stringResource(R.string.onboarding_ready)
                        },
                        subtitle = null,
                        header = {
                            if (connected) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(CalendarPalette.Terracotta),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SfIcon(
                                        "checkmark",
                                        null,
                                        tint = CalendarPalette.TerracottaOnPrimary,
                                        size = 30.dp,
                                    )
                                }
                            } else {
                                AppleICloudIcon(size = 68.dp, cornerRadius = 18.dp)
                            }
                        },
                        buttons = {
                            CalendarOnboardingPrimaryButton(stringResource(R.string.onboarding_get_started)) {
                                ICloudCalendarOnboardingPrefs.markSeen(context)
                                onFinish()
                            }
                        },
                    ) {
                        if (connected) {
                            CalendarOnboardingCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    AppleICloudIcon(size = 26.dp, cornerRadius = 7.dp)
                                    Text(
                                        text = repository.icloudAppleId
                                            ?: stringResource(R.string.onboarding_icloud_connected),
                                        style = IosTypography.body.copy(fontWeight = FontWeight.Medium),
                                        color = colors.content,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    ICloudAccountSheet(
        repository = repository,
        visible = showSignInSheet,
        onDismiss = {
            showSignInSheet = false
            if (repository.icloudSignedIn) {
                step = CalendarOnboardingStep.Done
            }
        },
    )
}

@Composable
private fun CalendarOnboardingPageShell(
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
                OnboardingLanguageButton(foreground = colors.content)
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
                        style = TextStyle(
                            fontSize = mid.sp,
                            fontWeight = FontWeight.Bold,
                        ),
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
private fun CalendarOnboardingCard(content: @Composable () -> Unit) {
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
private fun CalendarOnboardingGroup(title: String, symbol: String, items: List<String>) {
    val colors = GlasmioTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = IosTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
            color = colors.secondaryContent,
            modifier = Modifier.padding(start = 4.dp),
        )
        CalendarOnboardingCard {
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
                        tint = if (symbol == "checkmark") CalendarPalette.Terracotta else colors.secondaryContent,
                        size = 16.dp,
                    )
                    Text(text = item, style = IosTypography.subheadline, color = colors.content)
                }
            }
        }
    }
}

@Composable
private fun CalendarOnboardingPrimaryButton(text: String, onClick: () -> Unit) {
    val base = LocalGlassColors.current
    CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = CalendarPalette.Terracotta)) {
        GlasmioButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            size = GlasmioButtonSize.Large,
            emphasis = GlassEmphasis.Prominent,
        ) {
            Text(text, color = CalendarPalette.TerracottaOnPrimary, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CalendarOnboardingSecondaryButton(text: String, onClick: () -> Unit) {
    val colors = GlasmioTheme.colors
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
            color = colors.secondaryContent,
        )
    }
}

@Composable
private fun OnboardingLanguageButton(foreground: Color) {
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
            onSelected = { controller.setLanguage(it, false) },
            label = { lang ->
                if (lang.isSystem) stringResource(R.string.language_option_system)
                else AppLanguage.displayName(context, lang)
            },
            tint = foreground,
        )
    }
}
