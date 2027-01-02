package com.moss.calendar.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import com.kyant.capsule.ContinuousRoundedRectangle
import com.moss.calendar.AppLanguage
import com.moss.calendar.LocalAppLanguageController
import com.moss.calendar.R
import com.moss.calendar.data.AlertOption
import com.moss.calendar.data.CalendarAboutConfig
import com.moss.calendar.data.CalendarLegalLibrary
import com.moss.calendar.data.CalendarLegalRepository
import com.moss.calendar.data.CalendarRepository
import com.moss.calendar.data.CalendarSectionGroup
import com.moss.calendar.data.CalendarSource
import com.moss.calendar.data.CalendarSyncState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.moss.calendar.sync.CalendarAlarmScheduler
import com.moss.calendar.theme.CalendarPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import java.time.DayOfWeek
import java.util.UUID

enum class CalendarThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    DARK("深色"),
    LIGHT("浅色"),
}

enum class AlternateCalendarOption(val label: String) {
    OFF("关闭"),
    CHINESE_LUNAR("农历"),
    HEBREW("希伯来历"),
    ISLAMIC("伊斯兰历"),
}

enum class SyncRangeOption(val label: String) {
    TWO_WEEKS("过去2周的日程"),
    ONE_MONTH("过去1个月的日程"),
    THREE_MONTHS("过去3个月的日程"),
    SIX_MONTHS("过去6个月的日程"),
    ALL("所有日程"),
}

enum class AllDayAlertOption(val label: String) {
    NONE("无"),
    ON_DAY_9AM("日程当天（上午9时）"),
    ONE_DAY_BEFORE_9AM("1天前（上午9时）"),
    TWO_DAYS_BEFORE_9AM("2天前（上午9时）"),
    ONE_WEEK_BEFORE("1周前"),
}

enum class NewEventDurationOption(val label: String, val minutes: Long) {
    MIN_15("15分钟", 15L),
    MIN_25("25分钟", 25L),
    MIN_30("30分钟", 30L),
    MIN_45("45分钟", 45L),
    MIN_50("50分钟", 50L),
    MIN_55("55分钟", 55L),
    HOUR_1("1小时", 60L),
    HOUR_1_30("1小时30分钟", 90L),
    HOUR_2("2小时", 120L),
}

enum class StartWeekOption(val label: String, val dayOfWeek: DayOfWeek) {
    SYSTEM("系统设置（星期日）", DayOfWeek.SUNDAY),
    SUNDAY("星期日", DayOfWeek.SUNDAY),
    MONDAY("星期一", DayOfWeek.MONDAY),
    TUESDAY("星期二", DayOfWeek.TUESDAY),
    WEDNESDAY("星期三", DayOfWeek.WEDNESDAY),
    THURSDAY("星期四", DayOfWeek.THURSDAY),
    FRIDAY("星期五", DayOfWeek.FRIDAY),
    SATURDAY("星期六", DayOfWeek.SATURDAY),
}

class CalendarSettingsState {
    var themeMode by mutableStateOf(CalendarThemeMode.SYSTEM)
    var languageLabel by mutableStateOf("简体中文")
    var timeZoneOverrideEnabled by mutableStateOf(false)
    var overrideTimeZone by mutableStateOf("北京 (GMT+8)")
    var alternateCalendar by mutableStateOf(AlternateCalendarOption.CHINESE_LUNAR)
    var showWeekNumbers by mutableStateOf(false)
    var weekViewStartsOnToday by mutableStateOf(false)
    var showInviteeDeclines by mutableStateOf(true)
    var syncRange by mutableStateOf(SyncRangeOption.ALL)
    var birthdayAlert by mutableStateOf(AllDayAlertOption.NONE)
    var eventAlert by mutableStateOf(AlertOption.NONE)
    var allDayAlert by mutableStateOf(AllDayAlertOption.NONE)
    var timeToLeaveEnabled by mutableStateOf(true)
    var defaultDuration by mutableStateOf(NewEventDurationOption.HOUR_1)
    var startWeekOption by mutableStateOf(StartWeekOption.SYSTEM)
    var defaultCalendarId by mutableStateOf("cal_personal")
    var locationSuggestionsEnabled by mutableStateOf(true)

    val showLunarCalendar: Boolean
        get() = alternateCalendar == AlternateCalendarOption.CHINESE_LUNAR
}

private sealed interface CalendarSettingsSubpage {
    val depth: Int

    data object Main : CalendarSettingsSubpage { override val depth = 0 }
    data object TimeZoneOverride : CalendarSettingsSubpage { override val depth = 1 }
    data object AlternateCalendar : CalendarSettingsSubpage { override val depth = 1 }
    data object SyncRange : CalendarSettingsSubpage { override val depth = 1 }
    data object DefaultAlerts : CalendarSettingsSubpage { override val depth = 1 }
    data object BirthdayAlert : CalendarSettingsSubpage { override val depth = 2 }
    data object EventAlert : CalendarSettingsSubpage { override val depth = 2 }
    data object AllDayAlert : CalendarSettingsSubpage { override val depth = 2 }
    data object NewEventDuration : CalendarSettingsSubpage { override val depth = 1 }
    data object StartWeekOn : CalendarSettingsSubpage { override val depth = 1 }
    data object DefaultCalendar : CalendarSettingsSubpage { override val depth = 1 }
    data object SupportMatrix : CalendarSettingsSubpage { override val depth = 1 }
    data object RemindersShowcase : CalendarSettingsSubpage { override val depth = 1 }
    data object OpenSourceLicenses : CalendarSettingsSubpage { override val depth = 1 }
    data class LicenseDetail(val libraryId: String) : CalendarSettingsSubpage { override val depth = 2 }
    data class ThirdPartyNotice(val libraryId: String) : CalendarSettingsSubpage { override val depth = 3 }
}

