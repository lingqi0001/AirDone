package com.moss.calendar.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.moss.calendar.sync.CalendarEngine
import com.moss.calendar.sync.IcsSubscriptionSync
import com.moss.calendar.theme.CalendarPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import uniffi.quince_mobile.Born
import uniffi.quince_mobile.Cal
import uniffi.quince_mobile.CalendarWindow
import uniffi.quince_mobile.ChangeKind
import uniffi.quince_mobile.CodeOptions
import uniffi.quince_mobile.DataState
import uniffi.quince_mobile.Ev
import uniffi.quince_mobile.EventExtras
import uniffi.quince_mobile.EventScope
import uniffi.quince_mobile.InboxEntry
import uniffi.quince_mobile.InviteAnswer
import uniffi.quince_mobile.NotSent
import uniffi.quince_mobile.Occasion
import uniffi.quince_mobile.PhoneEvent
import uniffi.quince_mobile.RCounts
import uniffi.quince_mobile.REdit
import uniffi.quince_mobile.RItem
import uniffi.quince_mobile.RList
import uniffi.quince_mobile.RView
import uniffi.quince_mobile.Reopened
import uniffi.quince_mobile.Repeat
import uniffi.quince_mobile.SignIn
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

enum class CalendarViewLevel {
    YEAR,
    MONTH,
    DAY,
}

enum class CalendarMonthMode(val label: String, val systemName: String) {
    COMPACT("紧凑", "square.grid.2x2"),
    STACKED("叠放", "rectangle.stack"),
    DETAILS("详细信息", "rectangle.grid.1x2"),
    LIST("列表", "list.bullet.below.rectangle"),
}

enum class CalendarDayDisplay(val label: String, val systemName: String) {
    SINGLE_DAY("单日", "day.single"),
    MULTI_DAY("多日", "day.multi"),
    LIST("列表", "day.list"),
}

enum class CalendarSectionGroup(val title: String) {
    ICLOUD("iCloud"),
    OTHER("其他"),
}

data class CalendarSource(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val color: Color,
    val group: CalendarSectionGroup = CalendarSectionGroup.ICLOUD,
    val isVisible: Boolean = true,
    val isSubscribed: Boolean = false,
    val isReadOnly: Boolean = false,
    val isRemindersCalendar: Boolean = false,
    val isDefault: Boolean = false,
    val subtitle: String? = null,
    val subscriptionUrl: String? = null,
    val eventAlertsEnabled: Boolean = true,
)

enum class RepeatOption(val label: String) {
    NEVER("永不"),
    DAILY("每天"),
    WEEKLY("每周"),
    BIWEEKLY("每两周"),
    MONTHLY("每月"),
    YEARLY("每年"),
}

enum class AlertOption(val label: String, val minutesBefore: Int?) {
    NONE("无", null),
    AT_TIME("日程开始时", 0),
    MIN_5("5分钟前", 5),
    MIN_10("10分钟前", 10),
    MIN_15("15分钟前", 15),
    MIN_30("30分钟前", 30),
    HOUR_1("1小时前", 60),
    HOUR_2("2小时前", 120),
    DAY_1("1天前", 1440),
    DAY_2("2天前", 2880),
    WEEK_1("1周前", 10080),
}

enum class TravelTimeOption(val label: String, val minutes: Int?) {
    NONE("无", null),
    MIN_5("5分钟", 5),
    MIN_15("15分钟", 15),
    MIN_30("30分钟", 30),
    HOUR_1("1小时", 60),
    HOUR_1_30("1小时30分钟", 90),
    HOUR_2("2小时", 120),
}

data class CalendarEventItem(
    val id: String = UUID.randomUUID().toString(),
    val calendarId: String,
    val title: String,
    val date: LocalDate,
    val startTime: LocalTime = LocalTime.of(16, 0),
    val endTime: LocalTime = LocalTime.of(17, 0),
    val allDay: Boolean = false,
    val repeat: RepeatOption = RepeatOption.NEVER,
    val location: String = "",
    val invitees: List<String> = emptyList(),
    val alert: AlertOption = AlertOption.NONE,
    val travelTime: TravelTimeOption = TravelTimeOption.NONE,
    val notes: String = "",
    val url: String = "",
    val isDeclined: Boolean = false,
    val etag: String? = null,
    val timezone: String? = null,
    val isFree: Boolean = false,
    val isFromICloud: Boolean = false,
)

data class CalendarReminderItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val date: LocalDate,
    val time: LocalTime? = null,
    val hasTime: Boolean = false,
    val isUrgent: Boolean = false,
    val isFlagged: Boolean = false,
    val isCompleted: Boolean = false,
    val listName: String = "提醒事项",
    val listGuid: String? = null,
    val priority: Int = 0,
    val repeat: RepeatOption = RepeatOption.NEVER,
    val isFutureRecurringInstance: Boolean = false,
    val notes: String = "",
    val url: String = "",
    val tags: List<String> = emptyList(),
)

enum class InviteStatus { NEW, ACCEPTED, DECLINED, MAYBE }

data class CalendarInviteItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val organizer: String,
    val date: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val status: InviteStatus = InviteStatus.NEW,
    val eventGuid: String = "",
    val calendarGuid: String? = null,
    val startsAtSec: Long? = null,
    val endsAtSec: Long? = null,
    val allDay: Boolean = false,
    val timezone: String? = null,
)

enum class CalendarSyncState {
    OFFLINE_LOCAL,
    IDLE,
    SYNCING,
    ADP_PAUSED,
    ERROR,
}

data class SyncedReminderList(
    val guid: String,
    val title: String,
)

@Serializable
private data class PersistedStore(
    val calendars: List<PersistedCalendar> = emptyList(),
    val events: List<PersistedEvent> = emptyList(),
    val localReminders: List<PersistedReminder> = emptyList(),
)

@Serializable
private data class PersistedCalendar(
    val id: String,
    val name: String,
    val colorArgb: Int,
    val group: String,
    val isVisible: Boolean = true,
    val isSubscribed: Boolean = false,
    val isReadOnly: Boolean = false,
    val isRemindersCalendar: Boolean = false,
    val isDefault: Boolean = false,
    val subtitle: String? = null,
    val subscriptionUrl: String? = null,
    val eventAlertsEnabled: Boolean = true,
)

@Serializable
private data class PersistedEvent(
    val id: String,
    val calendarId: String,
    val title: String,
    val dateIso: String,
    val startTimeIso: String,
    val endTimeIso: String,
    val allDay: Boolean = false,
    val repeat: String = RepeatOption.NEVER.name,
    val location: String = "",
    val invitees: List<String> = emptyList(),
    val alert: String = AlertOption.NONE.name,
    val travelTime: String = TravelTimeOption.NONE.name,
    val notes: String = "",
    val url: String = "",
    val isDeclined: Boolean = false,
    val etag: String? = null,
    val timezone: String? = null,
    val isFree: Boolean = false,
    val isFromICloud: Boolean = false,
)

