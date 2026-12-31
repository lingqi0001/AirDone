package com.todo.app

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

internal fun newContentId(): String = UUID.randomUUID().toString()

internal enum class RepeatPreset(val storageKey: String) {
    Never("never"),
    Hourly("hourly"),
    Daily("daily"),
    Weekdays("weekdays"),
    Weekends("weekends"),
    Weekly("weekly"),
    Biweekly("biweekly"),
    Monthly("monthly"),
    Every3Months("every_3_months"),
    Every6Months("every_6_months"),
    Yearly("yearly"),
    Custom("custom");

    companion object {
        fun fromKey(key: String?): RepeatPreset =
            entries.firstOrNull { it.storageKey == key } ?: Never
    }
}

internal enum class CustomRepeatFrequency(val storageKey: String) {
    Hourly("hourly"),
    Daily("daily"),
    Weekly("weekly"),
    Monthly("monthly"),
    Yearly("yearly");

    companion object {
        fun fromKey(key: String?): CustomRepeatFrequency =
            entries.firstOrNull { it.storageKey == key } ?: Daily
    }
}

internal enum class RepeatEndType(val storageKey: String) {
    Never("never"),
    OnDate("on_date");

    companion object {
        fun fromKey(key: String?): RepeatEndType =
            entries.firstOrNull { it.storageKey == key } ?: Never
    }
}

internal enum class RepeatPatternMode(val storageKey: String) {
    Each("each"),
    OnThe("on_the");

    companion object {
        fun fromKey(key: String?): RepeatPatternMode =
            entries.firstOrNull { it.storageKey == key } ?: Each
    }
}

internal enum class RepeatOrdinal(val storageKey: String) {
    First("first"),
    Second("second"),
    Third("third"),
    Fourth("fourth"),
    Fifth("fifth"),
    Last("last");

    companion object {
        fun fromKey(key: String?): RepeatOrdinal =
            entries.firstOrNull { it.storageKey == key } ?: First
    }
}

internal enum class RepeatWeekdayOption(val storageKey: String) {
    Sunday("sunday"),
    Monday("monday"),
    Tuesday("tuesday"),
    Wednesday("wednesday"),
    Thursday("thursday"),
    Friday("friday"),
    Saturday("saturday"),
    Day("day"),
    Weekday("weekday"),
    Weekend("weekend");

    companion object {
        fun fromKey(key: String?): RepeatWeekdayOption =
            entries.firstOrNull { it.storageKey == key } ?: Sunday
    }
}

internal enum class ReminderLocationPreset(val storageKey: String) {
    None("none"),
    Current("current"),
    Home("home"),
    GettingIn("getting_in"),
    GettingOut("getting_out"),
    Custom("custom");

    companion object {
        fun fromKey(key: String?): ReminderLocationPreset =
            entries.firstOrNull { it.storageKey == key } ?: None
    }
}

internal enum class LocationTriggerType(val storageKey: String) {
    Arriving("arriving"),
    Leaving("leaving");

    companion object {
        fun fromKey(key: String?): LocationTriggerType =
            entries.firstOrNull { it.storageKey == key } ?: Arriving
    }
}

internal data class ReminderSubtask(
    val id: String = newContentId(),
    val title: String,
    val completed: Boolean = false,
    val details: ListReminder? = null,
)

internal data class ReminderRepeatRule(
    val preset: RepeatPreset = RepeatPreset.Never,
    val frequency: CustomRepeatFrequency = CustomRepeatFrequency.Daily,
    val interval: Int = 1,
    val weekdays: Set<Int> = emptySet(),
    val monthDays: Set<Int> = emptySet(),
    val yearMonths: Set<Int> = emptySet(),
    val yearDays: Set<Int> = emptySet(),
    val patternMode: RepeatPatternMode = RepeatPatternMode.Each,
    val ordinal: RepeatOrdinal = RepeatOrdinal.First,
    val weekdayOption: RepeatWeekdayOption = RepeatWeekdayOption.Sunday,
    val endType: RepeatEndType = RepeatEndType.Never,
    val endDateEpochDay: Long? = null,
) {
    val isActive: Boolean get() = preset != RepeatPreset.Never
}

internal data class ListReminder(
    val id: String = newContentId(),
    val title: String,
    val notes: String = "",
    val completed: Boolean = false,
    val completedAt: Long? = null,
    val sectionId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val dueAt: Long? = null,
    val priority: Int = 0,
    val url: String = "",
    val webLinks: List<ReminderWebLink> = emptyList(),
    val dateEnabled: Boolean = dueAt != null,
    val timeEnabled: Boolean = false,
    val timeZoneId: String? = null,
    val urgent: Boolean = false,
    val flagged: Boolean = false,
    val repeatRule: ReminderRepeatRule? = null,
    val earlyReminderMinutes: Int? = null,
    val tags: List<String> = emptyList(),
    val subtasks: List<ReminderSubtask> = emptyList(),
    val locationEnabled: Boolean = false,
    val locationPreset: ReminderLocationPreset = ReminderLocationPreset.None,
    val locationName: String = "",
    val locationTrigger: LocationTriggerType = LocationTriggerType.Arriving,
    /** Geofence coordinates resolved on iOS; kept so sync round-trips them. */
    val locationLatitude: Double? = null,
    val locationLongitude: Double? = null,
    val whenMessagingEnabled: Boolean = false,
    val messagingContactName: String = "",
    val imageUris: List<String> = emptyList(),
    val isManualCategory: Boolean = false,
    // Only needed while a short month has clamped the original recurrence day.
    val repeatAnchorDay: Int? = null,
)

internal data class ListSection(val id: String = newContentId(), val title: String, val collapsed: Boolean = false)

internal data class ListTemplate(
    val id: String = newContentId(), val name: String, val color: Color, val icon: String,
    val reminders: List<ListReminder>, val sections: List<ListSection>,
)

private fun readIntSet(arr: JSONArray?, minVal: Int, maxVal: Int): Set<Int> = buildSet {
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val v = arr.optInt(i, Int.MIN_VALUE)
            if (v in minVal..maxVal) add(v)
        }
    }
}