private val COMMON_TIME_ZONES = listOf(
    "北京 (GMT+8)",
    "东京 (GMT+9)",
    "纽约 (GMT-5)",
    "洛杉矶 (GMT-8)",
    "伦敦 (GMT+0)",
    "新加坡 (GMT+8)",
)

/**
 * 全屏推入式日历设置页：
 * 包含 Skykeep iCloud 账户入口、完整系统通知与闹钟权限面板、以及 iOS 26 原生日历全部设置子页。
 */
@Composable
fun CalendarSettingsSheet(
    repository: CalendarRepository,
    settings: CalendarSettingsState,
    onOpenICloudAccount: () -> Unit,
    onReopenOnboarding: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    var subpage by remember { mutableStateOf<CalendarSettingsSubpage>(CalendarSettingsSubpage.Main) }
    var creatingCalendar by remember { mutableStateOf<CalendarSource?>(null) }

    fun navigateBack() {
        subpage = when (val cur = subpage) {
            CalendarSettingsSubpage.Main -> {
                onDismiss()
                CalendarSettingsSubpage.Main
            }
            CalendarSettingsSubpage.BirthdayAlert,
            CalendarSettingsSubpage.EventAlert,
            CalendarSettingsSubpage.AllDayAlert,
            -> CalendarSettingsSubpage.DefaultAlerts
            is CalendarSettingsSubpage.LicenseDetail -> CalendarSettingsSubpage.OpenSourceLicenses
            is CalendarSettingsSubpage.ThirdPartyNotice -> CalendarSettingsSubpage.LicenseDetail(cur.libraryId)
            else -> CalendarSettingsSubpage.Main
        }
    }

    BackHandler(enabled = true) {
        navigateBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.groupedBackground),
    ) {
        AnimatedContent(
            targetState = subpage,
            transitionSpec = {
                val forward = targetState.depth >= initialState.depth
                val enterSlide = slideInHorizontally(
                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 380f),
                    initialOffsetX = { if (forward) it else -it / 3 },
                ) + fadeIn(tween(180))
                val exitSlide = slideOutHorizontally(
                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 400f),
                    targetOffsetX = { if (forward) -it / 3 else it },
                ) + fadeOut(tween(140))
                enterSlide togetherWith exitSlide
            },
            label = "calendarSettingsSubpage",
        ) { current ->
            when (current) {
                CalendarSettingsSubpage.Main -> SettingsMainPage(
                    repository = repository,
                    settings = settings,
                    onOpenICloudAccount = onOpenICloudAccount,
                    onReopenOnboarding = onReopenOnboarding,
                    onOpenSubpage = { subpage = it },
                    onBack = onDismiss,
                )

                CalendarSettingsSubpage.TimeZoneOverride -> TimeZoneOverridePage(
                    settings = settings,
                    onBack = ::navigateBack,
                )

                CalendarSettingsSubpage.AlternateCalendar -> SimpleCheckmarkListPage(
                    title = stringResource(R.string.settings_alternate_calendar),
                    items = AlternateCalendarOption.entries,
                    selected = settings.alternateCalendar,
                    label = { it.localizedLabel() },
                    onSelect = { settings.alternateCalendar = it },
                    onBack = ::navigateBack,
                )

                CalendarSettingsSubpage.SyncRange -> SimpleCheckmarkListPage(
                    title = stringResource(R.string.settings_sync),
                    items = SyncRangeOption.entries,
                    selected = settings.syncRange,
                    label = { it.localizedLabel() },
                    onSelect = { settings.syncRange = it },
                    onBack = ::navigateBack,
                )

                CalendarSettingsSubpage.DefaultAlerts -> DefaultAlertsPage(
                    settings = settings,
                    onOpenSubpage = { subpage = it },
                    onBack = ::navigateBack,
                )

                CalendarSettingsSubpage.BirthdayAlert -> SimpleCheckmarkListPage(
                    title = stringResource(R.string.alert_birthdays),
                    items = AllDayAlertOption.entries,
                    selected = settings.birthdayAlert,
                    label = { it.localizedLabel() },
                    onSelect = { settings.birthdayAlert = it },
                    onBack = ::navigateBack,
                )

                CalendarSettingsSubpage.EventAlert -> SimpleCheckmarkListPage(
                    title = stringResource(R.string.alert_events),
                    items = AlertOption.entries,
                    selected = settings.eventAlert,
                    label = { it.localizedLabel() },
                    onSelect = { settings.eventAlert = it },
                    onBack = ::navigateBack,
                )

                CalendarSettingsSubpage.AllDayAlert -> SimpleCheckmarkListPage(
                    title = stringResource(R.string.alert_all_day_events),
                    items = AllDayAlertOption.entries,
                    selected = settings.allDayAlert,
                    label = { it.localizedLabel() },
                    onSelect = { settings.allDayAlert = it },
                    onBack = ::navigateBack,
                )

                CalendarSettingsSubpage.NewEventDuration -> SimpleCheckmarkListPage(
                    title = stringResource(R.string.settings_default_duration),
                    items = NewEventDurationOption.entries,
                    selected = settings.defaultDuration,
                    label = { it.localizedLabel() },
                    onSelect = { settings.defaultDuration = it },
                    onBack = ::navigateBack,
                )

                CalendarSettingsSubpage.StartWeekOn -> StartWeekOnPage(
                    settings = settings,
                    onBack = ::navigateBack,
                )

                CalendarSettingsSubpage.DefaultCalendar -> DefaultCalendarPage(
                    repository = repository,
                    settings = settings,
                    onAddCalendar = {
                        creatingCalendar = CalendarSource(
                            id = "cal-${UUID.randomUUID()}",
                            name = "新日历",
                            color = CalendarPalette.Blue,
                            group = CalendarSectionGroup.ICLOUD,
                        )
                    },
                    onBack = ::navigateBack,
                )

                CalendarSettingsSubpage.SupportMatrix -> CalendarSupportMatrixPage(
                    onBack = ::navigateBack,
                )

                CalendarSettingsSubpage.RemindersShowcase -> CalendarRemindersShowcasePage(
                    onBack = ::navigateBack,
                )

                CalendarSettingsSubpage.OpenSourceLicenses -> CalendarOpenSourceLicensesPage(
                    onSelectLibrary = { id -> subpage = CalendarSettingsSubpage.LicenseDetail(id) },
                    onBack = ::navigateBack,
                )

                is CalendarSettingsSubpage.LicenseDetail -> CalendarLicenseDetailPage(
                    libraryId = current.libraryId,
                    onOpenNotice = { id -> subpage = CalendarSettingsSubpage.ThirdPartyNotice(id) },
                    onBack = ::navigateBack,
                )

                is CalendarSettingsSubpage.ThirdPartyNotice -> CalendarThirdPartyNoticePage(
                    libraryId = current.libraryId,
                    onBack = ::navigateBack,
                )
            }
        }
    }

    EditCalendarSheet(
        calendar = creatingCalendar,
        onDismiss = { creatingCalendar = null },
        onSave = { newCal ->
            repository.addCalendar(newCal)
            settings.defaultCalendarId = newCal.id
            creatingCalendar = null
        },
    )
}

