package com.moss.calendar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.moss.calendar.data.CalendarDayDisplay
import com.moss.calendar.data.CalendarEventItem
import com.moss.calendar.data.CalendarMonthMode
import com.moss.calendar.data.CalendarReminderItem
import com.moss.calendar.data.CalendarRepository
import com.moss.calendar.data.CalendarViewLevel
import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import com.moss.calendar.sync.CalendarAlarmScheduler
import com.moss.calendar.sync.CalendarEngine
import com.moss.calendar.theme.CalendarTheme
import com.moss.calendar.ui.CalendarHomeCanvas
import com.moss.calendar.ui.CalendarIconResolver
import com.moss.calendar.ui.CalendarSearchOverlay
import com.moss.calendar.ui.CalendarSettingsSheet
import com.moss.calendar.ui.CalendarSettingsState
import com.moss.calendar.ui.CalendarThemeMode
import com.moss.calendar.ui.CalendarsDrawerSheet
import com.moss.calendar.ui.EventDetailSheet
import com.moss.calendar.ui.ICloudAccountSheet
import com.moss.calendar.ui.ICloudCalendarOnboardingPrefs
import com.moss.calendar.ui.ICloudCalendarOnboardingScreen
import com.moss.calendar.ui.InboxSheet
import com.moss.calendar.ui.NewOrEditItemSheet
import com.moss.calendar.ui.ReminderDetailSheet
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var systemUiMode by mutableStateOf<Int?>(null)

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageStore.wrapContext(newBase))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        systemUiMode = newConfig.uiMode
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DynamicCalendarIconManager.syncIcon(this)
        CalendarAlarmScheduler.ensureNotificationChannels(this)
        requestInitialNotificationPermissionIfNeeded()
        enableEdgeToEdge()
        setContent {
            val rawConfig = LocalConfiguration.current
            val effectiveConfig = remember(rawConfig, systemUiMode) {
                Configuration(rawConfig).apply {
                    systemUiMode?.let { uiMode = it }
                }
            }
            var appLanguage by remember { mutableStateOf(AppLanguageStore.load(this)) }
            var showLanguageRestartDialog by remember { mutableStateOf(false) }
            val targetLocale = remember(appLanguage) {
                AppLanguageStore.resolveLocale(appLanguage).also { Locale.setDefault(it) }
            }
            val localizedConfiguration = remember(effectiveConfig, targetLocale) {
                Configuration(effectiveConfig).apply {
                    setLocale(targetLocale)
                    setLocales(LocaleList(targetLocale))
                }
            }
            val localizedContext = remember(this, targetLocale, localizedConfiguration) {
                AppLanguageStore.createLocalizedContext(this, targetLocale, localizedConfiguration)
            }
            val layoutDirection = remember(targetLocale) {
                if (targetLocale.language.equals("ar", ignoreCase = true)) {
                    LayoutDirection.Rtl
                } else {
                    LayoutDirection.Ltr
                }
            }
            val languageController = remember(appLanguage) {
                AppLanguageController(
                    current = appLanguage,
                    setLanguage = { selected, promptRestart ->
                        if (selected != appLanguage) {
                            AppLanguageStore.save(this@MainActivity, selected)
                            Locale.setDefault(AppLanguageStore.resolveLocale(selected))
                            appLanguage = selected
                            if (promptRestart) {
                                showLanguageRestartDialog = true
                            }
                        }
                    },
                )
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfiguration,
                LocalResources provides localizedContext.resources,
                LocalLayoutDirection provides layoutDirection,
                LocalAppLanguageController provides languageController,
            ) {
                CalendarAppRoot(
                    showLanguageRestartDialog = showLanguageRestartDialog,
                    onDismissLanguageRestart = { showLanguageRestartDialog = false },
                    onRestartApp = {
                        showLanguageRestartDialog = false
                        AppLanguageStore.restartApp(this@MainActivity)
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        DynamicCalendarIconManager.syncIcon(this)
    }

    private fun requestInitialNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val prefs = getSharedPreferences("calendar_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("notification_permission_requested_on_launch", false)) {
            prefs.edit().putBoolean("notification_permission_requested_on_launch", true).apply()
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
fun CalendarAppRoot(
    showLanguageRestartDialog: Boolean = false,
    onDismissLanguageRestart: () -> Unit = {},
    onRestartApp: () -> Unit = {},
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val repository = remember { CalendarRepository(appContext) }
    val settings = remember { CalendarSettingsState() }
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (settings.themeMode) {
        CalendarThemeMode.SYSTEM -> systemDark
        CalendarThemeMode.DARK -> true
        CalendarThemeMode.LIGHT -> false
    }
    val rootView = LocalView.current
    LaunchedEffect(darkTheme, rootView) {
        var ctx = context
        while (ctx is android.content.ContextWrapper && ctx !is ComponentActivity) {
            ctx = ctx.baseContext
        }
        val activity = ctx as? ComponentActivity ?: return@LaunchedEffect
        WindowCompat.getInsetsController(activity.window, rootView).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }

    var showingOnboarding by remember {
        val alreadySignedIn = repository.icloudSignedIn ||
            runCatching { CalendarEngine.hasSession(appContext) }.getOrDefault(false)
        mutableStateOf(ICloudCalendarOnboardingPrefs.shouldShow(appContext, alreadySignedIn))
    }

    LaunchedEffect(Unit) {
        repository.restoreICloudSession()
    }

    if (showingOnboarding) {
        CalendarTheme(darkTheme = darkTheme) {
            GlasmioIconProvider(resolver = CalendarIconResolver) {
                ICloudCalendarOnboardingScreen(
                    repository = repository,
                    onFinish = { showingOnboarding = false },
                )
            }
        }
        return
    }

    val yearMonthSaver = remember {
        Saver<YearMonth, String>(
            save = { it.toString() },
            restore = { runCatching { YearMonth.parse(it) }.getOrDefault(YearMonth.now()) },
        )
    }
    val localDateSaver = remember {
        Saver<LocalDate, String>(
            save = { it.toString() },
            restore = { runCatching { LocalDate.parse(it) }.getOrDefault(LocalDate.now()) },
        )
    }
    var viewLevel by rememberSaveable { mutableStateOf(CalendarViewLevel.MONTH) }
    var focusedYearMonth by rememberSaveable(stateSaver = yearMonthSaver) { mutableStateOf(YearMonth.now()) }
    var selectedDate by rememberSaveable(stateSaver = localDateSaver) { mutableStateOf(LocalDate.now()) }
    var monthMode by rememberSaveable { mutableStateOf(CalendarMonthMode.LIST) }
    var dayDisplay by rememberSaveable { mutableStateOf(CalendarDayDisplay.SINGLE_DAY) }

    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showCalendarsDrawer by rememberSaveable { mutableStateOf(false) }
    var showInbox by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showICloudAccount by rememberSaveable { mutableStateOf(false) }

    var showNewItemSheet by remember { mutableStateOf(false) }
    var newItemInitialTime by remember { mutableStateOf<LocalTime?>(null) }
    var editingEvent by remember { mutableStateOf<CalendarEventItem?>(null) }
    var editingReminder by remember { mutableStateOf<CalendarReminderItem?>(null) }
    var pendingEditEvent by remember { mutableStateOf<CalendarEventItem?>(null) }
    var pendingEditReminder by remember { mutableStateOf<CalendarReminderItem?>(null) }
    var activeEventDetail by remember { mutableStateOf<CalendarEventItem?>(null) }
    var activeReminderDetail by remember { mutableStateOf<CalendarReminderItem?>(null) }

    LaunchedEffect(pendingEditEvent) {
        val target = pendingEditEvent ?: return@LaunchedEffect
        delay(180L)
        editingReminder = null
        editingEvent = target
        pendingEditEvent = null
    }
    LaunchedEffect(pendingEditReminder) {
        val target = pendingEditReminder ?: return@LaunchedEffect
        delay(180L)
        editingEvent = null
        editingReminder = target
        pendingEditReminder = null
    }

    val hasOverlayOpen = showSearch || showCalendarsDrawer || showInbox || showSettings ||
        showICloudAccount || showNewItemSheet || editingEvent != null || editingReminder != null ||
        pendingEditEvent != null || pendingEditReminder != null ||
        activeEventDetail != null || activeReminderDetail != null
    BackHandler(enabled = !hasOverlayOpen && viewLevel != CalendarViewLevel.YEAR) {
        viewLevel = when (viewLevel) {
            CalendarViewLevel.DAY -> CalendarViewLevel.MONTH
            CalendarViewLevel.MONTH -> CalendarViewLevel.YEAR
            CalendarViewLevel.YEAR -> CalendarViewLevel.YEAR
        }
    }

    CalendarTheme(darkTheme = darkTheme) {
        val rootBackdrop = rememberCanvasBackdrop(GlasmioTheme.colors.groupedBackground)
        GlasmioIconProvider(resolver = CalendarIconResolver) {
            GlasmioBackdropProvider(rootBackdrop) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CalendarHomeCanvas(
                        repository = repository,
                        viewLevel = viewLevel,
                        focusedYearMonth = focusedYearMonth,
                        selectedDate = selectedDate,
                        monthMode = monthMode,
                        dayDisplay = dayDisplay,
                        showLunarCalendar = settings.showLunarCalendar,
                        showWeekNumbers = settings.showWeekNumbers,
                        firstDayOfWeek = settings.startWeekOption.dayOfWeek,
                        onEnterMonth = { ym ->
                            focusedYearMonth = ym
                            val day = selectedDate.dayOfMonth.coerceAtMost(ym.lengthOfMonth())
                            selectedDate = ym.atDay(day)
                            viewLevel = CalendarViewLevel.MONTH
                        },
                        onOpenDay = { date ->
                            selectedDate = date
                            focusedYearMonth = YearMonth.from(date)
                            viewLevel = CalendarViewLevel.DAY
                        },
                        onBackToYear = { viewLevel = CalendarViewLevel.YEAR },
                        onBackToMonth = { viewLevel = CalendarViewLevel.MONTH },
                        onSelectDate = { date ->
                            selectedDate = date
                            focusedYearMonth = YearMonth.from(date)
                        },
                        onFocusedYearMonthChange = { ym -> focusedYearMonth = ym },
                        onMonthModeChange = { mode -> monthMode = mode },
                        onDayDisplayChange = { display -> dayDisplay = display },
                        onJumpToday = {
                            val today = LocalDate.now()
                            selectedDate = today
                            focusedYearMonth = YearMonth.from(today)
                            if (viewLevel == CalendarViewLevel.YEAR) {
                                viewLevel = CalendarViewLevel.MONTH
                            }
                        },
                        onOpenSearch = { showSearch = true },
                        onOpenNewItem = {
                            editingEvent = null
                            editingReminder = null
                            newItemInitialTime = null
                            showNewItemSheet = true
                        },
                        onCreateEventAt = { date, time ->
                            selectedDate = date
                            focusedYearMonth = YearMonth.from(date)
                            editingEvent = null
                            editingReminder = null
                            newItemInitialTime = time
                            showNewItemSheet = true
                        },
                        onOpenCalendarsDrawer = { showCalendarsDrawer = true },
                        onOpenInbox = { showInbox = true },
                        onOpenSettings = { showSettings = true },
                        onOpenEventDetail = { activeEventDetail = it },
                        onOpenReminderDetail = { activeReminderDetail = it },
                    )

                    CalendarSearchOverlay(
                        visible = showSearch,
                        repository = repository,
                        onDismiss = { showSearch = false },
                        onJumpToday = {
                            val today = LocalDate.now()
                            selectedDate = today
                            focusedYearMonth = YearMonth.from(today)
                            if (viewLevel == CalendarViewLevel.YEAR) {
                                viewLevel = CalendarViewLevel.MONTH
                            }
                            showSearch = false
                        },
                        onOpenEvent = { ev ->
                            showSearch = false
                            activeEventDetail = ev
                        },
                        onOpenReminder = { rem ->
                            showSearch = false
                            activeReminderDetail = rem
                        },
                    )

                    CalendarsDrawerSheet(
                        visible = showCalendarsDrawer,
                        repository = repository,
                        onOpenSettings = { showSettings = true },
                        onDismiss = { showCalendarsDrawer = false },
                    )

                    InboxSheet(
                        visible = showInbox,
                        repository = repository,
                        onDismiss = { showInbox = false },
                    )

                    EventDetailSheet(
                        event = activeEventDetail,
                        repository = repository,
                        onDismiss = { activeEventDetail = null },
                        onEdit = { ev ->
                            activeEventDetail = null
                            pendingEditEvent = ev
                        },
                    )

                    ReminderDetailSheet(
                        reminder = activeReminderDetail,
                        repository = repository,
                        onDismiss = { activeReminderDetail = null },
                        onEdit = { rem ->
                            activeReminderDetail = null
                            pendingEditReminder = rem
                        },
                    )

                    NewOrEditItemSheet(
                        visible = showNewItemSheet || editingEvent != null || editingReminder != null,
                        initialDate = selectedDate,
                        initialStartTime = newItemInitialTime,
                        editingEvent = editingEvent,
                        editingReminder = editingReminder,
                        defaultCalendarId = settings.defaultCalendarId,
                        defaultAlert = settings.eventAlert,
                        defaultDurationMinutes = settings.defaultDuration.minutes,
                        repository = repository,
                        onDismiss = {
                            showNewItemSheet = false
                            newItemInitialTime = null
                            editingEvent = null
                            editingReminder = null
                        },
                    )

                    AnimatedVisibility(
                        visible = showSettings,
                        enter = slideInHorizontally(
                            animationSpec = spring(dampingRatio = 0.90f, stiffness = 380f),
                            initialOffsetX = { it },
                        ) + fadeIn(tween(180)),
                        exit = slideOutHorizontally(
                            animationSpec = spring(dampingRatio = 0.92f, stiffness = 400f),
                            targetOffsetX = { it },
                        ) + fadeOut(tween(140)),
                    ) {
                        CalendarSettingsSheet(
                            repository = repository,
                            settings = settings,
                            onOpenICloudAccount = { showICloudAccount = true },
                            onReopenOnboarding = {
                                showSettings = false
                                showICloudAccount = false
                                showingOnboarding = true
                            },
                            onDismiss = { showSettings = false },
                        )
                    }

                    ICloudAccountSheet(
                        repository = repository,
                        visible = showICloudAccount,
                        onReopenOnboarding = {
                            showSettings = false
                            showICloudAccount = false
                            showingOnboarding = true
                        },
                        onDismiss = { showICloudAccount = false },
                    )

                    if (showLanguageRestartDialog) {
                        GlasmioAlertDialog(
                            visible = true,
                            onDismissRequest = onDismissLanguageRestart,
                            title = stringResource(R.string.language_restart_title),
                            message = stringResource(R.string.language_restart_message),
                            buttons = listOf(
                                GlasmioAlertButtonSpec(
                                    label = stringResource(R.string.language_restart_later),
                                    onClick = onDismissLanguageRestart,
                                    role = GlasmioAlertButtonRole.Cancel,
                                ),
                                GlasmioAlertButtonSpec(
                                    label = stringResource(R.string.language_restart_now),
                                    onClick = onRestartApp,
                                ),
                            ),
                        )
                    }
                }
            }
        }
    }
}