internal fun readRepeatRule(obj: JSONObject?): ReminderRepeatRule? {
    if (obj == null) return null
    val preset = RepeatPreset.fromKey(obj.optString("preset"))
    if (preset == RepeatPreset.Never) return null
    val weekdays = readIntSet(obj.optJSONArray("weekdays"), 1, 7)
    val monthDays = readIntSet(obj.optJSONArray("monthDays"), 1, 31).ifEmpty {
        if (obj.has("monthDay") && !obj.isNull("monthDay")) {
            val d = obj.optInt("monthDay", -1)
            if (d in 1..31) setOf(d) else emptySet()
        } else emptySet()
    }
    val yearMonths = readIntSet(obj.optJSONArray("yearMonths"), 0, 11).ifEmpty {
        if (obj.has("yearMonth") && !obj.isNull("yearMonth")) {
            val m = obj.optInt("yearMonth", -1)
            if (m in 0..11) setOf(m) else emptySet()
        } else emptySet()
    }
    val yearDays = readIntSet(obj.optJSONArray("yearDays"), 1, 31).ifEmpty {
        if (obj.has("yearDay") && !obj.isNull("yearDay")) {
            val d = obj.optInt("yearDay", -1)
            if (d in 1..31) setOf(d) else emptySet()
        } else emptySet()
    }
    return ReminderRepeatRule(
        preset = preset,
        frequency = CustomRepeatFrequency.fromKey(obj.optString("frequency")),
        interval = obj.optInt("interval", 1).coerceAtLeast(1),
        weekdays = weekdays,
        monthDays = monthDays,
        yearMonths = yearMonths,
        yearDays = yearDays,
        patternMode = RepeatPatternMode.fromKey(obj.optString("patternMode")),
        ordinal = RepeatOrdinal.fromKey(obj.optString("ordinal")),
        weekdayOption = RepeatWeekdayOption.fromKey(obj.optString("weekdayOption")),
        endType = RepeatEndType.fromKey(obj.optString("endType")),
        endDateEpochDay = if (obj.has("endDateEpochDay") && !obj.isNull("endDateEpochDay")) obj.optLong("endDateEpochDay") else null,
    )
}

internal fun writeRepeatRule(rule: ReminderRepeatRule?): JSONObject? {
    if (rule == null || !rule.isActive) return null
    return JSONObject().apply {
        put("preset", rule.preset.storageKey)
        put("frequency", rule.frequency.storageKey)
        put("interval", rule.interval.coerceAtLeast(1))
        put("weekdays", JSONArray().apply { rule.weekdays.sorted().forEach(::put) })
        if (rule.monthDays.isNotEmpty()) {
            put("monthDays", JSONArray().apply { rule.monthDays.sorted().forEach(::put) })
            put("monthDay", rule.monthDays.min())
        }
        if (rule.yearMonths.isNotEmpty()) {
            put("yearMonths", JSONArray().apply { rule.yearMonths.sorted().forEach(::put) })
            put("yearMonth", rule.yearMonths.min())
        }
        if (rule.yearDays.isNotEmpty()) {
            put("yearDays", JSONArray().apply { rule.yearDays.sorted().forEach(::put) })
            put("yearDay", rule.yearDays.min())
        }
        put("patternMode", rule.patternMode.storageKey)
        put("ordinal", rule.ordinal.storageKey)
        put("weekdayOption", rule.weekdayOption.storageKey)
        put("endType", rule.endType.storageKey)
        if (rule.endDateEpochDay != null) put("endDateEpochDay", rule.endDateEpochDay)
    }
}

private fun readStringList(arr: JSONArray?): List<String> = buildList {
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotEmpty()) add(s)
        }
    }
}

private fun readSubtaskDetails(o: JSONObject): ListReminder? {
    val detail: JSONObject = o.optJSONObject("details") ?: return null
    val reminders: List<ListReminder> = readReminders(JSONArray().put(detail))
    return reminders.firstOrNull()?.copy(subtasks = emptyList())
}

private fun readSubtasks(arr: JSONArray?): List<ReminderSubtask> = buildList {
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val t = o.optString("title")
            if (t.isNotBlank()) {
                add(
                    ReminderSubtask(
                        id = o.optString("id").ifBlank { newContentId() },
                        title = t,
                        completed = o.optBoolean("completed", false),
                        details = readSubtaskDetails(o),
                    ),
                )
            }
        }
    }
}

private fun readCoordinate(o: JSONObject, key: String, limit: Double): Double? {
    if (!o.has(key) || o.isNull(key)) return null
    val value = o.optDouble(key)
    return value.takeIf { it.isFinite() && it in -limit..limit }
}

internal fun readReminders(array: JSONArray?): List<ListReminder> = buildList {
    if (array != null) for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        val dueAt = if (o.has("dueAt") && !o.isNull("dueAt")) o.optLong("dueAt") else null
        add(
            ListReminder(
                id = o.optString("id").ifBlank { newContentId() },
                title = o.optString("title"),
                notes = o.optString("notes"),
                completed = o.optBoolean("completed"),
                completedAt = if (o.has("completedAt") && !o.isNull("completedAt")) o.optLong("completedAt") else null,
                sectionId = if (o.isNull("sectionId")) null else o.optString("sectionId").takeIf { it.isNotBlank() }, // JSON null must not become "null"
                createdAt = o.optLong("createdAt"),
                dueAt = dueAt,
                priority = o.optInt("priority"),
                url = o.optString("url"),
                webLinks = readWebLinks(o.optJSONArray("webLinks")),
                dateEnabled = if (o.has("dateEnabled")) o.optBoolean("dateEnabled") else dueAt != null,
                timeEnabled = o.optBoolean("timeEnabled", false),
                timeZoneId = if (o.isNull("timeZoneId")) null else o.optString("timeZoneId").takeIf { it.isNotBlank() },
                urgent = o.optBoolean("urgent", false),
                flagged = o.optBoolean("flagged", false),
                repeatRule = readRepeatRule(o.optJSONObject("repeatRule")),
                repeatAnchorDay = o.optInt("repeatAnchorDay").takeIf { it in 29..31 },
                earlyReminderMinutes = if (o.has("earlyReminderMinutes") && !o.isNull("earlyReminderMinutes")) {
                    o.optInt("earlyReminderMinutes")
                } else null,
                tags = readStringList(o.optJSONArray("tags")),
                subtasks = readSubtasks(o.optJSONArray("subtasks")),
                locationEnabled = o.optBoolean("locationEnabled", false),
                locationPreset = ReminderLocationPreset.fromKey(o.optString("locationPreset")),
                locationName = o.optString("locationName"),
                locationTrigger = LocationTriggerType.fromKey(o.optString("locationTrigger")),
                locationLatitude = readCoordinate(o, "locationLatitude", 90.0),
                locationLongitude = readCoordinate(o, "locationLongitude", 180.0),
                whenMessagingEnabled = o.optBoolean("whenMessagingEnabled", false),
                messagingContactName = o.optString("messagingContactName"),
                imageUris = readStringList(o.optJSONArray("imageUris")),
                isManualCategory = o.optBoolean("isManualCategory", false),
            ),
        )
    }
}