@Composable
private fun SettingsMainPage(
    repository: CalendarRepository,
    settings: CalendarSettingsState,
    onOpenICloudAccount: () -> Unit,
    onReopenOnboarding: (() -> Unit)?,
    onOpenSubpage: (CalendarSettingsSubpage) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = GlasmioTheme.colors
    val defaultCalName = repository.calendarById(settings.defaultCalendarId)?.name ?: "个人"

    var alarmStatus by remember { mutableStateOf(CalendarAlarmScheduler.inspectCapabilities(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                alarmStatus = CalendarAlarmScheduler.inspectCapabilities(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val checkingUpdatesLabel = stringResource(R.string.settings_checking_updates)
    val upToDateLabel = stringResource(R.string.settings_up_to_date)
    var companionDownloadApp by remember { mutableStateOf<CalendarCompanionApp?>(null) }

    CalendarSettingsScaffold(
        title = stringResource(R.string.app_name),
        onBack = onBack,
    ) {
        // Skykeep iCloud 账户分组
        SettingsSection(title = stringResource(R.string.settings_icloud_section)) {
            val accountSubtitle = when {
                !repository.icloudSignedIn -> stringResource(R.string.settings_icloud_subtitle_signed_out)
                repository.syncState == CalendarSyncState.SYNCING -> stringResource(R.string.settings_icloud_subtitle_syncing)
                repository.syncState == CalendarSyncState.ADP_PAUSED -> stringResource(R.string.settings_icloud_subtitle_adp)
                repository.syncState == CalendarSyncState.ERROR -> repository.syncMessage ?: stringResource(R.string.settings_icloud_subtitle_error)
                else -> stringResource(R.string.settings_icloud_subtitle_connected, repository.reminders.size)
            }
            GlasmioListRow(
                title = if (repository.icloudSignedIn) (repository.icloudAppleId ?: "iCloud") else stringResource(R.string.onboarding_sign_in_btn),
                subtitle = accountSubtitle,
                leading = { AppleICloudIcon(size = 34.dp, cornerRadius = 9.dp) },
                showTopSeparator = false,
                showDisclosure = true,
                onClick = onOpenICloudAccount,
            )
            if (repository.icloudSignedIn) {
                HorizontalDivider(
                    Modifier.padding(start = 64.dp),
                    thickness = 0.5.dp,
                    color = colors.separator,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(enabled = repository.syncState != CalendarSyncState.SYNCING) {
                            repository.syncICloud()
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            if (repository.syncState == CalendarSyncState.SYNCING) R.string.settings_icloud_syncing
                            else R.string.settings_icloud_sync_now,
                        ),
                        fontSize = 16.sp,
                        color = CalendarPalette.Terracotta,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        // 通知与闹钟权限完整状态面板（参考 Todo-reminders）
        SettingsSection(title = stringResource(R.string.settings_permissions_section)) {
            PermissionStatusRow(
                title = stringResource(R.string.perm_notifications),
                icon = Icons.Outlined.NotificationsActive,
                granted = alarmStatus.notificationsGranted,
                showTopSeparator = false,
                onClick = { CalendarAlarmScheduler.openNotificationSettings(context) },
            )
            PermissionStatusRow(
                title = stringResource(R.string.perm_exact_alarm),
                icon = Icons.Outlined.Alarm,
                granted = alarmStatus.exactAlarmGranted,
                showTopSeparator = true,
                onClick = { CalendarAlarmScheduler.openExactAlarmSettings(context) },
            )
            PermissionStatusRow(
                title = stringResource(R.string.perm_fullscreen),
                icon = Icons.Outlined.Schedule,
                granted = alarmStatus.fullScreenIntentGranted,
                showTopSeparator = true,
                onClick = { CalendarAlarmScheduler.openFullScreenIntentSettings(context) },
            )
            PermissionStatusRow(
                title = stringResource(R.string.perm_overlay),
                icon = Icons.Outlined.Layers,
                granted = alarmStatus.overlayGranted,
                showTopSeparator = true,
                onClick = { CalendarAlarmScheduler.openOverlaySettings(context) },
            )
            if (alarmStatus.isMiuiDevice) {
                PermissionStatusRow(
                    title = stringResource(R.string.perm_miui),
                    icon = Icons.Outlined.Security,
                    granted = alarmStatus.miuiPermissionsGranted,
                    showTopSeparator = true,
                    onClick = { CalendarAlarmScheduler.openMiuiPermissionSettings(context) },
                )
            }
        }

        // 首选语言与显示外观（参考 Notes，使用 Translate 图标）
        val langController = LocalAppLanguageController.current
        val localeEntries = remember(context) { AppLanguage.entries(context) }
        SettingsSection(title = stringResource(R.string.settings_language_appearance)) {
            GlasmioListRow(
                title = stringResource(R.string.settings_language),
                leading = { SettingsRowIcon(Icons.Outlined.Translate) },
                showTopSeparator = false,
                showDisclosure = false,
                trailing = {
                    GlasmioPopUpButton(
                        selected = langController.current,
                        items = localeEntries,
                        onSelected = { langController.setLanguage(it) },
                        label = { lang ->
                            if (lang.isSystem) stringResource(R.string.language_option_system)
                            else AppLanguage.displayName(context, lang)
                        },
                        tint = colors.secondaryContent,
                    )
                },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_dark_mode),
                leading = { SettingsRowIcon(Icons.Outlined.Palette) },
                showTopSeparator = true,
                showDisclosure = false,
                trailing = {
                    GlasmioPopUpButton(
                        selected = settings.themeMode,
                        items = CalendarThemeMode.entries,
                        onSelected = { settings.themeMode = it },
                        label = { it.localizedLabel() },
                        tint = colors.secondaryContent,
                    )
                },
            )
        }

        // 苹果原生日历核心设置分组
        SettingsSection(title = stringResource(R.string.settings_calendar_options)) {
            GlasmioListRow(
                title = stringResource(R.string.settings_timezone_override),
                leading = { SettingsRowIcon(Icons.Outlined.Public) },
                detail = if (settings.timeZoneOverrideEnabled) settings.overrideTimeZone else stringResource(R.string.alt_cal_off),
                showTopSeparator = false,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.TimeZoneOverride) },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_alternate_calendar),
                leading = { SettingsRowIcon(Icons.Outlined.CalendarMonth) },
                detail = settings.alternateCalendar.localizedLabel(),
                showTopSeparator = true,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.AlternateCalendar) },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_week_numbers),
                showTopSeparator = true,
                showDisclosure = false,
                trailing = {
                    GlasmioSwitch(
                        checked = settings.showWeekNumbers,
                        onCheckedChange = { settings.showWeekNumbers = it },
                    )
                },
                onClick = { settings.showWeekNumbers = !settings.showWeekNumbers },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_week_starts_today),
                showTopSeparator = true,
                showDisclosure = false,
                trailing = {
                    GlasmioSwitch(
                        checked = settings.weekViewStartsOnToday,
                        onCheckedChange = { settings.weekViewStartsOnToday = it },
                    )
                },
                onClick = { settings.weekViewStartsOnToday = !settings.weekViewStartsOnToday },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_show_declined),
                showTopSeparator = true,
                showDisclosure = false,
                trailing = {
                    GlasmioSwitch(
                        checked = settings.showInviteeDeclines,
                        onCheckedChange = {
                            settings.showInviteeDeclines = it
                            repository.showDeclinedEvents = it
                        },
                    )
                },
                onClick = {
                    val next = !settings.showInviteeDeclines
                    settings.showInviteeDeclines = next
                    repository.showDeclinedEvents = next
                },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_sync),
                leading = { SettingsRowIcon(Icons.Outlined.Sync) },
                detail = settings.syncRange.localizedLabel(),
                showTopSeparator = true,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.SyncRange) },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_default_alerts),
                leading = { SettingsRowIcon(Icons.Outlined.NotificationsActive) },
                showTopSeparator = true,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.DefaultAlerts) },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_default_duration),
                leading = { SettingsRowIcon(Icons.Outlined.Schedule) },
                detail = settings.defaultDuration.localizedLabel(),
                showTopSeparator = true,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.NewEventDuration) },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_start_week_on),
                leading = { SettingsRowIcon(Icons.Outlined.EventAvailable) },
                detail = if (settings.startWeekOption == StartWeekOption.SYSTEM) stringResource(R.string.settings_system_setting) else settings.startWeekOption.localizedLabel(),
                showTopSeparator = true,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.StartWeekOn) },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_default_calendar),
                leading = { SettingsRowIcon(Icons.Outlined.CalendarMonth) },
                detail = defaultCalName,
                showTopSeparator = true,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.DefaultCalendar) },
            )
        }

        // 位置建议独立开关卡片
        SettingsSection(title = null) {
            GlasmioListRow(
                title = stringResource(R.string.settings_location_suggestions),
                leading = { SettingsRowIcon(Icons.Outlined.LocationOn) },
                showTopSeparator = false,
                showDisclosure = false,
                trailing = {
                    GlasmioSwitch(
                        checked = settings.locationSuggestionsEnabled,
                        onCheckedChange = { settings.locationSuggestionsEnabled = it },
                    )
                },
                onClick = { settings.locationSuggestionsEnabled = !settings.locationSuggestionsEnabled },
            )
        }

        // 应用（版本、构建号、检查更新与自动检查更新 UI）
        val metadata = remember(context) { CalendarLegalRepository.readAppBuildMetadata(context) }
        val prefs = remember(context) { context.getSharedPreferences("calendar_prefs", Context.MODE_PRIVATE) }
        var autoCheckUpdates by remember { mutableStateOf(prefs.getBoolean("auto_check_updates", true)) }
        var updateStatusText by remember { mutableStateOf("") }
        var isCheckingUpdate by remember { mutableStateOf(false) }
        val updateScope = rememberCoroutineScope()

        SettingsSection(title = stringResource(R.string.settings_app_section)) {
            GlasmioListRow(
                title = stringResource(R.string.settings_version),
                leading = { SettingsRowIcon(Icons.Outlined.Description) },
                detail = metadata.versionName,
                showTopSeparator = false,
                showDisclosure = false,
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_build),
                leading = { SettingsRowIcon(Icons.Outlined.Code) },
                detail = metadata.versionCode.toString(),
                showTopSeparator = true,
                showDisclosure = false,
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_check_updates),
                leading = { SettingsRowIcon(Icons.Outlined.Download) },
                detail = updateStatusText.ifBlank { null },
                showTopSeparator = true,
                showDisclosure = true,
                onClick = {
                    if (!isCheckingUpdate) {
                        isCheckingUpdate = true
                        updateStatusText = checkingUpdatesLabel
                        updateScope.launch {
                            delay(650L)
                            isCheckingUpdate = false
                            updateStatusText = upToDateLabel
                            Toast.makeText(
                                context,
                                context.getString(R.string.settings_up_to_date_toast, metadata.versionName),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_auto_check_updates),
                leading = { SettingsRowIcon(Icons.Outlined.Refresh) },
                showTopSeparator = true,
                showDisclosure = false,
                trailing = {
                    GlasmioSwitch(
                        checked = autoCheckUpdates,
                        onCheckedChange = { checked ->
                            autoCheckUpdates = checked
                            prefs.edit().putBoolean("auto_check_updates", checked).apply()
                        },
                    )
                },
                onClick = {
                    val next = !autoCheckUpdates
                    autoCheckUpdates = next
                    prefs.edit().putBoolean("auto_check_updates", next).apply()
                },
            )
        }

        // 支持（同系列原生应用 + 功能支持情况、开发者、联系方式）
        SettingsSection(title = stringResource(R.string.settings_support_section)) {
            GlasmioListRow(
                title = stringResource(R.string.promo_download_reminders_title),
                subtitle = stringResource(R.string.promo_native_android_subtitle),
                leading = {
                    Image(
                        painter = painterResource(R.drawable.ic_promo_reminders),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(ContinuousRoundedRectangle(9.dp)),
                    )
                },
                showTopSeparator = false,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.RemindersShowcase) },
            )
            GlasmioListRow(
                title = stringResource(R.string.promo_download_notes_title),
                subtitle = stringResource(R.string.promo_native_android_subtitle),
                leading = {
                    Image(
                        painter = painterResource(R.drawable.ic_promo_notes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(ContinuousRoundedRectangle(9.dp)),
                    )
                },
                showTopSeparator = true,
                showDisclosure = true,
                onClick = { companionDownloadApp = CalendarCompanionApp.NOTES },
            )
            GlasmioListRow(
                title = stringResource(R.string.promo_download_photos_title),
                subtitle = stringResource(R.string.promo_native_android_subtitle),
                leading = {
                    Image(
                        painter = painterResource(R.drawable.ic_promo_photos),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(ContinuousRoundedRectangle(9.dp)),
                    )
                },
                showTopSeparator = true,
                showDisclosure = true,
                onClick = { companionDownloadApp = CalendarCompanionApp.PHOTOS },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_feature_support),
                leading = { SettingsRowIcon(Icons.Outlined.Description) },
                showTopSeparator = true,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.SupportMatrix) },
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_developer),
                leading = { SettingsRowIcon(Icons.Outlined.AccountCircle) },
                detail = CalendarAboutConfig.developerName,
                showTopSeparator = true,
                showDisclosure = false,
            )
            GlasmioListRow(
                title = stringResource(R.string.settings_contact),
                leading = { SettingsRowIcon(Icons.Outlined.Email) },
                detail = CalendarAboutConfig.contactEmail,
                showTopSeparator = true,
                showDisclosure = false,
                onClick = { openCalendarEmailIntent(context, CalendarAboutConfig.contactEmail, metadata.appName) },
            )
            if (onReopenOnboarding != null) {
                GlasmioListRow(
                    title = "首次配置引导",
                    leading = { SettingsRowIcon(Icons.Outlined.Refresh) },
                    showTopSeparator = true,
                    showDisclosure = true,
                    onClick = onReopenOnboarding,
                )
            }
        }

        // 法律信息（开源许可证）
        SettingsSection(title = stringResource(R.string.settings_legal_section)) {
            GlasmioListRow(
                title = stringResource(R.string.settings_open_source_licenses),
                leading = { SettingsRowIcon(Icons.Outlined.Description) },
                showTopSeparator = false,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.OpenSourceLicenses) },
            )
        }
    }
    CalendarCompanionDownloadSheet(
        app = companionDownloadApp,
        onDismiss = { companionDownloadApp = null },
    )
}