@Serializable
private data class PersistedReminder(
    val id: String,
    val title: String,
    val dateIso: String,
    val timeIso: String? = null,
    val hasTime: Boolean = false,
    val isUrgent: Boolean = false,
    val isFlagged: Boolean = false,
    val isCompleted: Boolean = false,
    val listName: String = "提醒事项",
    val listGuid: String? = null,
    val priority: Int = 0,
    val repeat: String = RepeatOption.NEVER.name,
    val notes: String = "",
    val url: String = "",
    val tags: List<String> = emptyList(),
)

/**
 * Unified observable repository for Apple Calendar replica.
 * Persists user calendars/events locally and integrates full Skykeep (`quince-mobile`)
 * Apple Account auth & bidirectional iCloud Calendar + Reminders sync.
 */
class CalendarRepository(private val appContext: Context? = null) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val syncedEventBases = ConcurrentHashMap<String, Ev>()

    val calendars = mutableStateListOf<CalendarSource>()
    val events = mutableStateListOf<CalendarEventItem>()
    val reminders = mutableStateListOf<CalendarReminderItem>()
    val invites = mutableStateListOf<CalendarInviteItem>()
    val syncedReminderLists = mutableStateListOf<SyncedReminderList>()

    var showDeclinedEvents by mutableStateOf(false)
    var showCompletedReminders by mutableStateOf(true)

    // Skykeep iCloud Account & Sync State
    var icloudSignedIn by mutableStateOf(false)
        private set
    var icloudAppleId by mutableStateOf<String?>(null)
        private set
    var syncState by mutableStateOf(CalendarSyncState.OFFLINE_LOCAL)
        private set
    var syncMessage by mutableStateOf<String?>(null)
        private set
    var pendingChanges by mutableIntStateOf(0)
        private set
    var adpPaused by mutableStateOf(false)
        private set
    var lastSyncCompletedAt by mutableStateOf(0L)
        private set
    var refusedChanges by mutableStateOf<List<NotSent>>(emptyList())
        private set
    var accountDisplayName by mutableStateOf<String?>(null)
        private set
    var reminderCounts by mutableStateOf<RCounts?>(null)
        private set

    init {
        loadLocalStore()
        ensureDefaultCalendars()
    }

    private fun storeFile(): File? = appContext?.filesDir?.resolve("calendar_store.json")

    private fun ensureDefaultCalendars() {
        if (calendars.none { !it.isRemindersCalendar }) {
            calendars.add(
                0,
                CalendarSource(
                    id = "cal_personal",
                    name = "个人",
                    color = CalendarPalette.Blue,
                    group = CalendarSectionGroup.ICLOUD,
                ),
            )
        }
        if (calendars.none { it.isRemindersCalendar }) {
            calendars.add(
                CalendarSource(
                    id = "cal_reminders",
                    name = "计划的提醒事项",
                    color = CalendarPalette.Blue,
                    group = CalendarSectionGroup.OTHER,
                    isRemindersCalendar = true,
                ),
            )
        }
    }

    private fun loadLocalStore() {
        val file = storeFile() ?: return
        if (!file.exists()) return
        runCatching {
            val data = json.decodeFromString<PersistedStore>(file.readText())
            calendars.clear()
            calendars.addAll(
                data.calendars.map { c ->
                    CalendarSource(
                        id = c.id,
                        name = c.name,
                        color = Color(c.colorArgb),
                        group = runCatching { CalendarSectionGroup.valueOf(c.group) }.getOrDefault(CalendarSectionGroup.ICLOUD),
                        isVisible = c.isVisible,
                        isSubscribed = c.isSubscribed,
                        isReadOnly = c.isReadOnly,
                        isRemindersCalendar = c.isRemindersCalendar,
                        isDefault = c.isDefault,
                        subtitle = c.subtitle,
                        subscriptionUrl = c.subscriptionUrl,
                        eventAlertsEnabled = c.eventAlertsEnabled,
                    )
                },
            )
            events.clear()
            events.addAll(
                data.events.map { e ->
                    CalendarEventItem(
                        id = e.id,
                        calendarId = e.calendarId,
                        title = e.title,
                        date = LocalDate.parse(e.dateIso),
                        startTime = LocalTime.parse(e.startTimeIso),
                        endTime = LocalTime.parse(e.endTimeIso),
                        allDay = e.allDay,
                        repeat = runCatching { RepeatOption.valueOf(e.repeat) }.getOrDefault(RepeatOption.NEVER),
                        location = e.location,
                        invitees = e.invitees,
                        alert = runCatching { AlertOption.valueOf(e.alert) }.getOrDefault(AlertOption.NONE),
                        travelTime = runCatching { TravelTimeOption.valueOf(e.travelTime) }.getOrDefault(TravelTimeOption.NONE),
                        notes = e.notes,
                        url = e.url,
                        isDeclined = e.isDeclined,
                        etag = e.etag,
                        timezone = e.timezone,
                        isFree = e.isFree,
                        isFromICloud = e.isFromICloud,
                    )
                },
            )
            reminders.clear()
            reminders.addAll(
                data.localReminders.map { r ->
                    CalendarReminderItem(
                        id = r.id,
                        title = r.title,
                        date = LocalDate.parse(r.dateIso),
                        time = r.timeIso?.let { LocalTime.parse(it) },
                        hasTime = r.hasTime,
                        isUrgent = r.isUrgent,
                        isFlagged = r.isFlagged,
                        isCompleted = r.isCompleted,
                        listName = r.listName,
                        listGuid = r.listGuid,
                        priority = r.priority,
                        repeat = runCatching { RepeatOption.valueOf(r.repeat) }.getOrDefault(RepeatOption.NEVER),
                        notes = r.notes,
                        url = r.url,
                        tags = r.tags,
                    )
                },
            )
        }
    }

    private fun saveLocalStore() {
        val file = storeFile() ?: return
        val snapshot = PersistedStore(
            calendars = calendars.map { c ->
                PersistedCalendar(
                    id = c.id,
                    name = c.name,
                    colorArgb = c.color.toArgb(),
                    group = c.group.name,
                    isVisible = c.isVisible,
                    isSubscribed = c.isSubscribed,
                    isReadOnly = c.isReadOnly,
                    isRemindersCalendar = c.isRemindersCalendar,
                    isDefault = c.isDefault,
                    subtitle = c.subtitle,
                    subscriptionUrl = c.subscriptionUrl,
                    eventAlertsEnabled = c.eventAlertsEnabled,
                )
            },
            events = events.map { e ->
                PersistedEvent(
                    id = e.id,
                    calendarId = e.calendarId,
                    title = e.title,
                    dateIso = e.date.toString(),
                    startTimeIso = e.startTime.toString(),
                    endTimeIso = e.endTime.toString(),
                    allDay = e.allDay,
                    repeat = e.repeat.name,
                    location = e.location,
                    invitees = e.invitees,
                    alert = e.alert.name,
                    travelTime = e.travelTime.name,
                    notes = e.notes,
                    url = e.url,
                    isDeclined = e.isDeclined,
                    etag = e.etag,
                    timezone = e.timezone,
                    isFree = e.isFree,
                    isFromICloud = e.isFromICloud,
                )
            },
            localReminders = if (icloudSignedIn) emptyList() else reminders.map { r ->
                PersistedReminder(
                    id = r.id,
                    title = r.title,
                    dateIso = r.date.toString(),
                    timeIso = r.time?.toString(),
                    hasTime = r.hasTime,
                    isUrgent = r.isUrgent,
                    isFlagged = r.isFlagged,
                    isCompleted = r.isCompleted,
                    listName = r.listName,
                    listGuid = r.listGuid,
                    priority = r.priority,
                    repeat = r.repeat.name,
                    notes = r.notes,
                    url = r.url,
                    tags = r.tags,
                )
            },
        )
        scope.launch(Dispatchers.IO) {
            runCatching {
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(json.encodeToString(snapshot))
                tmp.renameTo(file)
            }
        }
    }

    // ────────────────────────── Skykeep iCloud Auth & Sync ──────────────────────────

    fun restoreICloudSession() {
        val ctx = appContext ?: return
        scope.launch {
            val hasSession = withContext(Dispatchers.IO) { CalendarEngine.hasSession(ctx) }
            if (!hasSession) {
                icloudSignedIn = false
                icloudAppleId = null
                syncState = CalendarSyncState.OFFLINE_LOCAL
                return@launch
            }
            val reopened = withContext(Dispatchers.IO) { runCatching { CalendarEngine.reopen(ctx) }.getOrNull() }
            if (reopened == Reopened.LIBRARY) {
                icloudSignedIn = true
                icloudAppleId = withContext(Dispatchers.IO) { runCatching { CalendarEngine.account(ctx).appleId() }.getOrNull() }
                syncState = CalendarSyncState.IDLE
                refreshFromEngineLocalCache()
                syncICloud()
            } else {
                icloudSignedIn = false
                icloudAppleId = null
                syncState = CalendarSyncState.OFFLINE_LOCAL
            }
        }
    }

    suspend fun signInICloud(appleId: String, password: String): SignIn {
        val ctx = appContext ?: error("App context unavailable")
        val result = withContext(Dispatchers.IO) {
            CalendarEngine.account(ctx).signIn(appleId.trim(), password)
        }
        if (result == SignIn.COMPLETE) {
            icloudSignedIn = true
            icloudAppleId = withContext(Dispatchers.IO) { runCatching { CalendarEngine.account(ctx).appleId() }.getOrNull() } ?: appleId.trim()
            syncState = CalendarSyncState.IDLE
            syncICloud()
        }
        return result
    }

    suspend fun codeOptions(): CodeOptions {
        val ctx = appContext ?: error("App context unavailable")
        return withContext(Dispatchers.IO) { CalendarEngine.account(ctx).codeOptions() }
    }

    suspend fun sendSmsCode(phoneId: ULong) {
        val ctx = appContext ?: error("App context unavailable")
        withContext(Dispatchers.IO) { CalendarEngine.account(ctx).sendSms(phoneId) }
    }

    suspend fun resendTwoFactorToDevices() {
        val ctx = appContext ?: error("App context unavailable")
        withContext(Dispatchers.IO) { CalendarEngine.resendToDevices(ctx) }
    }

    suspend fun submitTwoFactorCode(code: String) {
        val ctx = appContext ?: error("App context unavailable")
        withContext(Dispatchers.IO) { CalendarEngine.account(ctx).submitCode(code.trim()) }
        icloudSignedIn = true
        icloudAppleId = withContext(Dispatchers.IO) { runCatching { CalendarEngine.account(ctx).appleId() }.getOrNull() }
        syncState = CalendarSyncState.IDLE
        syncICloud()
    }

    suspend fun submitSmsCode(phoneId: ULong, code: String) {
        val ctx = appContext ?: error("App context unavailable")
        withContext(Dispatchers.IO) { CalendarEngine.account(ctx).submitSmsCode(phoneId, code.trim()) }
        icloudSignedIn = true
        icloudAppleId = withContext(Dispatchers.IO) { runCatching { CalendarEngine.account(ctx).appleId() }.getOrNull() }
        syncState = CalendarSyncState.IDLE
        syncICloud()
    }

    fun requestDataAccessApproval() {
        val ctx = appContext ?: return
        scope.launch {
            syncState = CalendarSyncState.SYNCING
            val standing = withContext(Dispatchers.IO) {
                runCatching { CalendarEngine.dataAccessAsk(ctx) }.getOrNull()
            }
            if (standing?.state == DataState.OPEN) {
                adpPaused = false
                syncICloud()
            } else {
                adpPaused = true
                syncState = CalendarSyncState.ADP_PAUSED
                syncMessage = standing?.problem ?: "请在受信任的 Apple 设备上批准访问"
            }
        }
    }

    private data class SyncBundle(
        val remindersPaused: Boolean,
        val remindersRefused: String?,
        val reminderLists: List<RList>,
        val reminderCounts: RCounts?,
        val dueReminders: List<RItem>,
        val calendarWindow: CalendarWindow?,
        val calendarError: String?,
        val inboxEntries: List<InboxEntry>?,
        val unsentChanges: Int,
        val refusedChanges: List<NotSent>,
        val profileName: String?,
    )

    fun syncICloud() {
        syncSubscribedCalendars()
        val ctx = appContext ?: return
        if (!icloudSignedIn || syncState == CalendarSyncState.SYNCING) return
        syncState = CalendarSyncState.SYNCING
        syncMessage = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val account = CalendarEngine.account(ctx)
                    val zone = ZoneId.systemDefault()
                    val today = LocalDate.now()

                    val remResult = runCatching { account.remindersSync() }.getOrNull()
                    val lists = runCatching { account.reminderLists() }.getOrDefault(emptyList())
                    val fromSec = today.minusYears(2).atStartOfDay(zone).toEpochSecond()
                    val toSec = today.plusYears(5).atStartOfDay(zone).toEpochSecond()
                    val dueItems = runCatching { account.remindersDueBetween(fromSec, toSec) }.getOrDefault(emptyList())

                    val calFrom = today.minusDays(180).toString()
                    val calTo = today.plusDays(365).toString()
                    val tz = zone.id
                    var calError: String? = null
                    val calWindow = runCatching {
                        account.calendarWindow(calFrom, calTo, tz)
                    }.onFailure { err ->
                        calError = err.message
                    }.getOrNull()

                    val inbox = runCatching {
                        account.calendarInbox(today.minusDays(90).toString(), calTo, tz)
                    }.getOrNull()

                    val unsent = CalendarEngine.unsentChanges(ctx)
                    val refused = CalendarEngine.outboxRefused(ctx)
                    val counts = runCatching { account.reminderCounts() }.getOrNull()
                    val profile = CalendarEngine.accountProfile(ctx)
                    SyncBundle(
                        remindersPaused = remResult?.paused ?: false,
                        remindersRefused = remResult?.refused?.firstOrNull(),
                        reminderLists = lists,
                        reminderCounts = counts,
                        dueReminders = dueItems,
                        calendarWindow = calWindow,
                        calendarError = calError,
                        inboxEntries = inbox,
                        unsentChanges = unsent,
                        refusedChanges = refused,
                        profileName = profile?.name?.takeIf { it.isNotBlank() },
                    )
                }
            }.onSuccess { bundle ->
                pendingChanges = bundle.unsentChanges
                refusedChanges = bundle.refusedChanges
                accountDisplayName = bundle.profileName ?: accountDisplayName
                reminderCounts = bundle.reminderCounts
                adpPaused = bundle.remindersPaused
                applyEngineReminders(bundle.reminderLists, bundle.dueReminders)
                bundle.calendarWindow?.let { applyEngineCalendarWindow(it) }
                bundle.inboxEntries?.let { applyEngineInbox(it) }
                lastSyncCompletedAt = System.currentTimeMillis()
                syncState = when {
                    bundle.remindersPaused -> CalendarSyncState.ADP_PAUSED
                    bundle.calendarWindow == null && bundle.calendarError != null -> CalendarSyncState.ERROR
                    else -> CalendarSyncState.IDLE
                }
                syncMessage = bundle.remindersRefused ?: bundle.calendarError
            }.onFailure { err ->
                syncState = CalendarSyncState.ERROR
                syncMessage = err.message ?: "同步失败"
            }
        }
    }

    fun signOutICloud() {
        val ctx = appContext ?: return
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching { CalendarEngine.account(ctx).forgetAccount() }
                runCatching { CalendarEngine.account(ctx).signOut() }
            }
            icloudSignedIn = false
            icloudAppleId = null
            adpPaused = false
            pendingChanges = 0
            refusedChanges = emptyList()
            accountDisplayName = null
            reminderCounts = null
            syncMessage = null
            syncState = CalendarSyncState.OFFLINE_LOCAL
            syncedEventBases.clear()
            syncedReminderLists.clear()
            reminders.clear()
            invites.clear()
            events.removeAll { it.isFromICloud }
            calendars.removeAll { it.group == CalendarSectionGroup.ICLOUD && !it.isSubscribed }
            ensureDefaultCalendars()
            saveLocalStore()
        }
    }

    private fun refreshFromEngineLocalCache() {
        val ctx = appContext ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val account = CalendarEngine.account(ctx)
                    val lists = account.reminderLists()
                    val fromSec = LocalDate.now().minusYears(2).atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
                    val toSec = LocalDate.now().plusYears(5).atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
                    lists to account.remindersDueBetween(fromSec, toSec)
                }
            }.onSuccess { (lists, dueItems) ->
                applyEngineReminders(lists, dueItems)
            }
        }
    }

    private fun applyEngineCalendarWindow(window: CalendarWindow) {
        val existingById = calendars.associateBy { it.id }
        val localOtherCalendars = calendars.filter {
            it.isRemindersCalendar || it.isSubscribed || it.group == CalendarSectionGroup.OTHER
        }

        val syncedCalendars = window.calendars.map { cal ->
            val existing = existingById[cal.guid]
            CalendarSource(
                id = cal.guid,
                name = cal.title,
                color = parseHexColor(cal.colour) ?: existing?.color ?: CalendarPalette.Blue,
                group = if (cal.writable) CalendarSectionGroup.ICLOUD else CalendarSectionGroup.OTHER,
                isVisible = existing?.isVisible ?: true,
                isSubscribed = !cal.writable,
                isReadOnly = !cal.writable,
                isRemindersCalendar = false,
                isDefault = cal.isDefault,
                subtitle = if (!cal.writable) "只读" else null,
                eventAlertsEnabled = existing?.eventAlertsEnabled ?: true,
            )
        }

        val syncedCalIds = syncedCalendars.map { it.id }.toSet()
        calendars.clear()
        calendars.addAll(syncedCalendars)
        localOtherCalendars.forEach { localCal ->
            if (localCal.id !in syncedCalIds) {
                calendars.add(localCal)
            }
        }
        ensureDefaultCalendars()

        syncedEventBases.clear()
        val systemZone = ZoneId.systemDefault()
        val syncedEvents = window.events.map { ev ->
            syncedEventBases[ev.guid] = ev
            val eventZone = ev.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: systemZone
            val startZdt = Instant.ofEpochSecond(ev.startsAt).atZone(eventZone)
            val endZdt = Instant.ofEpochSecond(ev.endsAt).atZone(eventZone)
            val startDate = startZdt.toLocalDate()
            val startTime = if (ev.allDay) LocalTime.MIDNIGHT else startZdt.toLocalTime()
            val endTime = if (ev.allDay) {
                LocalTime.of(23, 59)
            } else if (endZdt.toLocalDate() == startDate && endZdt.toLocalTime().isAfter(startTime)) {
                endZdt.toLocalTime()
            } else {
                startTime.plusHours(1)
            }
            val alertMinutes = window.alerts[ev.guid]?.firstOrNull()
            CalendarEventItem(
                id = ev.guid,
                calendarId = ev.calendarGuid,
                title = ev.title,
                date = startDate,
                startTime = startTime,
                endTime = endTime,
                allDay = ev.allDay,
                repeat = RepeatOption.NEVER, // calendarWindow already expands recurring occurrences
                location = ev.location.orEmpty(),
                alert = alertOptionFromMinutes(alertMinutes),
                notes = ev.notes.orEmpty(),
                url = ev.url.orEmpty(),
                etag = ev.etag,
                timezone = ev.timezone,
                isFromICloud = true,
            )
        }

        val localOnlyEvents = events.filter { !it.isFromICloud && it.calendarId !in syncedCalIds }
        events.clear()
        events.addAll(syncedEvents)
        events.addAll(localOnlyEvents)
        saveLocalStore()
    }

    private fun applyEngineInbox(entries: List<InboxEntry>) {
        val systemZone = ZoneId.systemDefault()
        val mapped = entries.map { entry ->
            val zone = entry.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: systemZone
            val startSec = entry.startsAt ?: entry.at
            val endSec = entry.endsAt ?: (startSec + 3600L)
            val startZdt = Instant.ofEpochSecond(startSec).atZone(zone)
            val endZdt = Instant.ofEpochSecond(endSec).atZone(zone)
            val status = when (entry.answer?.uppercase()) {
                "ACCEPTED" -> InviteStatus.ACCEPTED
                "DECLINED" -> InviteStatus.DECLINED
                "TENTATIVE" -> InviteStatus.MAYBE
                else -> InviteStatus.NEW
            }
            CalendarInviteItem(
                id = entry.guid,
                title = entry.title.ifBlank { "日程邀请" },
                organizer = entry.from?.takeIf { it.isNotBlank() }
                    ?: entry.fromEmail?.takeIf { it.isNotBlank() }
                    ?: "iCloud",
                date = startZdt.toLocalDate(),
                startTime = if (entry.allDay) LocalTime.MIDNIGHT else startZdt.toLocalTime(),
                endTime = if (entry.allDay) LocalTime.of(23, 59) else endZdt.toLocalTime(),
                status = status,
                eventGuid = entry.eventGuid,
                calendarGuid = entry.calendarGuid,
                startsAtSec = entry.startsAt,
                endsAtSec = entry.endsAt,
                allDay = entry.allDay,
                timezone = entry.timezone,
            )
        }
        invites.clear()
        invites.addAll(mapped)
    }

    private fun applyEngineReminders(lists: List<RList>, dueItems: List<RItem>) {
        val listMap = lists.associateBy { it.guid }
        syncedReminderLists.clear()
        syncedReminderLists.addAll(lists.map { SyncedReminderList(it.guid, it.title) })

        val zone = ZoneId.systemDefault()
        val mapped = dueItems.mapNotNull { item ->
            val dueSec = item.dueAt ?: return@mapNotNull null
            val zdt = Instant.ofEpochSecond(dueSec).atZone(zone)
            CalendarReminderItem(
                id = item.guid,
                title = item.title,
                date = zdt.toLocalDate(),
                time = if (item.allDay) null else zdt.toLocalTime(),
                hasTime = !item.allDay,
                isUrgent = false,
                isFlagged = item.flagged,
                isCompleted = item.completedAt != null,
                listName = listMap[item.listGuid]?.title ?: "提醒事项",
                listGuid = item.listGuid,
                priority = when (item.priority.toInt()) {
                    1 -> 3
                    5 -> 2
                    9 -> 1
                    else -> 0
                },
                repeat = if (item.repeats) RepeatOption.DAILY else RepeatOption.NEVER,
                notes = item.notes.orEmpty(),
            )
        }
        reminders.clear()
        reminders.addAll(mapped)
    }

    // ────────────────────────── Calendars, Events & Reminders CRUD ──────────────────────────

    fun calendarById(id: String): CalendarSource? = calendars.firstOrNull { it.id == id }

    fun toggleCalendarVisibility(id: String) {
        val idx = calendars.indexOfFirst { it.id == id }
        if (idx >= 0) {
            calendars[idx] = calendars[idx].copy(isVisible = !calendars[idx].isVisible)
            saveLocalStore()
        }
    }

    fun syncSubscribedCalendars() {
        val subscribed = calendars.filter {
            it.isSubscribed && IcsSubscriptionSync.normalizeUrl(it.subscriptionUrl.orEmpty()) != null
        }
        subscribed.forEach { syncSubscribedCalendar(it) }
    }

    fun syncSubscribedCalendar(cal: CalendarSource) {
        val rawUrl = cal.subscriptionUrl ?: return
        val normalized = IcsSubscriptionSync.normalizeUrl(rawUrl) ?: return
        val calId = cal.id
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    IcsSubscriptionSync.fetchAndParse(calId, normalized)
                }
            }.onSuccess { fetched ->
                val idx = calendars.indexOfFirst { it.id == calId }
                if (idx < 0) return@onSuccess
                events.removeAll { it.calendarId == calId }
                events.addAll(fetched)
                calendars[idx] = calendars[idx].copy(
                    subtitle = "已订阅",
                    subscriptionUrl = normalized,
                )
                saveLocalStore()
            }.onFailure { err ->
                val idx = calendars.indexOfFirst { it.id == calId }
                if (idx >= 0) {
                    calendars[idx] = calendars[idx].copy(
                        subtitle = err.message ?: "订阅更新失败",
                    )
                    saveLocalStore()
                }
            }
        }
    }

    fun updateCalendar(updated: CalendarSource) {
        val idx = calendars.indexOfFirst { it.id == updated.id }
        val previousUrl = if (idx >= 0) calendars[idx].subscriptionUrl else null
        if (idx >= 0) {
            calendars[idx] = updated
            saveLocalStore()
        }
        if (updated.isSubscribed && updated.subscriptionUrl != previousUrl) {
            syncSubscribedCalendar(updated)
        }
        if (icloudSignedIn && appContext != null &&
            updated.group == CalendarSectionGroup.ICLOUD &&
            !updated.isSubscribed &&
            !updated.isReadOnly &&
            !updated.isRemindersCalendar
        ) {
            val ctx = appContext
            scope.launch(Dispatchers.IO) {
                runCatching {
                    CalendarEngine.account(ctx).calendarUpdate(
                        guid = updated.id,
                        title = updated.name,
                        colour = colorToHex(updated.color),
                    )
                }
            }
        }
    }

    fun addCalendar(cal: CalendarSource) {
        calendars.add(cal)
        saveLocalStore()
        if (cal.isSubscribed && IcsSubscriptionSync.normalizeUrl(cal.subscriptionUrl.orEmpty()) != null) {
            syncSubscribedCalendar(cal)
        }
        if (icloudSignedIn && appContext != null &&
            cal.group == CalendarSectionGroup.ICLOUD &&
            !cal.isSubscribed &&
            !cal.isRemindersCalendar
        ) {
            val ctx = appContext
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val createdGuid = CalendarEngine.account(ctx).calendarCreate(
                        title = cal.name,
                        colour = colorToHex(cal.color),
                    )
                    withContext(Dispatchers.Main) {
                        val idx = calendars.indexOfFirst { it.id == cal.id }
                        if (idx >= 0) {
                            calendars[idx] = calendars[idx].copy(id = createdGuid)
                            saveLocalStore()
                        }
                    }
                }
            }
        }
    }

    fun deleteCalendar(id: String) {
        val target = calendars.firstOrNull { it.id == id }
        calendars.removeAll { it.id == id }
        events.removeAll { it.calendarId == id }
        ensureDefaultCalendars()
        saveLocalStore()
        if (icloudSignedIn && appContext != null &&
            target != null &&
            target.group == CalendarSectionGroup.ICLOUD &&
            !target.isSubscribed &&
            !target.isReadOnly &&
            !target.isRemindersCalendar
        ) {
            val ctx = appContext
            scope.launch(Dispatchers.IO) {
                runCatching {
                    CalendarEngine.account(ctx).calendarDelete(id)
                }
            }
        }
    }

    fun addEvent(event: CalendarEventItem) {
        val targetCal = calendarById(event.calendarId)
        val shouldSync = icloudSignedIn && appContext != null &&
            targetCal != null &&
            !targetCal.isSubscribed &&
            !targetCal.isReadOnly &&
            !targetCal.isRemindersCalendar
        val itemToStore = event.copy(isFromICloud = shouldSync)
        events.add(itemToStore)
        saveLocalStore()

        if (shouldSync && appContext != null) {
            val ctx = appContext
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val ev = itemToStore.toUniffiEv()
                    val sent = CalendarEngine.account(ctx).calendarSend(
                        listOf(
                            PhoneEvent(
                                kind = ChangeKind.CREATE,
                                guid = itemToStore.id,
                                event = ev,
                                base = null,
                                repeat = itemToStore.repeat.toUniffiRepeat(),
                                baseHasUrl = true,
                                alerts = itemToStore.alert.toAlertMinutesList(),
                                repeatChanged = itemToStore.repeat != RepeatOption.NEVER,
                                scope = null,
                                urlChanged = itemToStore.url.isNotBlank(),
                                free = itemToStore.isFree,
                            ),
                        ),
                    )
                    val kept = sent.kept.firstOrNull()
                    if (kept != null) {
                        syncedEventBases[kept.guid] = kept
                        withContext(Dispatchers.Main) {
                            val idx = events.indexOfFirst { it.id == itemToStore.id }
                            if (idx >= 0) {
                                events[idx] = events[idx].copy(
                                    id = kept.guid,
                                    etag = kept.etag,
                                    timezone = kept.timezone,
                                    isFromICloud = true,
                                )
                                saveLocalStore()
                            }
                        }
                    }
                }
            }
        }
    }

    fun updateEvent(updated: CalendarEventItem) {
        val idx = events.indexOfFirst { it.id == updated.id }
        if (idx >= 0) {
            events[idx] = updated
            saveLocalStore()
        }
        val targetCal = calendarById(updated.calendarId)
        val shouldSync = icloudSignedIn && appContext != null &&
            targetCal != null &&
            !targetCal.isSubscribed &&
            !targetCal.isReadOnly &&
            !targetCal.isRemindersCalendar
        if (shouldSync && appContext != null) {
            val ctx = appContext
            val base = syncedEventBases[updated.id]
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val ev = updated.toUniffiEv()
                    val sent = CalendarEngine.account(ctx).calendarSend(
                        listOf(
                            PhoneEvent(
                                kind = if (base != null) ChangeKind.UPDATE else ChangeKind.CREATE,
                                guid = updated.id,
                                event = ev,
                                base = base,
                                repeat = updated.repeat.toUniffiRepeat(),
                                baseHasUrl = true,
                                alerts = updated.alert.toAlertMinutesList(),
                                repeatChanged = updated.repeat != RepeatOption.NEVER,
                                scope = if (base != null) EventScope.THIS else null,
                                urlChanged = true,
                                free = updated.isFree,
                            ),
                        ),
                    )
                    val kept = sent.kept.firstOrNull()
                    if (kept != null) {
                        syncedEventBases[kept.guid] = kept
                        withContext(Dispatchers.Main) {
                            val curIdx = events.indexOfFirst { it.id == updated.id }
                            if (curIdx >= 0) {
                                events[curIdx] = events[curIdx].copy(
                                    etag = kept.etag,
                                    timezone = kept.timezone,
                                    isFromICloud = true,
                                )
                                saveLocalStore()
                            }
                        }
                    }
                }
            }
        }
    }

    fun deleteEvent(id: String) {
        val base = syncedEventBases.remove(id)
        events.removeAll { it.id == id }
        saveLocalStore()
        if (icloudSignedIn && appContext != null && base != null) {
            val ctx = appContext
            scope.launch(Dispatchers.IO) {
                runCatching {
                    CalendarEngine.account(ctx).calendarSend(
                        listOf(
                            PhoneEvent(
                                kind = ChangeKind.DELETE,
                                guid = id,
                                event = null,
                                base = base,
                                repeat = null,
                                baseHasUrl = true,
                                alerts = null,
                                repeatChanged = false,
                                scope = EventScope.THIS,
                                urlChanged = false,
                                free = null,
                            ),
                        ),
                    )
                }
            }
        }
    }

    fun setDefaultCalendar(calendarId: String) {
        calendars.forEachIndexed { i, cal ->
            val shouldBeDefault = cal.id == calendarId
            if (cal.isDefault != shouldBeDefault) {
                calendars[i] = cal.copy(isDefault = shouldBeDefault)
            }
        }
        saveLocalStore()
        val target = calendarById(calendarId) ?: return
        if (icloudSignedIn && appContext != null &&
            target.group == CalendarSectionGroup.ICLOUD &&
            !target.isSubscribed &&
            !target.isReadOnly &&
            !target.isRemindersCalendar
        ) {
            val ctx = appContext
            scope.launch(Dispatchers.IO) {
                runCatching { CalendarEngine.account(ctx).calendarSetDefault(calendarId) }
            }
        }
    }

    fun dismissInvite(invite: CalendarInviteItem) {
        invites.removeAll { it.id == invite.id }
        if (icloudSignedIn && appContext != null) {
            val ctx = appContext
            val dayIso = invite.date.toString()
            scope.launch(Dispatchers.IO) {
                runCatching { CalendarEngine.account(ctx).calendarDismissInbox(invite.id, dayIso) }
            }
        }
    }

    suspend fun loadEventExtras(event: CalendarEventItem): EventExtras? {
        val ctx = appContext ?: return null
        if (!icloudSignedIn || !event.isFromICloud) return null
        val ev = syncedEventBases[event.id] ?: event.toUniffiEv()
        return withContext(Dispatchers.IO) {
            runCatching { CalendarEngine.account(ctx).eventExtras(ev) }.getOrNull()
        }
    }

    suspend fun loadHolidays(locale: String, from: LocalDate, to: LocalDate): List<Occasion> {
        val ctx = appContext ?: return emptyList()
        return withContext(Dispatchers.IO) {
            runCatching {
                CalendarEngine.account(ctx).holidaysBetween(locale, from.toString(), to.toString())
            }.getOrDefault(emptyList())
        }
    }

    suspend fun loadBirthdays(people: List<Born>, from: LocalDate, to: LocalDate): List<Occasion> {
        val ctx = appContext ?: return emptyList()
        if (people.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            runCatching {
                CalendarEngine.account(ctx).birthdaysBetween(people, from.toString(), to.toString())
            }.getOrDefault(emptyList())
        }
    }

    fun resendRefusedChange(id: Long) {
        val ctx = appContext ?: return
        scope.launch {
            withContext(Dispatchers.IO) { CalendarEngine.outboxResend(ctx, id) }
            refusedChanges = withContext(Dispatchers.IO) { CalendarEngine.outboxRefused(ctx) }
            syncICloud()
        }
    }

    fun discardRefusedChange(id: Long) {
        val ctx = appContext ?: return
        scope.launch {
            withContext(Dispatchers.IO) { CalendarEngine.outboxDiscard(ctx, id) }
            refusedChanges = withContext(Dispatchers.IO) { CalendarEngine.outboxRefused(ctx) }
        }
    }

    fun createReminderList(title: String) {
        val ctx = appContext ?: return
        val clean = title.trim().ifEmpty { return }
        if (!icloudSignedIn) return
        scope.launch(Dispatchers.IO) {
            runCatching { CalendarEngine.account(ctx).reminderListCreate(clean) }
            withContext(Dispatchers.Main) { syncICloud() }
        }
    }

    fun renameReminderList(guid: String, title: String) {
        val ctx = appContext ?: return
        val clean = title.trim().ifEmpty { return }
        if (!icloudSignedIn) return
        scope.launch(Dispatchers.IO) {
            runCatching { CalendarEngine.account(ctx).reminderListRename(guid, clean) }
            withContext(Dispatchers.Main) { syncICloud() }
        }
    }

    fun recolorReminderList(guid: String, colourHex: String) {
        val ctx = appContext ?: return
        if (!icloudSignedIn) return
        scope.launch(Dispatchers.IO) {
            runCatching { CalendarEngine.account(ctx).reminderListColour(guid, colourHex) }
            withContext(Dispatchers.Main) { syncICloud() }
        }
    }

    fun deleteReminderList(guid: String) {
        val ctx = appContext ?: return
        if (!icloudSignedIn) return
        scope.launch(Dispatchers.IO) {
            runCatching { CalendarEngine.account(ctx).reminderListDelete(guid) }
            withContext(Dispatchers.Main) { syncICloud() }
        }
    }

    fun undeleteReminder(guid: String) {
        val ctx = appContext ?: return
        if (!icloudSignedIn) return
        scope.launch(Dispatchers.IO) {
            runCatching { CalendarEngine.account(ctx).reminderUndelete(guid) }
            withContext(Dispatchers.Main) { syncICloud() }
        }
    }

    suspend fun loadRemindersByView(view: RView): List<RItem> {
        val ctx = appContext ?: return emptyList()
        if (!icloudSignedIn) return emptyList()
        return withContext(Dispatchers.IO) {
            runCatching { CalendarEngine.account(ctx).reminders(view) }.getOrDefault(emptyList())
        }
    }

    fun respondToInvite(invite: CalendarInviteItem, newStatus: InviteStatus) {
        val idx = invites.indexOfFirst { it.id == invite.id }
        if (idx >= 0) {
            invites[idx] = invites[idx].copy(status = newStatus)
        }
        val answer = when (newStatus) {
            InviteStatus.ACCEPTED -> InviteAnswer.ACCEPTED
            InviteStatus.DECLINED -> InviteAnswer.DECLINED
            InviteStatus.MAYBE -> InviteAnswer.TENTATIVE
            InviteStatus.NEW -> return
        }
        if (icloudSignedIn && appContext != null && invite.eventGuid.isNotBlank()) {
            val ctx = appContext
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val zone = invite.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
                    val ev = syncedEventBases[invite.eventGuid] ?: Ev(
                        guid = invite.eventGuid,
                        calendarGuid = invite.calendarGuid ?: calendars.firstOrNull { !it.isRemindersCalendar }?.id.orEmpty(),
                        title = invite.title,
                        location = null,
                        startsAt = invite.startsAtSec ?: ZonedDateTime.of(invite.date, invite.startTime, zone).toEpochSecond(),
                        endsAt = invite.endsAtSec ?: ZonedDateTime.of(invite.date, invite.endTime, zone).toEpochSecond(),
                        allDay = invite.allDay,
                        timezone = invite.timezone ?: zone.id,
                        notes = null,
                        url = null,
                        etag = null,
                    )
                    CalendarEngine.account(ctx).calendarReply(ev, answer, EventScope.THIS)
                    withContext(Dispatchers.Main) { syncICloud() }
                }
            }
        }
    }

    fun addReminder(reminder: CalendarReminderItem) {
        reminders.add(reminder)
        if (icloudSignedIn && appContext != null) {
            val ctx = appContext
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val account = CalendarEngine.account(ctx)
                    val targetListGuid = reminder.listGuid
                        ?: syncedReminderLists.firstOrNull()?.guid
                        ?: account.reminderLists().firstOrNull()?.guid
                        ?: return@runCatching
                    val zone = ZoneId.systemDefault()
                    val dueSec = if (reminder.hasTime && reminder.time != null) {
                        ZonedDateTime.of(reminder.date, reminder.time, zone).toEpochSecond()
                    } else {
                        reminder.date.atStartOfDay(zone).toEpochSecond()
                    }
                    val createdGuid = account.reminderCreate(
                        listGuid = targetListGuid,
                        title = reminder.title,
                        dueAt = dueSec,
                        allDay = !reminder.hasTime,
                    )
                    if (reminder.notes.isNotBlank() || reminder.isFlagged || reminder.priority > 0) {
                        val applePriority = when (reminder.priority) {
                            3 -> 1L
                            2 -> 5L
                            1 -> 9L
                            else -> 0L
                        }
                        account.reminderEdit(
                            createdGuid,
                            REdit(
                                title = null,
                                notes = reminder.notes.takeIf { it.isNotBlank() },
                                clearNotes = false,
                                dueAt = null,
                                allDay = null,
                                clearDue = false,
                                flagged = reminder.isFlagged.takeIf { it },
                                priority = applePriority.takeIf { it > 0L },
                                listGuid = null,
                            ),
                        )
                    }
                    withContext(Dispatchers.Main) {
                        val idx = reminders.indexOfFirst { it.id == reminder.id }
                        if (idx >= 0) reminders[idx] = reminders[idx].copy(id = createdGuid, listGuid = targetListGuid)
                        syncICloud()
                    }
                }
            }
        } else {
            saveLocalStore()
        }
    }

    fun updateReminder(updated: CalendarReminderItem) {
        val idx = reminders.indexOfFirst { it.id == updated.id }
        if (idx >= 0) {
            reminders[idx] = updated
        }
        if (icloudSignedIn && appContext != null) {
            val ctx = appContext
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val account = CalendarEngine.account(ctx)
                    val zone = ZoneId.systemDefault()
                    val dueSec = if (updated.hasTime && updated.time != null) {
                        ZonedDateTime.of(updated.date, updated.time, zone).toEpochSecond()
                    } else {
                        updated.date.atStartOfDay(zone).toEpochSecond()
                    }
                    val applePriority = when (updated.priority) {
                        3 -> 1L
                        2 -> 5L
                        1 -> 9L
                        else -> 0L
                    }
                    account.reminderEdit(
                        updated.id,
                        REdit(
                            title = updated.title,
                            notes = updated.notes.takeIf { it.isNotBlank() },
                            clearNotes = updated.notes.isBlank(),
                            dueAt = dueSec,
                            allDay = !updated.hasTime,
                            clearDue = false,
                            flagged = updated.isFlagged,
                            priority = applePriority,
                            listGuid = updated.listGuid,
                        ),
                    )
                    withContext(Dispatchers.Main) { syncICloud() }
                }
            }
        } else {
            saveLocalStore()
        }
    }

    fun toggleReminderCompleted(id: String) {
        val idx = reminders.indexOfFirst { it.id == id }
        if (idx < 0) return
        val nextDone = !reminders[idx].isCompleted
        reminders[idx] = reminders[idx].copy(isCompleted = nextDone)
        if (icloudSignedIn && appContext != null) {
            val ctx = appContext
            scope.launch(Dispatchers.IO) {
                runCatching {
                    CalendarEngine.account(ctx).reminderTick(id, nextDone)
                }
                withContext(Dispatchers.Main) { syncICloud() }
            }
        } else {
            saveLocalStore()
        }
    }

    fun deleteReminder(id: String) {
        reminders.removeAll { it.id == id }
        if (icloudSignedIn && appContext != null) {
            val ctx = appContext
            scope.launch(Dispatchers.IO) {
                runCatching {
                    CalendarEngine.account(ctx).reminderDelete(id)
                }
                withContext(Dispatchers.Main) { syncICloud() }
            }
        } else {
            saveLocalStore()
        }
    }

    fun eventsOn(date: LocalDate): List<CalendarEventItem> {
        val visibleIds = calendars.filter { it.isVisible }.map { it.id }.toSet()
        return events.filter { ev ->
            ev.calendarId in visibleIds &&
                (showDeclinedEvents || !ev.isDeclined) &&
                occursOn(ev.date, ev.repeat, date)
        }.sortedWith(compareByDescending<CalendarEventItem> { it.allDay }.thenBy { it.startTime })
    }

    fun remindersOn(date: LocalDate): List<CalendarReminderItem> {
        val remindersVisible = calendars.firstOrNull { it.isRemindersCalendar }?.isVisible ?: true
        if (!remindersVisible) return emptyList()
        return reminders.filter { r ->
            (showCompletedReminders || !r.isCompleted) &&
                occursOn(r.date, r.repeat, date)
        }.sortedWith(compareBy<CalendarReminderItem> { !it.hasTime }.thenBy { it.time ?: LocalTime.MAX })
    }

    fun searchAll(query: String): List<Pair<LocalDate, List<Any>>> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val visibleIds = calendars.filter { it.isVisible }.map { it.id }.toSet()
        val matchedEvents = events.filter { ev ->
            ev.calendarId in visibleIds &&
                (ev.title.lowercase().contains(q) || ev.location.lowercase().contains(q) || ev.notes.lowercase().contains(q))
        }
        val matchedReminders = reminders.filter { r ->
            r.title.lowercase().contains(q) || r.notes.lowercase().contains(q)
        }
        val grouped = sortedMapOf<LocalDate, MutableList<Any>>()
        matchedEvents.forEach { grouped.getOrPut(it.date) { mutableListOf() }.add(it) }
        matchedReminders.forEach { grouped.getOrPut(it.date) { mutableListOf() }.add(it) }
        return grouped.entries.map { it.key to it.value.toList() }
    }

    private fun occursOn(startDate: LocalDate, repeat: RepeatOption, target: LocalDate): Boolean {
        if (target == startDate) return true
        if (target.isBefore(startDate)) return false
        return when (repeat) {
            RepeatOption.NEVER -> false
            RepeatOption.DAILY -> true
            RepeatOption.WEEKLY -> startDate.dayOfWeek == target.dayOfWeek
            RepeatOption.BIWEEKLY -> ChronoUnit.DAYS.between(startDate, target) % 14L == 0L
            RepeatOption.MONTHLY -> startDate.dayOfMonth == target.dayOfMonth
            RepeatOption.YEARLY -> startDate.month == target.month && startDate.dayOfMonth == target.dayOfMonth
        }
    }

    private fun CalendarEventItem.toUniffiEv(): Ev {
        val zone = timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
        val startSec = if (allDay) {
            date.atStartOfDay(zone).toEpochSecond()
        } else {
            ZonedDateTime.of(date, startTime, zone).toEpochSecond()
        }
        val endSec = if (allDay) {
            date.plusDays(1).atStartOfDay(zone).toEpochSecond()
        } else {
            val resolvedEnd = if (endTime.isAfter(startTime)) endTime else startTime.plusHours(1)
            ZonedDateTime.of(date, resolvedEnd, zone).toEpochSecond()
        }
        return Ev(
            guid = id,
            calendarGuid = calendarId,
            title = title,
            location = location.takeIf { it.isNotBlank() },
            startsAt = startSec,
            endsAt = endSec,
            allDay = allDay,
            timezone = timezone ?: zone.id,
            notes = notes.takeIf { it.isNotBlank() },
            url = url.takeIf { it.isNotBlank() },
            etag = etag,
        )
    }

    private fun RepeatOption.toUniffiRepeat(): Repeat? = when (this) {
        RepeatOption.NEVER -> null
        RepeatOption.DAILY -> Repeat("daily", 1L, null, emptyList(), null, emptyList(), emptyList(), null)
        RepeatOption.WEEKLY -> Repeat("weekly", 1L, null, emptyList(), null, emptyList(), emptyList(), null)
        RepeatOption.BIWEEKLY -> Repeat("weekly", 2L, null, emptyList(), null, emptyList(), emptyList(), null)
        RepeatOption.MONTHLY -> Repeat("monthly", 1L, null, emptyList(), null, emptyList(), emptyList(), null)
        RepeatOption.YEARLY -> Repeat("yearly", 1L, null, emptyList(), null, emptyList(), emptyList(), null)
    }

    private fun AlertOption.toAlertMinutesList(): List<Long> =
        minutesBefore?.let { listOf(it.toLong()) } ?: emptyList()

    private fun alertOptionFromMinutes(minutes: Long?): AlertOption {
        if (minutes == null) return AlertOption.NONE
        val candidates = AlertOption.entries.filter { it.minutesBefore != null }
        return candidates.minByOrNull { abs((it.minutesBefore ?: 0) - minutes.toInt()) } ?: AlertOption.NONE
    }

    private fun parseHexColor(hex: String?): Color? {
        val raw = hex?.trim()?.removePrefix("#") ?: return null
        if (raw.length != 6 && raw.length != 8) return null
        return runCatching {
            val rgb = raw.toLong(16)
            if (raw.length == 6) Color(0xFF000000 or rgb) else Color(rgb)
        }.getOrNull()
    }

    private fun colorToHex(color: Color): String {
        val argb = color.toArgb()
        return String.format("#%06X", argb and 0xFFFFFF)
    }
}