private fun writeSubtasks(subtasks: List<ReminderSubtask>): JSONArray {
    val result = JSONArray()
    for (subtask in subtasks) {
        val item = JSONObject()
        item.put("id", subtask.id)
        item.put("title", subtask.title)
        item.put("completed", subtask.completed)
        val detail: ListReminder? = subtask.details
        if (detail != null) {
            val serialized: JSONArray = writeReminders(listOf(detail.copy(subtasks = emptyList())))
            item.put("details", serialized.getJSONObject(0))
        }
        result.put(item)
    }
    return result
}

internal fun writeReminders(items: List<ListReminder>): JSONArray = JSONArray().apply {
    items.forEach { r ->
        put(
            JSONObject().apply {
                put("id", r.id)
                put("title", r.title)
                put("notes", r.notes)
                put("completed", r.completed)
                if (r.completedAt != null) put("completedAt", r.completedAt)
                put("sectionId", r.sectionId)
                put("createdAt", r.createdAt)
                if (r.dueAt != null) put("dueAt", r.dueAt)
                put("priority", r.priority)
                if (r.url.isNotEmpty()) put("url", r.url)
                if (r.webLinks.isNotEmpty()) put("webLinks", writeWebLinks(r.webLinks))
                put("dateEnabled", r.dateEnabled)
                put("timeEnabled", r.timeEnabled)
                if (r.timeZoneId != null) put("timeZoneId", r.timeZoneId)
                put("urgent", r.urgent)
                put("flagged", r.flagged)
                writeRepeatRule(r.repeatRule)?.let { put("repeatRule", it) }
                r.repeatAnchorDay?.let { put("repeatAnchorDay", it) }
                if (r.earlyReminderMinutes != null) put("earlyReminderMinutes", r.earlyReminderMinutes)
                if (r.tags.isNotEmpty()) put("tags", JSONArray().apply { r.tags.forEach(::put) })
                if (r.subtasks.isNotEmpty()) {
                    put("subtasks", writeSubtasks(r.subtasks))
                }
                if (r.locationEnabled) put("locationEnabled", true)
                if (r.locationPreset != ReminderLocationPreset.None) put("locationPreset", r.locationPreset.storageKey)
                if (r.locationName.isNotEmpty()) put("locationName", r.locationName)
                if (r.locationTrigger != LocationTriggerType.Arriving) put("locationTrigger", r.locationTrigger.storageKey)
                if (r.locationLatitude != null) put("locationLatitude", r.locationLatitude)
                if (r.locationLongitude != null) put("locationLongitude", r.locationLongitude)
                if (r.whenMessagingEnabled) put("whenMessagingEnabled", true)
                if (r.messagingContactName.isNotEmpty()) put("messagingContactName", r.messagingContactName)
                if (r.imageUris.isNotEmpty()) put("imageUris", JSONArray().apply { r.imageUris.forEach(::put) })
                if (r.isManualCategory) put("isManualCategory", true)
            },
        )
    }
}

internal fun readSections(array: JSONArray?): List<ListSection> = buildList {
    if (array != null) for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        add(ListSection(o.optString("id"), o.optString("title"), o.optBoolean("collapsed")))
    }
}

internal fun writeSections(items: List<ListSection>) = JSONArray().apply {
    items.forEach { put(JSONObject().apply { put("id", it.id); put("title", it.title); put("collapsed", it.collapsed) }) }
}