@Composable
private fun PermissionStatusRow(
    title: String,
    icon: ImageVector,
    granted: Boolean,
    showTopSeparator: Boolean,
    onClick: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    GlasmioListRow(
        title = title,
        leading = {
            SettingsRowIcon(
                imageVector = icon,
                tint = colors.content,
            )
        },
        showTopSeparator = showTopSeparator,
        showDisclosure = true,
        trailing = {
            Text(
                text = stringResource(if (granted) R.string.perm_granted else R.string.perm_enable),
                fontSize = 14.sp,
                fontWeight = if (granted) FontWeight.Normal else FontWeight.Medium,
                color = if (granted) colors.secondaryContent else colors.content,
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun TimeZoneOverridePage(
    settings: CalendarSettingsState,
    onBack: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    CalendarSettingsScaffold(title = stringResource(R.string.settings_timezone_override), onBack = onBack) {
        SettingsSection(title = null) {
            GlasmioListRow(
                title = stringResource(R.string.settings_timezone_override),
                showTopSeparator = false,
                showDisclosure = false,
                trailing = {
                    GlasmioSwitch(
                        checked = settings.timeZoneOverrideEnabled,
                        onCheckedChange = { settings.timeZoneOverrideEnabled = it },
                    )
                },
                onClick = { settings.timeZoneOverrideEnabled = !settings.timeZoneOverrideEnabled },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSection(title = null) {
                GlasmioListRow(
                    title = stringResource(R.string.settings_timezone),
                    showTopSeparator = false,
                    showDisclosure = !settings.timeZoneOverrideEnabled,
                    detail = if (!settings.timeZoneOverrideEnabled) stringResource(R.string.alt_cal_off) else null,
                    trailing = if (settings.timeZoneOverrideEnabled) {
                        {
                            GlasmioPopUpButton(
                                selected = settings.overrideTimeZone,
                                items = COMMON_TIME_ZONES,
                                onSelected = { settings.overrideTimeZone = it },
                                label = { it },
                                tint = colors.secondaryContent,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
            Text(
                text = stringResource(R.string.settings_timezone_desc),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = colors.secondaryContent,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
private fun DefaultAlertsPage(
    settings: CalendarSettingsState,
    onOpenSubpage: (CalendarSettingsSubpage) -> Unit,
    onBack: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    CalendarSettingsScaffold(title = stringResource(R.string.settings_default_alerts), onBack = onBack) {
        SettingsSection(title = null) {
            GlasmioListRow(
                title = stringResource(R.string.alert_birthdays),
                detail = settings.birthdayAlert.localizedLabel(),
                showTopSeparator = false,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.BirthdayAlert) },
            )
            GlasmioListRow(
                title = stringResource(R.string.alert_events),
                detail = settings.eventAlert.localizedLabel(),
                showTopSeparator = true,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.EventAlert) },
            )
            GlasmioListRow(
                title = stringResource(R.string.alert_all_day_events),
                detail = settings.allDayAlert.localizedLabel(),
                showTopSeparator = true,
                showDisclosure = true,
                onClick = { onOpenSubpage(CalendarSettingsSubpage.AllDayAlert) },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSection(title = null) {
                GlasmioListRow(
                    title = stringResource(R.string.settings_time_to_leave),
                    showTopSeparator = false,
                    showDisclosure = false,
                    trailing = {
                        GlasmioSwitch(
                            checked = settings.timeToLeaveEnabled,
                            onCheckedChange = { settings.timeToLeaveEnabled = it },
                        )
                    },
                    onClick = { settings.timeToLeaveEnabled = !settings.timeToLeaveEnabled },
                )
            }
            Text(
                text = stringResource(R.string.settings_time_to_leave_desc),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = colors.secondaryContent,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
private fun StartWeekOnPage(
    settings: CalendarSettingsState,
    onBack: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val explicitDays = listOf(
        StartWeekOption.SUNDAY,
        StartWeekOption.MONDAY,
        StartWeekOption.TUESDAY,
        StartWeekOption.WEDNESDAY,
        StartWeekOption.THURSDAY,
        StartWeekOption.FRIDAY,
        StartWeekOption.SATURDAY,
    )

    CalendarSettingsScaffold(title = stringResource(R.string.settings_start_week_on), onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSection(title = stringResource(R.string.settings_mirror_system)) {
                CheckmarkRow(
                    title = StartWeekOption.SYSTEM.localizedLabel(),
                    selected = settings.startWeekOption == StartWeekOption.SYSTEM,
                    showTopSeparator = false,
                    onClick = { settings.startWeekOption = StartWeekOption.SYSTEM },
                )
            }
            Text(
                text = stringResource(R.string.settings_mirror_system_desc),
                fontSize = 13.sp,
                color = colors.secondaryContent,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSection(title = stringResource(R.string.settings_calendar_only)) {
                explicitDays.forEachIndexed { idx, opt ->
                    CheckmarkRow(
                        title = opt.localizedLabel(),
                        selected = settings.startWeekOption == opt,
                        showTopSeparator = idx > 0,
                        onClick = { settings.startWeekOption = opt },
                    )
                }
            }
            Text(
                text = stringResource(R.string.settings_calendar_only_desc),
                fontSize = 13.sp,
                color = colors.secondaryContent,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
private fun DefaultCalendarPage(
    repository: CalendarRepository,
    settings: CalendarSettingsState,
    onAddCalendar: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val iCloudCalendars = repository.calendars.filter {
        it.group == CalendarSectionGroup.ICLOUD && !it.isReadOnly
    }

    CalendarSettingsScaffold(title = stringResource(R.string.settings_default_calendar), onBack = onBack) {
        Text(
            text = stringResource(R.string.settings_default_calendar_desc),
            fontSize = 13.sp,
            color = colors.secondaryContent,
            modifier = Modifier.padding(horizontal = 12.dp),
        )

        SettingsSection(title = "iCloud") {
            iCloudCalendars.forEachIndexed { idx, cal ->
                GlasmioListRow(
                    title = cal.name,
                    showTopSeparator = idx > 0,
                    showDisclosure = false,
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(cal.color),
                        )
                    },
                    trailing = {
                        if (settings.defaultCalendarId == cal.id) {
                            SfIcon("checkmark", "已选中", size = 18.dp, tint = CalendarPalette.Blue)
                        }
                    },
                    onClick = {
                        settings.defaultCalendarId = cal.id
                        repository.setDefaultCalendar(cal.id)
                    },
                )
            }
        }

        SettingsSection(title = null) {
            GlasmioListRow(
                title = stringResource(R.string.add_calendar),
                leading = {
                    SfIcon("calendar.badge.plus", stringResource(R.string.add_calendar), size = 22.dp, tint = colors.content)
                },
                showTopSeparator = false,
                showDisclosure = false,
                onClick = onAddCalendar,
            )
        }
    }
}

@Composable
private fun <T> SimpleCheckmarkListPage(
    title: String,
    items: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onBack: () -> Unit,
) {
    CalendarSettingsScaffold(title = title, onBack = onBack) {
        SettingsSection(title = null) {
            items.forEachIndexed { index, item ->
                CheckmarkRow(
                    title = label(item),
                    selected = item == selected,
                    showTopSeparator = index > 0,
                    onClick = { onSelect(item) },
                )
            }
        }
    }
}

@Composable
private fun CheckmarkRow(
    title: String,
    selected: Boolean,
    showTopSeparator: Boolean,
    onClick: () -> Unit,
) {
    GlasmioListRow(
        title = title,
        showTopSeparator = showTopSeparator,
        showDisclosure = false,
        trailing = {
            if (selected) {
                SfIcon("checkmark", "已选中", size = 18.dp, tint = CalendarPalette.Blue)
            }
        },
        onClick = onClick,
    )
}

@Composable
private fun CalendarSupportMatrixPage(
    onBack: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val items = remember {
        listOf(
            "年 / 月 / 日三层视图与流畅缩放转场" to "已支持",
            "月视图紧凑 / 叠放 / 详细信息 / 列表四种模式" to "已支持",
            "日视图单日 / 多日 / 列表与拖拽调整时长" to "已支持",
            "Skykeep iCloud 提醒事项双向同步" to "已支持",
            "中国农历、干支年份与初一红线标记" to "已支持",
            "精准闹钟与紧急提醒高优先级响铃" to "已支持",
            "iCloud 日历 CalDAV 同步" to "开发中",
            "应用内自动更新下载与覆盖安装" to "开发中",
        )
    }
    CalendarSettingsScaffold(title = stringResource(R.string.settings_feature_support), onBack = onBack) {
        Text(
            text = "当前版本支持的核心功能与同步能力如下：",
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            color = colors.secondaryContent,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        SettingsSection(title = null) {
            items.forEachIndexed { idx, (feature, status) ->
                GlasmioListRow(
                    title = feature,
                    detail = status,
                    showTopSeparator = idx > 0,
                    showDisclosure = false,
                )
            }
        }
    }
}

@Composable
private fun CalendarOpenSourceLicensesPage(
    onSelectLibrary: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    var libraries by remember { mutableStateOf<List<CalendarLegalLibrary>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(context) {
        CalendarLegalRepository.loadLibraries(context)
            .onSuccess {
                libraries = it
                loadError = null
            }
            .onFailure {
                loadError = it.message ?: "应用资源中缺少许可证文件。"
            }
    }

    CalendarSettingsScaffold(title = stringResource(R.string.settings_open_source_licenses), onBack = onBack) {
        Text(
            text = stringResource(R.string.settings_licenses_intro),
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            color = colors.secondaryContent,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        val err = loadError
        val list = libraries
        if (err != null) {
            SettingsSection(title = null) {
                Text(
                    text = "无法加载许可证信息（$err）。",
                    fontSize = 14.sp,
                    color = CalendarPalette.Red,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else if (list != null) {
            SettingsSection(title = null) {
                list.forEachIndexed { idx, lib ->
                    val metaLine = listOfNotNull(
                        lib.version,
                        lib.authors.takeIf { it.isNotBlank() },
                        lib.licenseName.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    GlasmioListRow(
                        title = lib.name,
                        subtitle = metaLine.takeIf { it.isNotBlank() },
                        showTopSeparator = idx > 0,
                        showDisclosure = true,
                        onClick = { onSelectLibrary(lib.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarLicenseDetailPage(
    libraryId: String,
    onOpenNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    var library by remember(libraryId) { mutableStateOf<CalendarLegalLibrary?>(null) }
    var licenseText by remember(libraryId) { mutableStateOf<String?>(null) }
    var attributionText by remember(libraryId) { mutableStateOf<String?>(null) }
    var errorMessage by remember(libraryId) { mutableStateOf<String?>(null) }

    LaunchedEffect(context, libraryId) {
        CalendarLegalRepository.loadLibraries(context)
            .onSuccess { list ->
                val matched = list.firstOrNull { it.id == libraryId }
                if (matched == null) {
                    errorMessage = "未找到对应的许可证条目。"
                } else {
                    library = matched
                    CalendarLegalRepository.loadAssetText(context, matched.licenseAssetPath)
                        .onSuccess { licenseText = it }
                        .onFailure { errorMessage = it.message ?: "无法读取许可证文本。" }
                    matched.attributionAssetPath?.let { path ->
                        CalendarLegalRepository.loadAssetText(context, path)
                            .onSuccess { attributionText = it }
                    }
                }
            }
            .onFailure { errorMessage = it.message ?: "无法加载许可证信息。" }
    }

    val currentLib = library
    val fullCopyText = remember(currentLib, attributionText, licenseText) {
        buildString {
            if (currentLib != null) {
                appendLine(currentLib.name)
                if (currentLib.copyright.isNotBlank()) appendLine(currentLib.copyright)
                if (currentLib.licenseName.isNotBlank()) appendLine(currentLib.licenseName)
                appendLine()
            }
            attributionText?.let {
                appendLine(it.trim())
                appendLine()
            }
            licenseText?.let { append(it) }
        }.trim()
    }

    CalendarSettingsScaffold(
        title = currentLib?.name ?: stringResource(R.string.settings_open_source_licenses),
        onBack = onBack,
        trailingAction = {
            if (fullCopyText.isNotBlank()) {
                GlasmioIconButton(
                    onClick = { copyCalendarText(context, currentLib?.name ?: "License", fullCopyText) },
                    style = GlassSurfaceStyle.Navigation,
                    size = 46.dp,
                ) {
                    SfIcon("doc.on.doc", stringResource(R.string.settings_copy_license), tint = colors.content, size = 20.dp)
                }
            } else {
                Spacer(Modifier.size(46.dp))
            }
        },
    ) {
        val err = errorMessage
        if (err != null) {
            SettingsSection(title = null) {
                Text(
                    text = "无法加载许可证信息（$err）。",
                    fontSize = 14.sp,
                    color = CalendarPalette.Red,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else if (currentLib != null) {
            SettingsSection(title = null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = currentLib.name,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.content,
                    )
                    if (currentLib.authors.isNotBlank()) {
                        Text(text = currentLib.authors, fontSize = 14.sp, color = colors.secondaryContent)
                    }
                    currentLib.version?.let { ver ->
                        Text(text = "版本: $ver", fontSize = 14.sp, color = colors.secondaryContent)
                    }
                    if (currentLib.licenseName.isNotBlank()) {
                        Text(
                            text = currentLib.licenseName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = CalendarPalette.Blue,
                        )
                    }
                    if (currentLib.copyright.isNotBlank()) {
                        Text(text = currentLib.copyright, fontSize = 12.5.sp, color = colors.secondaryContent)
                    }
                    currentLib.description?.let { desc ->
                        Spacer(Modifier.height(4.dp))
                        Text(text = desc, fontSize = 14.sp, lineHeight = 20.sp, color = colors.content)
                    }
                    if (currentLib.isModified) {
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ContinuousRoundedRectangle(10.dp))
                                .background(CalendarPalette.Blue.copy(alpha = 0.12f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "本应用包含对原始 ${currentLib.name} 源代码的修改。",
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = colors.content,
                            )
                        }
                    }
                }
                currentLib.repositoryUrl?.let { repoUrl ->
                    GlasmioListRow(
                        title = stringResource(R.string.settings_view_source),
                        leading = { SettingsRowIcon(Icons.Outlined.Code) },
                        showTopSeparator = true,
                        showDisclosure = true,
                        onClick = { openCalendarExternalUrl(context, repoUrl) },
                    )
                }
                currentLib.noticeAssetPath?.let {
                    GlasmioListRow(
                        title = stringResource(R.string.settings_third_party_notices),
                        leading = { SettingsRowIcon(Icons.Outlined.Description) },
                        showTopSeparator = true,
                        showDisclosure = true,
                        onClick = { onOpenNotice(currentLib.id) },
                    )
                }
            }

            licenseText?.let { body ->
                SelectionContainer {
                    Text(
                        text = body,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        color = colors.content,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarThirdPartyNoticePage(
    libraryId: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    var noticeText by remember(libraryId) { mutableStateOf<String?>(null) }
    var errorMessage by remember(libraryId) { mutableStateOf<String?>(null) }

    LaunchedEffect(context, libraryId) {
        CalendarLegalRepository.loadLibraries(context)
            .onSuccess { list ->
                val path = list.firstOrNull { it.id == libraryId }?.noticeAssetPath
                if (path == null) {
                    errorMessage = "未找到第三方声明文件。"
                } else {
                    CalendarLegalRepository.loadAssetText(context, path)
                        .onSuccess { noticeText = it }
                        .onFailure { errorMessage = it.message ?: "无法读取第三方声明。" }
                }
            }
            .onFailure { errorMessage = it.message ?: "无法加载许可证信息。" }
    }

    CalendarSettingsScaffold(
        title = stringResource(R.string.settings_third_party_notices),
        onBack = onBack,
        trailingAction = {
            val text = noticeText
            if (!text.isNullOrBlank()) {
                GlasmioIconButton(
                    onClick = { copyCalendarText(context, "Third-Party Notices", text) },
                    style = GlassSurfaceStyle.Navigation,
                    size = 46.dp,
                ) {
                    SfIcon("doc.on.doc", stringResource(R.string.settings_copy_license), tint = colors.content, size = 20.dp)
                }
            } else {
                Spacer(Modifier.size(46.dp))
            }
        },
    ) {
        val err = errorMessage
        if (err != null) {
            SettingsSection(title = null) {
                Text(
                    text = "无法加载声明（$err）。",
                    fontSize = 14.sp,
                    color = CalendarPalette.Red,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            noticeText?.let { body ->
                SelectionContainer {
                    Text(
                        text = body,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        color = colors.content,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                    )
                }
            }
        }
    }
}

private fun copyCalendarText(context: Context, label: String, text: String) {
    if (text.isBlank()) return
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, context.getString(R.string.settings_license_copied), Toast.LENGTH_SHORT).show()
}

private fun openCalendarExternalUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.settings_open_link_error), Toast.LENGTH_SHORT).show()
    }
}

private fun openCalendarEmailIntent(context: Context, email: String, subjectAppName: String) {
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:$email")
        putExtra(Intent.EXTRA_SUBJECT, "$subjectAppName Feedback")
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, context.getString(R.string.settings_no_email_app), Toast.LENGTH_SHORT).show()
    } catch (_: Throwable) {
        Toast.makeText(context, context.getString(R.string.settings_open_link_error), Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun CalendarSettingsScaffold(
    title: String,
    onBack: () -> Unit,
    trailingAction: @Composable () -> Unit = { Spacer(Modifier.size(46.dp)) },
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = GlasmioTheme.colors
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pageBg = colors.groupedBackground
    val scrollState = rememberScrollState()
    val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
    val scrollEdgeProgress by remember(scrollState, blurDistPx) {
        derivedStateOf { (scrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }
    val pageControlBackdrop = rememberCanvasBackdrop(pageBg)

    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            GlasmioBackdropProvider(pageControlBackdrop) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(pageBg),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEdgeContentFade(
                                progress = { scrollEdgeProgress },
                                headerHeight = statusTop + 62.dp,
                                headerTop = statusTop,
                                solidBackgroundColor = pageBg,
                            )
                            .verticalScroll(scrollState)
                            .padding(
                                top = statusTop + 68.dp,
                                bottom = navBottom + 28.dp,
                                start = 16.dp,
                                end = 16.dp,
                            ),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        content = content,
                    )
                }
            }
        },
        overlayContent = {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(statusTop + 92.dp)
                        .progressiveBlurBackdrop(
                            backdrop = LocalGlassBackdrop.current,
                            active = scrollEdgeProgress > 0f,
                            alpha = { scrollEdgeProgress },
                        ),
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(top = statusTop + 8.dp, start = 16.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlasmioIconButton(
                        onClick = onBack,
                        style = GlassSurfaceStyle.Navigation,
                        size = 46.dp,
                    ) {
                        SfIcon("chevron.left", stringResource(R.string.action_back), tint = colors.content, size = 23.dp)
                    }
                    Text(
                        text = title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                    )
                    trailingAction()
                }
            }
        },
    )
}

@Composable
private fun SettingsSection(
    title: String?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = GlasmioTheme.colors
    val cardControlBackdrop = rememberCanvasBackdrop(colors.elevatedBackground)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.secondaryContent,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        GlasmioBackdropProvider(cardControlBackdrop) {
            GlasmioGroupedList(content = content)
        }
    }
}

@Composable
private fun SettingsRowIcon(imageVector: ImageVector, tint: Color = GlasmioTheme.colors.content) {
    Icon(
        imageVector = imageVector,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(22.dp),
    )
}