internal object ListTemplateStore {
    fun load(context: Context): List<ListTemplate> = runCatching {
        val a = JSONArray(context.getSharedPreferences("list_templates", 0).getString("items", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            ListTemplate(
                o.getString("id"), o.getString("name"), Color(o.getInt("color")), o.getString("icon"),
                readReminders(o.optJSONArray("reminders")), readSections(o.optJSONArray("sections")),
            )
        }
    }.getOrDefault(emptyList())

    fun save(context: Context, items: List<ListTemplate>) {
        synchronized(TodoPersistenceLock) {
            val payload = writeTemplates(items).toString()
            context.getSharedPreferences("list_templates", 0).edit().putString("items", payload).apply()
        }
    }

    /** Blocking variant used by the import transaction. */
    fun saveNow(context: Context, items: List<ListTemplate>): Boolean {
        synchronized(TodoPersistenceLock) {
            val payload = writeTemplates(items).toString()
            return context.getSharedPreferences("list_templates", 0).edit().putString("items", payload).commit()
        }
    }

    fun instantiate(t: ListTemplate, name: String = t.name): UserList {
        val sections = t.sections.associate { it.id to newContentId() }
        val reminders = t.reminders.map {
            it.copy(
                id = newContentId(), completed = false,
                sectionId = sections[it.sectionId], createdAt = System.currentTimeMillis(),
            )
        }
        return UserList(
            newContentId(), name, t.color, t.icon, count = reminders.size, reminders = reminders,
            sections = t.sections.map { it.copy(id = sections.getValue(it.id), collapsed = false) },
            templateId = t.id,
        )
    }
}

internal fun writeTemplates(items: List<ListTemplate>): JSONArray = JSONArray().apply {
    items.forEach { t ->
        put(
            JSONObject().apply {
                put("id", t.id)
                put("name", t.name)
                put("color", t.color.toArgb())
                put("icon", t.icon)
                put("reminders", writeReminders(t.reminders))
                put("sections", writeSections(t.sections))
            },
        )
    }
}

internal fun sortedReminders(list: UserList): List<ListReminder> {
    val comparator: Comparator<ListReminder> = when (list.sort) {
        "due" -> compareBy(nullsLast()) { it.dueAt }
        "created" -> compareBy { it.createdAt }
        "priority" -> compareByDescending { it.priority }
        "title" -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        else -> return list.reminders
    }
    return list.reminders.sortedWith(if (list.ascending) comparator else comparator.reversed())
}

internal fun ListReminder.dueLocalDate(fallbackZone: ZoneId = ZoneId.systemDefault()): LocalDate? {
    val millis = dueAt ?: return null
    val zone = timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: fallbackZone
    return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
}

internal fun smartListMatches(
    smartListId: String,
    reminder: ListReminder,
    today: LocalDate = LocalDate.now(),
    systemZone: ZoneId = ZoneId.systemDefault(),
): Boolean = when (smartListId) {
    "today" -> !reminder.completed && reminder.dateEnabled && reminder.dueLocalDate(systemZone)?.let { !it.isAfter(today) } == true
    "scheduled" -> !reminder.completed && reminder.dateEnabled && reminder.dueAt != null
    "all" -> !reminder.completed
    "flagged" -> !reminder.completed && reminder.flagged
    "urgent" -> !reminder.completed && reminder.urgent
    "completed" -> reminder.completed
    else -> false
}

internal fun computeSmartListCount(
    smartListId: String,
    userLists: List<UserList>,
    today: LocalDate = LocalDate.now(),
    systemZone: ZoneId = ZoneId.systemDefault(),
): Int? {
    if (smartListId == "completed") return null
    if (smartListId == "assigned") return 0
    return userLists.filter { !it.isGroup }.sumOf { list ->
        list.reminders.count { smartListMatches(smartListId, it, today, systemZone) }
    }
}

internal enum class SmartFilterCondition {
    Lists, Flag, Priority, Tags, Location, Time, Date,
}

internal fun minuteOfDay(millis: Long, zone: ZoneId): Int {
    val t = Instant.ofEpochMilli(millis).atZone(zone)
    return t.hour * 60 + t.minute
}

private fun normalizeFilterTag(value: String): String =
    value.trim().removePrefix("#").lowercase()

private fun SmartListFiltersState.valueOf(condition: SmartFilterCondition): String? = when (condition) {
    SmartFilterCondition.Lists -> if (lists == ListsFilterOption.Off) "Off" else lists.name
    SmartFilterCondition.Flag -> if (flag == FlagFilterOption.Off) "Off" else flag.name
    SmartFilterCondition.Priority -> if (priority == PriorityFilterOption.Off) "Off" else priority.name
    SmartFilterCondition.Tags -> if (tags == TagsFilterOption.Off) "Off" else tags.name
    SmartFilterCondition.Location -> if (location == LocationFilterOption.Off) "Off" else location.name
    SmartFilterCondition.Time -> if (time == TimeFilterOption.Off) "Off" else time.name
    SmartFilterCondition.Date -> if (date == DateFilterOption.Off) "Off" else date.name
}

/** Conditions that are switched on, in cheap-first apply order. */
internal val SmartListFiltersState.activeConditions: List<SmartFilterCondition>
    get() = SmartFilterCondition.entries.filter { (valueOf(it) ?: "Off") != "Off" }

/** No condition at all matches nothing, like an unconfigured smart list. */
internal fun SmartListFiltersState.combined(test: (SmartFilterCondition) -> Boolean): Boolean {
    val active = activeConditions
    if (active.isEmpty()) return false
    return if (matchMode == SmartFilterMatchMode.Any) active.any(test) else active.all(test)
}

internal fun SmartListFiltersState.matches(
    reminder: ListReminder,
    listId: String,
    nowMillis: Long = System.currentTimeMillis(),
    systemZone: ZoneId = ZoneId.systemDefault(),
): Boolean = !reminder.completed && accepts(reminder, listId, nowMillis, systemZone)

internal fun SmartListFiltersState.accepts(
    reminder: ListReminder,
    listId: String,
    nowMillis: Long = System.currentTimeMillis(),
    systemZone: ZoneId = ZoneId.systemDefault(),
): Boolean = combined { satisfied(it, reminder, listId, nowMillis, systemZone) }

internal fun SmartListFiltersState.satisfied(
    condition: SmartFilterCondition,
    reminder: ListReminder,
    listId: String,
    nowMillis: Long,
    systemZone: ZoneId = ZoneId.systemDefault(),
): Boolean {
    val zone = reminder.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: systemZone
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    return when (condition) {
        SmartFilterCondition.Tags -> tagsMatch(reminder.tags)
        SmartFilterCondition.Date -> dateMatches(reminder, today, nowMillis, zone)
        SmartFilterCondition.Time -> {
            val minute = if (reminder.timeEnabled && reminder.dueAt != null) minuteOfDay(reminder.dueAt, zone) else null
            timeMatches(minute)
        }
        SmartFilterCondition.Location -> locationMatches(reminder.locationEnabled, reminder.locationPreset, reminder.locationName)
        SmartFilterCondition.Flag -> flagMatches(reminder.flagged)
        SmartFilterCondition.Priority -> priorityMatches(reminder.priority)
        SmartFilterCondition.Lists -> sourceMatches(listId in selectedListIds)
    }
}

internal fun SmartListFiltersState.tagsMatch(values: List<String>): Boolean {
    val tagSet = values.map(::normalizeFilterTag).filter { it.isNotEmpty() }.toSet()
    val included = includedTags.map(::normalizeFilterTag).filter { it.isNotEmpty() }
    val excluded = excludedTags.map(::normalizeFilterTag).filter { it.isNotEmpty() }
    return when (tags) {
        TagsFilterOption.AnyTag -> tagSet.isNotEmpty()
        TagsFilterOption.NoTags -> tagSet.isEmpty()
        TagsFilterOption.AnySelectedTags ->
            excluded.none { it in tagSet } && (included.isEmpty() || included.any { it in tagSet })
        TagsFilterOption.AllSelectedTags ->
            excluded.none { it in tagSet } && included.all { it in tagSet }
        TagsFilterOption.Off -> false
    }
}

internal fun SmartListFiltersState.relativeBoundaryDate(today: LocalDate): LocalDate {
    val amount = relativeAmount.coerceIn(1, 99).toLong()
    return when (relativeDirection) {
        RelativeDateDirection.InTheNext -> when (relativeUnit) {
            RelativeDateUnit.Hour -> today
            RelativeDateUnit.Day -> today.plusDays(amount)
            RelativeDateUnit.Week -> today.plusWeeks(amount)
            RelativeDateUnit.Month -> today.plusMonths(amount)
            RelativeDateUnit.Year -> today.plusYears(amount)
        }
        RelativeDateDirection.InThePast -> when (relativeUnit) {
            RelativeDateUnit.Hour -> today
            RelativeDateUnit.Day -> today.minusDays(amount)
            RelativeDateUnit.Week -> today.minusWeeks(amount)
            RelativeDateUnit.Month -> today.minusMonths(amount)
            RelativeDateUnit.Year -> today.minusYears(amount)
        }
    }
}

internal fun SmartListFiltersState.relativeBoundaryMillis(nowMillis: Long): Long {
    val amount = relativeAmount.coerceIn(1, 99).toLong()
    val delta = amount * 3_600_000L
    return if (relativeDirection != RelativeDateDirection.InThePast) nowMillis + delta else nowMillis - delta
}

private fun SmartListFiltersState.dateMatches(
    reminder: ListReminder,
    today: LocalDate,
    nowMillis: Long,
    zone: ZoneId,
): Boolean {
    val dueDate = reminder.dueLocalDate(zone)
    val hasDate = reminder.dateEnabled && dueDate != null
    if (date == DateFilterOption.NoDate) return !hasDate
    if (!hasDate) return false
    val fromDate = LocalDate.ofEpochDay(dateFromEpochDay)
    val toDate = LocalDate.ofEpochDay(dateToEpochDay)
    return when (date) {
        DateFilterOption.Off -> false
        DateFilterOption.Any -> true
        DateFilterOption.NoDate -> false
        DateFilterOption.Today -> dueDate == today || (includePastDue && dueDate!!.isBefore(today))
        DateFilterOption.OnADate -> dueDate == fromDate
        DateFilterOption.BeforeADate -> dueDate!!.isBefore(fromDate)
        DateFilterOption.AfterADate -> dueDate!!.isAfter(fromDate)
        DateFilterOption.SpecifiedRange -> {
            val start = if (fromDate.isAfter(toDate)) toDate else fromDate
            val end = if (fromDate.isAfter(toDate)) fromDate else toDate
            !dueDate!!.isBefore(start) && !dueDate.isAfter(end)
        }
        DateFilterOption.RelativeRange -> {
            val future = relativeDirection != RelativeDateDirection.InThePast
            if (relativeUnit == RelativeDateUnit.Hour) {
                val value = reminder.dueAt ?: dueDate!!.atStartOfDay(zone).toInstant().toEpochMilli()
                val boundary = relativeBoundaryMillis(nowMillis)
                if (future) value <= boundary && (includePastDue || value >= nowMillis)
                else value in boundary..nowMillis
            } else {
                val boundary = relativeBoundaryDate(today)
                if (future) !dueDate!!.isAfter(boundary) && (includePastDue || !dueDate.isBefore(today))
                else !dueDate!!.isBefore(boundary) && !dueDate.isAfter(today)
            }
        }
    }
}

/** Start and end minute of the chosen part of the day; null for Any, NoTime, and Off. */
internal val SmartListFiltersState.timeRange: Pair<Int, Int>?
    get() = when (time) {
        TimeFilterOption.Morning -> (6 * 60) to (12 * 60)
        TimeFilterOption.Afternoon -> (12 * 60) to (17 * 60)
        TimeFilterOption.Evening -> (17 * 60) to (21 * 60)
        TimeFilterOption.Night -> (21 * 60) to (6 * 60)
        TimeFilterOption.Off, TimeFilterOption.Any, TimeFilterOption.NoTime -> null
    }

internal fun SmartListFiltersState.timeMatches(minute: Int?): Boolean = when (time) {
    TimeFilterOption.Any -> minute != null
    TimeFilterOption.NoTime -> minute == null
    TimeFilterOption.Off -> false
    else -> {
        val range = timeRange
        if (minute == null || range == null) false
        else if (range.first < range.second) minute in range.first until range.second
        else minute >= range.first || minute < range.second
    }
}

internal fun SmartListFiltersState.locationMatches(
    enabled: Boolean,
    preset: ReminderLocationPreset,
    name: String,
): Boolean {
    val hasLocation = enabled && preset != ReminderLocationPreset.None
    return when (location) {
        LocationFilterOption.NoLocation -> !hasLocation
        LocationFilterOption.Specific -> {
            if (!hasLocation) false
            else if (locationPreset == ReminderLocationPreset.None) true
            else if (locationPreset == ReminderLocationPreset.Custom && locationName.isNotBlank()) {
                preset == ReminderLocationPreset.Custom && name.contains(locationName.trim(), ignoreCase = true)
            } else {
                preset == locationPreset
            }
        }
        LocationFilterOption.Off -> false
    }
}

internal fun SmartListFiltersState.flagMatches(flagged: Boolean): Boolean = when (flag) {
    FlagFilterOption.Flagged -> flagged
    FlagFilterOption.NotFlagged -> !flagged
    FlagFilterOption.Off -> false
}

internal fun SmartListFiltersState.priorityMatches(value: Int): Boolean = when (priority) {
    PriorityFilterOption.Any -> value > 0
    PriorityFilterOption.Low -> value == 1
    PriorityFilterOption.Medium -> value == 2
    PriorityFilterOption.High -> value == 3
    PriorityFilterOption.NoPriority -> value == 0
    PriorityFilterOption.Off -> false
}

internal fun SmartListFiltersState.sourceMatches(selected: Boolean): Boolean = when (lists) {
    ListsFilterOption.Include -> selected
    ListsFilterOption.Exclude -> !selected
    ListsFilterOption.Off -> false
}

internal fun smartListMatchesFilters(
    filters: SmartListFiltersState,
    reminder: ListReminder,
    today: LocalDate = LocalDate.now(),
    nowMillis: Long = System.currentTimeMillis(),
    systemZone: ZoneId = ZoneId.systemDefault(),
    sourceListId: String? = null,
): Boolean {
    if (reminder.completed) return false
    val active = filters.activeConditions.filter { it != SmartFilterCondition.Lists || sourceListId != null }
    if (active.isEmpty()) return false
    val test: (SmartFilterCondition) -> Boolean = { condition ->
        val reminderZone = reminder.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: systemZone
        val reminderToday = Instant.ofEpochMilli(nowMillis).atZone(reminderZone).toLocalDate()
        when (condition) {
            SmartFilterCondition.Date -> filters.dateMatches(reminder, reminderToday, nowMillis, reminderZone)
            SmartFilterCondition.Time -> {
                val minute = if (reminder.timeEnabled && reminder.dueAt != null) minuteOfDay(reminder.dueAt, reminderZone) else null
                filters.timeMatches(minute)
            }
            SmartFilterCondition.Lists -> filters.sourceMatches(sourceListId != null && sourceListId in filters.selectedListIds)
            else -> filters.satisfied(condition, reminder, sourceListId.orEmpty(), nowMillis, systemZone)
        }
    }
    return if (filters.matchMode == SmartFilterMatchMode.Any) active.any(test) else active.all(test)
}

internal fun computeCustomSmartListCount(
    smartUserList: UserList,
    userLists: List<UserList>,
    today: LocalDate = LocalDate.now(),
    nowMillis: Long = System.currentTimeMillis(),
    systemZone: ZoneId = ZoneId.systemDefault(),
): Int {
    val filters = smartUserList.smartFilters ?: return 0
    return userLists.filter { !it.isGroup && it.listType != UserListType.SmartList }.sumOf { list ->
        list.reminders.count { smartListMatchesFilters(filters, it, today, nowMillis, systemZone, sourceListId = list.id) }
    }
}

internal fun computeNextOccurrenceMillis(
    reminder: ListReminder,
    fromMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
): Long? {
    if (!reminder.dateEnabled) return null
    val zone = reminder.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
    val base = Instant.ofEpochMilli(fromMillis).atZone(zone)
    val rule = reminder.repeatRule
    if (rule == null || !rule.isActive) {
        return fromMillis.takeIf { it > nowMillis }
    }

    val endLimit = if (rule.endType == RepeatEndType.OnDate && rule.endDateEpochDay != null) {
        LocalDate.ofEpochDay(rule.endDateEpochDay)
    } else null

    fun isPastEnd(candidate: ZonedDateTime): Boolean =
        endLimit != null && candidate.toLocalDate().isAfter(endLimit)

    if (fromMillis > nowMillis && !isPastEnd(base)) return fromMillis

    // Presets with a fixed period are computed straight from the original anchor: it skips
    // millions of steps for old hourly/daily rules and keeps month-end dates from drifting
    // (Jan 31 -> Feb 28 -> Mar 31, not Mar 28).
    val period = anchoredPeriodMillis(rule)
    if (period != null) {
        var n = ((nowMillis - fromMillis) / period - 2).coerceAtLeast(1L)
        var guard = 0
        while (guard++ < 1000) {
            val candidate = anchoredOccurrence(base, rule, zone, n, reminder.repeatAnchorDay) ?: break
            if (isPastEnd(candidate)) return null
            val millis = candidate.toInstant().toEpochMilli()
            if (millis > nowMillis) return millis
            n++
        }
        return null
    }

    var cursor = base
    var guard = 0
    while (guard++ < 20_000) {
        cursor = advanceRepeatStep(cursor, rule, zone)
        if (isPastEnd(cursor)) return null
        val millis = cursor.toInstant().toEpochMilli()
        if (millis > nowMillis) return millis
    }
    return null
}

/**
 * Marks [reminder] as completed. A repeating reminder with a due date instead rolls
 * forward to its next occurrence (and stays incomplete) while occurrences remain;
 * once the repeat has ended it is completed normally.
 */
internal fun completeReminder(reminder: ListReminder, nowMillis: Long = System.currentTimeMillis()): ListReminder {
    val rule = reminder.repeatRule
    val due = reminder.dueAt
    if (rule != null && rule.isActive && reminder.dateEnabled && due != null) {
        // Completing early consumes this occurrence too. Scheduling alone may return it.
        val next = computeNextOccurrenceMillis(reminder, due, maxOf(nowMillis, due))
        if (next != null) {
            val anchorDay = when (rule.preset) {
                RepeatPreset.Monthly, RepeatPreset.Every3Months, RepeatPreset.Every6Months, RepeatPreset.Yearly -> {
                    val zone = reminder.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
                    val date = Instant.ofEpochMilli(due).atZone(zone).toLocalDate()
                    val day = recurrenceDay(date, reminder.repeatAnchorDay)
                    day.takeIf { it > Instant.ofEpochMilli(next).atZone(zone).dayOfMonth }
                }
                else -> null
            }
            return reminder.copy(dueAt = next, completed = false, completedAt = null, repeatAnchorDay = anchorDay)
        }
    }
    return reminder.copy(
        completed = true,
        completedAt = nowMillis,
        subtasks = reminder.subtasks.map { child ->
            child.copy(
                completed = true,
                details = child.details?.copy(completed = true, completedAt = nowMillis),
            )
        },
    )
}

/** Upper bound (ms) of one repeat period, so the starting estimate never overshoots; null if not anchor-computable. */
private fun anchoredPeriodMillis(rule: ReminderRepeatRule): Long? {
    val interval = rule.interval.coerceAtLeast(1).toLong()
    val hour = 3_600_000L
    val day = 24 * hour
    return when (rule.preset) {
        RepeatPreset.Hourly -> hour
        RepeatPreset.Daily -> day
        RepeatPreset.Weekly -> 7 * day
        RepeatPreset.Biweekly -> 14 * day
        RepeatPreset.Monthly -> 31 * day
        RepeatPreset.Every3Months -> 92 * day
        RepeatPreset.Every6Months -> 184 * day
        RepeatPreset.Yearly -> 366 * day
        RepeatPreset.Custom -> when (rule.frequency) {
            CustomRepeatFrequency.Hourly -> hour * interval
            CustomRepeatFrequency.Daily -> day * interval
            else -> null
        }
        else -> null
    }
}

/** The [n]th occurrence after [anchor], always measured from the anchor (never from a clamped step). */
private fun recurrenceDay(date: LocalDate, saved: Int?): Int =
    saved?.takeIf { it > date.dayOfMonth && date.dayOfMonth == date.lengthOfMonth() } ?: date.dayOfMonth

private fun anchoredOccurrence(anchor: ZonedDateTime, rule: ReminderRepeatRule, zone: ZoneId, n: Long, savedDay: Int?): ZonedDateTime? {
    val interval = rule.interval.coerceAtLeast(1).toLong()
    val date = anchor.toLocalDate()
    val time = anchor.toLocalTime()
    fun inMonth(offset: Long): ZonedDateTime {
        val month = YearMonth.from(date).plusMonths(offset)
        val day = recurrenceDay(date, savedDay).coerceAtMost(month.lengthOfMonth())
        return ZonedDateTime.of(month.atDay(day), time, zone)
    }
    return when (rule.preset) {
        RepeatPreset.Hourly -> anchor.plusHours(n)
        RepeatPreset.Daily -> ZonedDateTime.of(date.plusDays(n), time, zone)
        RepeatPreset.Weekly -> ZonedDateTime.of(date.plusWeeks(n), time, zone)
        RepeatPreset.Biweekly -> ZonedDateTime.of(date.plusWeeks(2 * n), time, zone)
        RepeatPreset.Monthly -> inMonth(n)
        RepeatPreset.Every3Months -> inMonth(3 * n)
        RepeatPreset.Every6Months -> inMonth(6 * n)
        RepeatPreset.Yearly -> inMonth(12 * n)
        RepeatPreset.Custom -> when (rule.frequency) {
            CustomRepeatFrequency.Hourly -> anchor.plusHours(n * interval)
            CustomRepeatFrequency.Daily -> ZonedDateTime.of(date.plusDays(n * interval), time, zone)
            else -> null
        }
        else -> null
    }
}

internal fun advanceRepeatStep(
    current: ZonedDateTime,
    rule: ReminderRepeatRule,
    zone: ZoneId,
): ZonedDateTime {
    val interval = rule.interval.coerceAtLeast(1).toLong()
    val time = current.toLocalTime()
    return when (rule.preset) {
        RepeatPreset.Never -> current
        RepeatPreset.Hourly -> current.plusHours(1)
        RepeatPreset.Daily -> ZonedDateTime.of(current.toLocalDate().plusDays(1), time, zone)
        RepeatPreset.Weekdays -> {
            var next = current.toLocalDate().plusDays(1)
            while (next.dayOfWeek == DayOfWeek.SATURDAY || next.dayOfWeek == DayOfWeek.SUNDAY) {
                next = next.plusDays(1)
            }
            ZonedDateTime.of(next, time, zone)
        }
        RepeatPreset.Weekends -> {
            var next = current.toLocalDate().plusDays(1)
            while (next.dayOfWeek != DayOfWeek.SATURDAY && next.dayOfWeek != DayOfWeek.SUNDAY) {
                next = next.plusDays(1)
            }
            ZonedDateTime.of(next, time, zone)
        }
        RepeatPreset.Weekly -> ZonedDateTime.of(current.toLocalDate().plusWeeks(1), time, zone)
        RepeatPreset.Biweekly -> ZonedDateTime.of(current.toLocalDate().plusWeeks(2), time, zone)
        RepeatPreset.Monthly -> ZonedDateTime.of(current.toLocalDate().plusMonths(1), time, zone)
        RepeatPreset.Every3Months -> ZonedDateTime.of(current.toLocalDate().plusMonths(3), time, zone)
        RepeatPreset.Every6Months -> ZonedDateTime.of(current.toLocalDate().plusMonths(6), time, zone)
        RepeatPreset.Yearly -> ZonedDateTime.of(current.toLocalDate().plusYears(1), time, zone)
        RepeatPreset.Custom -> when (rule.frequency) {
            CustomRepeatFrequency.Hourly -> current.plusHours(interval)
            CustomRepeatFrequency.Daily -> ZonedDateTime.of(current.toLocalDate().plusDays(interval), time, zone)
            CustomRepeatFrequency.Weekly -> {
                val days = rule.weekdays.filter { it in 1..7 }.sorted()
                if (days.isEmpty()) {
                    ZonedDateTime.of(current.toLocalDate().plusWeeks(interval), time, zone)
                } else {
                    val currentIso = current.dayOfWeek.value
                    val nextInSameWeek = days.firstOrNull { it > currentIso }
                    val nextDate = if (nextInSameWeek != null) {
                        current.toLocalDate().plusDays((nextInSameWeek - currentIso).toLong())
                    } else {
                        val firstDay = days.first()
                        val weekStart = current.toLocalDate().minusDays((currentIso - 1).toLong()).plusWeeks(interval)
                        weekStart.plusDays((firstDay - 1).toLong())
                    }
                    ZonedDateTime.of(nextDate, time, zone)
                }
            }
            CustomRepeatFrequency.Monthly -> {
                val curDate = current.toLocalDate()
                val nextDate = when (rule.patternMode) {
                    RepeatPatternMode.OnThe -> {
                        val curYm = YearMonth.from(curDate)
                        val sameMonthTarget = resolveOnTheDate(curYm, rule.ordinal, rule.weekdayOption)
                        if (sameMonthTarget != null && sameMonthTarget.isAfter(curDate)) {
                            sameMonthTarget
                        } else {
                            var ym = curYm.plusMonths(interval)
                            var found = resolveOnTheDate(ym, rule.ordinal, rule.weekdayOption)
                            var step = 0
                            while (found == null && step++ < 24) {
                                ym = ym.plusMonths(interval)
                                found = resolveOnTheDate(ym, rule.ordinal, rule.weekdayOption)
                            }
                            found ?: ym.atEndOfMonth()
                        }
                    }
                    RepeatPatternMode.Each -> {
                        val selectedDays = rule.monthDays.filter { it in 1..31 }.sorted()
                            .ifEmpty { listOf(curDate.dayOfMonth) }
                        val curYm = YearMonth.from(curDate)
                        val sameMonthNext = selectedDays
                            .map { it.coerceIn(1, curYm.lengthOfMonth()) }
                            .distinct()
                            .firstOrNull { it > curDate.dayOfMonth }
                        if (sameMonthNext != null) {
                            curYm.atDay(sameMonthNext)
                        } else {
                            val nextYm = curYm.plusMonths(interval)
                            val nextDay = selectedDays.first().coerceIn(1, nextYm.lengthOfMonth())
                            nextYm.atDay(nextDay)
                        }
                    }
                }
                ZonedDateTime.of(nextDate, time, zone)
            }
            CustomRepeatFrequency.Yearly -> {
                val curDate = current.toLocalDate()
                val targetMonths = rule.yearMonths.filter { it in 0..11 }.map { it + 1 }.sorted()
                    .ifEmpty { listOf(curDate.monthValue) }
                val targetDays = rule.yearDays.filter { it in 1..31 }.sorted()
                    .ifEmpty { listOf(curDate.dayOfMonth) }

                fun candidatesInYear(year: Int): List<LocalDate> = buildList {
                    for (monthVal in targetMonths) {
                        val ym = YearMonth.of(year, monthVal)
                        when (rule.patternMode) {
                            RepeatPatternMode.OnThe -> {
                                resolveOnTheDate(ym, rule.ordinal, rule.weekdayOption)?.let(::add)
                            }
                            RepeatPatternMode.Each -> {
                                val maxD = ym.lengthOfMonth()
                                targetDays.filter { it <= maxD }.forEach { d -> add(ym.atDay(d)) }
                            }
                        }
                    }
                }.distinct().sorted()

                val sameYearNext = candidatesInYear(curDate.year).firstOrNull { it.isAfter(curDate) }
                val nextDate = sameYearNext ?: run {
                    var targetYear = curDate.year + interval.toInt()
                    var found: LocalDate? = null
                    var tries = 0
                    while (found == null && tries++ < 16) {
                        found = candidatesInYear(targetYear).firstOrNull()
                        if (found == null) targetYear += interval.toInt()
                    }
                    found ?: curDate.plusYears(interval)
                }
                ZonedDateTime.of(nextDate, time, zone)
            }
        }
    }
}

internal fun resolveOnTheDate(
    ym: YearMonth,
    ordinal: RepeatOrdinal,
    option: RepeatWeekdayOption,
): LocalDate? {
    val days = (1..ym.lengthOfMonth()).map { ym.atDay(it) }.filter { d ->
        when (option) {
            RepeatWeekdayOption.Sunday -> d.dayOfWeek == DayOfWeek.SUNDAY
            RepeatWeekdayOption.Monday -> d.dayOfWeek == DayOfWeek.MONDAY
            RepeatWeekdayOption.Tuesday -> d.dayOfWeek == DayOfWeek.TUESDAY
            RepeatWeekdayOption.Wednesday -> d.dayOfWeek == DayOfWeek.WEDNESDAY
            RepeatWeekdayOption.Thursday -> d.dayOfWeek == DayOfWeek.THURSDAY
            RepeatWeekdayOption.Friday -> d.dayOfWeek == DayOfWeek.FRIDAY
            RepeatWeekdayOption.Saturday -> d.dayOfWeek == DayOfWeek.SATURDAY
            RepeatWeekdayOption.Day -> true
            RepeatWeekdayOption.Weekday -> d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY
            RepeatWeekdayOption.Weekend -> d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
        }
    }
    if (days.isEmpty()) return null
    return when (ordinal) {
        RepeatOrdinal.First -> days.getOrNull(0)
        RepeatOrdinal.Second -> days.getOrNull(1)
        RepeatOrdinal.Third -> days.getOrNull(2)
        RepeatOrdinal.Fourth -> days.getOrNull(3)
        RepeatOrdinal.Fifth -> days.getOrNull(4)
        RepeatOrdinal.Last -> days.lastOrNull()
    }
}

internal fun collectReminderTags(userLists: List<UserList>): List<String> =
    userLists
        .asSequence()
        .filter { !it.isGroup && it.listType != UserListType.SmartList }
        .flatMap { it.reminders.asSequence() }
        .flatMap { it.tags.asSequence() }
        .map { it.trim().removePrefix("#").trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .sortedBy { it.lowercase() }
        .toList()

internal fun tagBrowserFilters(selectedTags: List<String>): SmartListFiltersState =
    if (selectedTags.isEmpty()) {
        SmartListFiltersState(tags = TagsFilterOption.AnyTag)
    } else {
        SmartListFiltersState(
            tags = TagsFilterOption.AllSelectedTags,
            includedTags = selectedTags,
        )
    }

private fun replaceTagList(tags: List<String>, oldTag: String, newTag: String?): List<String> =
    tags.mapNotNull { item ->
        val cleaned = item.trim().removePrefix("#").trim()
        when {
            cleaned.isEmpty() -> null
            cleaned.equals(oldTag, ignoreCase = true) -> newTag
            else -> cleaned
        }
    }.distinctBy { it.lowercase() }

internal fun renameTagInLists(userLists: List<UserList>, oldTag: String, newTag: String): List<UserList> {
    val cleanOld = oldTag.trim().removePrefix("#").trim()
    val cleanNew = newTag.trim().removePrefix("#").trim()
    if (cleanOld.isEmpty() || cleanNew.isEmpty()) return userLists
    return userLists.map { list ->
        val updatedReminders = list.reminders.map { rem ->
            val nextTags = replaceTagList(rem.tags, cleanOld, cleanNew)
            val nextSubtasks = rem.subtasks.map { sub ->
                val details = sub.details
                if (details == null) sub
                else {
                    val subTags = replaceTagList(details.tags, cleanOld, cleanNew)
                    if (subTags == details.tags) sub else sub.copy(details = details.copy(tags = subTags))
                }
            }
            if (nextTags == rem.tags && nextSubtasks == rem.subtasks) rem else rem.copy(tags = nextTags, subtasks = nextSubtasks)
        }
        val updatedFilters = list.smartFilters?.let { filters ->
            val nextInc = replaceTagList(filters.includedTags, cleanOld, cleanNew)
            val nextExc = replaceTagList(filters.excludedTags, cleanOld, cleanNew)
            if (nextInc == filters.includedTags && nextExc == filters.excludedTags) filters
            else filters.copy(includedTags = nextInc, excludedTags = nextExc)
        }
        if (updatedReminders == list.reminders && updatedFilters == list.smartFilters) list
        else list.copy(reminders = updatedReminders, smartFilters = updatedFilters)
    }
}

internal fun deleteTagFromLists(userLists: List<UserList>, tag: String): List<UserList> {
    val cleanTarget = tag.trim().removePrefix("#").trim()
    if (cleanTarget.isEmpty()) return userLists
    return userLists.map { list ->
        val updatedReminders = list.reminders.map { rem ->
            val nextTags = replaceTagList(rem.tags, cleanTarget, null)
            val nextSubtasks = rem.subtasks.map { sub ->
                val details = sub.details
                if (details == null) sub
                else {
                    val subTags = replaceTagList(details.tags, cleanTarget, null)
                    if (subTags == details.tags) sub else sub.copy(details = details.copy(tags = subTags))
                }
            }
            if (nextTags == rem.tags && nextSubtasks == rem.subtasks) rem else rem.copy(tags = nextTags, subtasks = nextSubtasks)
        }
        val updatedFilters = list.smartFilters?.let { filters ->
            val nextInc = replaceTagList(filters.includedTags, cleanTarget, null)
            val nextExc = replaceTagList(filters.excludedTags, cleanTarget, null)
            if (nextInc == filters.includedTags && nextExc == filters.excludedTags) filters
            else filters.copy(includedTags = nextInc, excludedTags = nextExc)
        }
        if (updatedReminders == list.reminders && updatedFilters == list.smartFilters) list
        else list.copy(reminders = updatedReminders, smartFilters = updatedFilters)
    }
}

internal fun updateTagCatalogPrefs(context: Context, oldTag: String, newTag: String?) {
    val prefs = context.applicationContext.getSharedPreferences("reminder_tag_catalog", Context.MODE_PRIVATE)
    val current = prefs.getStringSet("tags", emptySet())?.toSet().orEmpty()
    val cleanOld = oldTag.trim().removePrefix("#").trim()
    val cleanNew = newTag?.trim()?.removePrefix("#")?.trim()?.takeIf { it.isNotEmpty() }
    val next = current
        .filterNot { it.trim().removePrefix("#").trim().equals(cleanOld, ignoreCase = true) }
        .toMutableSet()
        .apply { if (cleanNew != null) add(cleanNew) }
    prefs.edit().putStringSet("tags", next).apply()
    if (cleanOld.isNotEmpty()) {
    }
}
