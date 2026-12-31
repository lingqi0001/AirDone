package com.todo.app

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

internal data class NewReminderDraft(
    val editingReminderId: String? = null,
    val title: String = "",
    val notes: String = "",
    val url: String = "",
    val webLinks: List<ReminderWebLink> = emptyList(),
    val dateEnabled: Boolean = false,
    val selectedDate: LocalDate = LocalDate.now(),
    val timeEnabled: Boolean = false,
    val selectedTime: LocalTime = defaultReminderTime(),
    val timeZoneId: String = ZoneId.systemDefault().id,
    val urgent: Boolean = false,
    val repeatPreset: RepeatPreset = RepeatPreset.Never,
    val customFrequency: CustomRepeatFrequency = CustomRepeatFrequency.Daily,
    val customInterval: Int = 1,
    val customWeekdays: Set<Int> = emptySet(),
    val customMonthDays: Set<Int> = emptySet(),
    val customYearMonths: Set<Int> = emptySet(),
    val customYearDays: Set<Int> = emptySet(),
    val customPatternMode: RepeatPatternMode = RepeatPatternMode.Each,
    val customOrdinal: RepeatOrdinal = RepeatOrdinal.First,
    val customWeekdayOption: RepeatWeekdayOption = RepeatWeekdayOption.Sunday,
    val repeatEndType: RepeatEndType = RepeatEndType.Never,
    val repeatEndDate: LocalDate? = null,
    val targetListId: String = "reminders",
    val priority: Int = 0,
    val flagged: Boolean = false,
    val sectionId: String? = null,
    val earlyReminderMinutes: Int? = null,
    val tags: List<String> = emptyList(),
    val subtasks: List<ReminderSubtask> = emptyList(),
    val locationEnabled: Boolean = false,
    val locationPreset: ReminderLocationPreset = ReminderLocationPreset.None,
    val locationName: String = "",
    val locationTrigger: LocationTriggerType = LocationTriggerType.Arriving,
    /** Coordinates chosen here or synced from iCloud, and the place they belong to. */
    val locationLatitude: Double? = null,
    val locationLongitude: Double? = null,
    val coordinatesPlace: String? = null,
    val whenMessagingEnabled: Boolean = false,
    val messagingContactName: String = "",
    val imageUris: List<String> = emptyList(),
    val isNotesExpanded: Boolean = false,
    val isCalendarExpanded: Boolean = false,
    val isTimePickerExpanded: Boolean = false,
) {
    val canSave: Boolean get() = title.isNotBlank()

    val hasChanges: Boolean
        get() = title.isNotEmpty() ||
            notes.isNotEmpty() ||
            url.isNotEmpty() ||
            webLinks.isNotEmpty() ||
            dateEnabled ||
            timeEnabled ||
            urgent ||
            repeatPreset != RepeatPreset.Never ||
            earlyReminderMinutes != null ||
            priority != 0 ||
            flagged ||
            tags.isNotEmpty() ||
            subtasks.isNotEmpty() ||
            locationEnabled ||
            whenMessagingEnabled ||
            imageUris.isNotEmpty()

    fun effectiveEndDate(): LocalDate {
        val current = repeatEndDate ?: selectedDate
        return if (current.isBefore(selectedDate)) selectedDate else current
    }

    fun toRepeatRule(): ReminderRepeatRule? {
        if (!dateEnabled || repeatPreset == RepeatPreset.Never) return null
        val endDate = if (repeatEndType == RepeatEndType.OnDate) effectiveEndDate().toEpochDay() else null
        return ReminderRepeatRule(
            preset = repeatPreset,
            frequency = customFrequency,
            interval = customInterval.coerceAtLeast(1),
            weekdays = customWeekdays,
            monthDays = customMonthDays,
            yearMonths = customYearMonths,
            yearDays = customYearDays,
            patternMode = customPatternMode,
            ordinal = customOrdinal,
            weekdayOption = customWeekdayOption,
            endType = repeatEndType,
            endDateEpochDay = endDate,
        )
    }

    fun computeDueMillis(): Long? {
        if (!dateEnabled) return null
        val zone = runCatching { ZoneId.of(timeZoneId) }.getOrElse { ZoneId.systemDefault() }
        val time = if (timeEnabled) selectedTime else LocalTime.of(23, 59)
        return ZonedDateTime.of(selectedDate, time, zone).toInstant().toEpochMilli()
    }

    fun withCustomPlace(place: PlaceCandidate): NewReminderDraft = copy(
        locationEnabled = true,
        locationPreset = ReminderLocationPreset.Custom,
        locationName = place.name.trim(),
        locationLatitude = place.latitude,
        locationLongitude = place.longitude,
        coordinatesPlace = coordinatesPlaceKey(ReminderLocationPreset.Custom, place.name.trim()),
    )

    /** Coordinates stay only while the location is still on and still names the same place. */
    private val keepsCoordinates: Boolean
        get() = locationEnabled && coordinatesPlace != null &&
            coordinatesPlace == coordinatesPlaceKey(locationPreset, locationName.trim())

    fun toReminder(
        existingCreatedAt: Long? = null,
        completed: Boolean = false,
        existingCompletedAt: Long? = null,
    ): ListReminder = ListReminder(
        id = editingReminderId ?: newContentId(),
        title = title.trim(),
        notes = notes,
        completed = completed,
        completedAt = if (completed) existingCompletedAt ?: System.currentTimeMillis() else null,
        sectionId = sectionId,
        createdAt = existingCreatedAt ?: System.currentTimeMillis(),
        dueAt = computeDueMillis(),
        priority = priority,
        url = resolveWebLinks(url, webLinks).firstOrNull()?.url ?: normalizeUrlWithHttps(url),
        webLinks = resolveWebLinks(url, webLinks),
        dateEnabled = dateEnabled,
        timeEnabled = dateEnabled && timeEnabled,
        timeZoneId = if (dateEnabled && timeEnabled) timeZoneId else null,
        urgent = dateEnabled && timeEnabled && urgent,
        flagged = flagged,
        repeatRule = toRepeatRule(),
        earlyReminderMinutes = if (dateEnabled) earlyReminderMinutes else null,
        tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        subtasks = subtasks.filter { it.title.isNotBlank() },
        locationEnabled = locationEnabled,
        locationPreset = if (locationEnabled) locationPreset else ReminderLocationPreset.None,
        locationName = if (locationEnabled) locationName.trim() else "",
        locationTrigger = locationTrigger,
        locationLatitude = if (keepsCoordinates) locationLatitude else null,
        locationLongitude = if (keepsCoordinates) locationLongitude else null,
        whenMessagingEnabled = whenMessagingEnabled,
        messagingContactName = if (whenMessagingEnabled) messagingContactName.trim() else "",
        imageUris = imageUris,
    )

    companion object {
        fun fromReminder(reminder: ListReminder, listId: String): NewReminderDraft {
            val zoneId = reminder.timeZoneId ?: ZoneId.systemDefault().id
            val zone = runCatching { ZoneId.of(zoneId) }.getOrElse { ZoneId.systemDefault() }
            val zoned = reminder.dueAt?.let { Instant.ofEpochMilli(it).atZone(zone) }
            val rule = reminder.repeatRule
            return NewReminderDraft(
                editingReminderId = reminder.id,
                title = reminder.title,
                notes = reminder.notes,
                url = reminder.url,
                webLinks = resolveWebLinks(reminder.url, reminder.webLinks),
                dateEnabled = reminder.dateEnabled && reminder.dueAt != null,
                selectedDate = zoned?.toLocalDate() ?: LocalDate.now(zone),
                timeEnabled = reminder.timeEnabled && zoned != null,
                selectedTime = zoned?.toLocalTime() ?: defaultReminderTime(),
                timeZoneId = zoneId,
                urgent = reminder.urgent,
                repeatPreset = rule?.preset ?: RepeatPreset.Never,
                customFrequency = rule?.frequency ?: CustomRepeatFrequency.Daily,
                customInterval = rule?.interval ?: 1,
                customWeekdays = rule?.weekdays ?: emptySet(),
                customMonthDays = rule?.monthDays ?: emptySet(),
                customYearMonths = rule?.yearMonths ?: emptySet(),
                customYearDays = rule?.yearDays ?: emptySet(),
                customPatternMode = rule?.patternMode ?: RepeatPatternMode.Each,
                customOrdinal = rule?.ordinal ?: RepeatOrdinal.First,
                customWeekdayOption = rule?.weekdayOption ?: RepeatWeekdayOption.Sunday,
                repeatEndType = rule?.endType ?: RepeatEndType.Never,
                repeatEndDate = rule?.endDateEpochDay?.let { LocalDate.ofEpochDay(it) },
                targetListId = listId,
                priority = reminder.priority,
                flagged = reminder.flagged,
                sectionId = reminder.sectionId,
                earlyReminderMinutes = reminder.earlyReminderMinutes,
                tags = reminder.tags,
                subtasks = reminder.subtasks,
                locationEnabled = reminder.locationEnabled,
                locationPreset = reminder.locationPreset,
                locationName = reminder.locationName,
                locationTrigger = reminder.locationTrigger,
                locationLatitude = reminder.locationLatitude,
                locationLongitude = reminder.locationLongitude,
                coordinatesPlace = if (reminder.locationLatitude != null && reminder.locationLongitude != null) {
                    coordinatesPlaceKey(reminder.locationPreset, reminder.locationName.trim())
                } else {
                    null
                },
                whenMessagingEnabled = reminder.whenMessagingEnabled,
                messagingContactName = reminder.messagingContactName,
                imageUris = reminder.imageUris,
                isNotesExpanded = reminder.notes.isNotEmpty() || reminder.url.isNotEmpty() || reminder.webLinks.isNotEmpty(),
            )
        }
    }
}

private fun coordinatesPlaceKey(preset: ReminderLocationPreset, name: String): String =
    "${preset.storageKey}|$name"

internal fun defaultReminderTime(now: LocalTime = LocalTime.now()): LocalTime {
    val totalMinutes = now.hour * 60 + now.minute
    val rounded = ((totalMinutes + 4) / 5) * 5
    return if (rounded >= 24 * 60) LocalTime.of(23, 55)
    else LocalTime.of(rounded / 60, rounded % 60)
}

internal fun roundTo5Minutes(time: LocalTime): LocalTime {
    val total = time.hour * 60 + ((time.minute + 2) / 5) * 5
    val clamped = total.coerceIn(0, 23 * 60 + 55)
    return LocalTime.of(clamped / 60, clamped % 60)
}

internal fun formatDateSubtitle(
    date: LocalDate,
    today: LocalDate = LocalDate.now(),
    locale: Locale = Locale.getDefault(),
): String {
    val isZh = locale.language == "zh"
    return when (date) {
        today -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_today, isZh)
        today.plusDays(1) -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_tomorrow, isZh)
        today.minusDays(1) -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_yesterday, isZh)
        else -> {
            val patternId = if (date.year == today.year) R.string.reminder_date_month_day else R.string.reminder_date_full
            val pattern = SharedText.stringForLanguage(patternId, isZh)
            date.format(DateTimeFormatter.ofPattern(pattern, locale))
        }
    }
}

internal fun formatEndDatePill(
    date: LocalDate,
    locale: Locale = Locale.getDefault(),
): String {
    val pattern = SharedText.stringForLanguage(R.string.reminder_date_full, locale.language == "zh")
    return date.format(DateTimeFormatter.ofPattern(pattern, locale))
}

internal fun formatTimeSubtitle(
    time: LocalTime,
    is24Hour: Boolean,
    locale: Locale = Locale.getDefault(),
): String {
    val pattern = if (is24Hour) "HH:mm" else "h:mm a"
    return time.format(DateTimeFormatter.ofPattern(pattern, locale))
}

internal fun repeatPresetLabel(preset: RepeatPreset, isZh: Boolean): String = when (preset) {
    RepeatPreset.Never -> SharedText.string(R.string.repeat_never)
    RepeatPreset.Hourly -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_hourly, isZh)
    RepeatPreset.Daily -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_daily, isZh)
    RepeatPreset.Weekdays -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_weekdays, isZh)
    RepeatPreset.Weekends -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_weekends, isZh)
    RepeatPreset.Weekly -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_weekly, isZh)
    RepeatPreset.Biweekly -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_biweekly, isZh)
    RepeatPreset.Monthly -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_monthly, isZh)
    RepeatPreset.Every3Months -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_every_3_months, isZh)
    RepeatPreset.Every6Months -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_every_6_months, isZh)
    RepeatPreset.Yearly -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_yearly, isZh)
    RepeatPreset.Custom -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_custom, isZh)
}

internal fun customFrequencyLabel(frequency: CustomRepeatFrequency, isZh: Boolean): String = when (frequency) {
    CustomRepeatFrequency.Hourly -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_hourly, isZh)
    CustomRepeatFrequency.Daily -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_daily, isZh)
    CustomRepeatFrequency.Weekly -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_weekly, isZh)
    CustomRepeatFrequency.Monthly -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_monthly, isZh)
    CustomRepeatFrequency.Yearly -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_yearly, isZh)
}

internal fun interface RepeatResourceText {
    fun get(resourceId: Int, quantity: Int?, vararg arguments: Any): String
}

private fun repeatResourceText(isZh: Boolean): RepeatResourceText = RepeatResourceText { id, quantity, arguments ->
    if (quantity == null) SharedText.stringForLanguage(id, isZh, *arguments)
    else SharedText.quantityForLanguage(id, quantity, isZh, *arguments)
}

internal fun customFrequencyUnitLabel(
    frequency: CustomRepeatFrequency,
    interval: Int,
    isZh: Boolean,
    text: RepeatResourceText = repeatResourceText(isZh),
): String {
    val unit = when (frequency) {
        CustomRepeatFrequency.Hourly -> R.plurals.copy_repeat_unit_hour
        CustomRepeatFrequency.Daily -> R.plurals.reminder_day_unit
        CustomRepeatFrequency.Weekly -> R.plurals.copy_repeat_unit_week
        CustomRepeatFrequency.Monthly -> R.plurals.copy_repeat_unit_month
        CustomRepeatFrequency.Yearly -> R.plurals.copy_repeat_unit_year
    }
    return text.get(unit, interval.coerceAtLeast(1))
}

private fun formatOrdinalDay(day: Int, text: RepeatResourceText): String {
    val mod100 = day % 100
    val format = when {
        mod100 in 11..13 -> R.string.reminder_repeat_day_other
        day % 10 == 1 -> R.string.reminder_repeat_day_first
        day % 10 == 2 -> R.string.reminder_repeat_day_second
        day % 10 == 3 -> R.string.reminder_repeat_day_third
        else -> R.string.reminder_repeat_day_other
    }
    return text.get(format, null, day)
}

internal fun repeatOrdinalLabel(ordinal: RepeatOrdinal, isZh: Boolean, text: RepeatResourceText = repeatResourceText(isZh)): String = text.get(
    when (ordinal) {
        RepeatOrdinal.First -> R.string.copy_repeat_ordinal_first
        RepeatOrdinal.Second -> R.string.copy_repeat_ordinal_second
        RepeatOrdinal.Third -> R.string.copy_repeat_ordinal_third
        RepeatOrdinal.Fourth -> R.string.copy_repeat_ordinal_fourth
        RepeatOrdinal.Fifth -> R.string.copy_repeat_ordinal_fifth
        RepeatOrdinal.Last -> R.string.copy_repeat_ordinal_last
    },
    null,
)

internal fun repeatWeekdayOptionLabel(option: RepeatWeekdayOption, isZh: Boolean, text: RepeatResourceText = repeatResourceText(isZh)): String = text.get(
    when (option) {
        RepeatWeekdayOption.Sunday -> R.string.copy_repeat_option_sunday
        RepeatWeekdayOption.Monday -> R.string.copy_repeat_option_monday
        RepeatWeekdayOption.Tuesday -> R.string.copy_repeat_option_tuesday
        RepeatWeekdayOption.Wednesday -> R.string.copy_repeat_option_wednesday
        RepeatWeekdayOption.Thursday -> R.string.copy_repeat_option_thursday
        RepeatWeekdayOption.Friday -> R.string.copy_repeat_option_friday
        RepeatWeekdayOption.Saturday -> R.string.copy_repeat_option_saturday
        RepeatWeekdayOption.Day -> R.string.copy_repeat_option_day
        RepeatWeekdayOption.Weekday -> R.string.copy_repeat_option_weekday
        RepeatWeekdayOption.Weekend -> R.string.copy_repeat_option_weekend
    },
    null,
)

private fun formatRepeatList(items: List<String>, text: RepeatResourceText): String = when (items.size) {
    0 -> ""
    1 -> items[0]
    2 -> text.get(R.string.reminder_repeat_list_pair, null, items[0], items[1])
    else -> text.get(
        R.string.reminder_repeat_list_last, null,
        items.dropLast(1).joinToString(text.get(R.string.reminder_repeat_list_separator, null)),
        items.last(),
    )
}

private fun formatOrdinalDayList(days: Set<Int>, text: RepeatResourceText): String =
    formatRepeatList(days.filter { it in 1..31 }.sorted().map { formatOrdinalDay(it, text) }, text)

internal fun buildCustomRepeatCompactSummary(
    frequency: CustomRepeatFrequency,
    interval: Int,
    weekdays: Set<Int>,
    monthDays: Set<Int>,
    yearMonths: Set<Int>,
    yearDays: Set<Int>,
    patternMode: RepeatPatternMode = RepeatPatternMode.Each,
    ordinal: RepeatOrdinal = RepeatOrdinal.First,
    weekdayOption: RepeatWeekdayOption = RepeatWeekdayOption.Sunday,
    locale: Locale = Locale.getDefault(),
): String {
    val isZh = locale.language == "zh"
    val n = interval.coerceAtLeast(1)
    val hasSpecificDetail = when (frequency) {
        CustomRepeatFrequency.Hourly, CustomRepeatFrequency.Daily -> false
        CustomRepeatFrequency.Weekly -> weekdays.isNotEmpty()
        CustomRepeatFrequency.Monthly -> patternMode == RepeatPatternMode.OnThe || monthDays.isNotEmpty()
        CustomRepeatFrequency.Yearly -> patternMode == RepeatPatternMode.OnThe || yearMonths.isNotEmpty() || yearDays.isNotEmpty()
    }
    if (n == 1 && !hasSpecificDetail) {
        return customFrequencyLabel(frequency, isZh)
    }
    val text = repeatResourceText(isZh)
    return if (isZh) {
        val base = if (n == 1) customFrequencyLabel(frequency, true)
        else text.get(R.string.reminder_repeat_compact_prefix, null, n, customFrequencyUnitLabel(frequency, n, true))
        when (frequency) {
            CustomRepeatFrequency.Weekly -> if (weekdays.isNotEmpty()) {
                val names = weekdays.sorted().joinToString(text.get(R.string.reminder_repeat_list_separator, null)) {
                    DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, locale)
                }
                text.get(R.string.reminder_repeat_compact_on_weekdays, null, base, names)
            } else base
            CustomRepeatFrequency.Monthly -> when {
                patternMode == RepeatPatternMode.OnThe ->
                    text.get(R.string.reminder_repeat_compact_on_ordinal, null, base, repeatOrdinalLabel(ordinal, true), repeatWeekdayOptionLabel(weekdayOption, true))
                monthDays.isNotEmpty() -> text.get(R.string.reminder_repeat_compact_on_days, null, base, formatOrdinalDayList(monthDays, text))
                else -> base
            }
            CustomRepeatFrequency.Yearly -> {
                val months = yearMonths.filter { it in 0..11 }.sorted()
                val monthText = formatRepeatList(months.map { text.get(R.string.reminder_repeat_numeric_month, null, it + 1) }, text)
                val dayText = when {
                    patternMode == RepeatPatternMode.OnThe ->
                        "${repeatOrdinalLabel(ordinal, true)}${repeatWeekdayOptionLabel(weekdayOption, true)}"
                    yearDays.isNotEmpty() -> formatOrdinalDayList(yearDays, text)
                    else -> ""
                }
                val combined = listOf(monthText, dayText).filter { it.isNotEmpty() }.joinToString(" ")
                if (combined.isNotEmpty()) text.get(R.string.reminder_repeat_compact_year_detail, null, base, combined) else base
            }
            else -> base
        }
    } else {
        val base = if (n == 1) customFrequencyLabel(frequency, false)
        else text.get(R.string.reminder_repeat_compact_prefix, null, n, customFrequencyUnitLabel(frequency, n, false))
        when (frequency) {
            CustomRepeatFrequency.Weekly -> if (weekdays.isNotEmpty()) {
                val names = weekdays.sorted().joinToString(text.get(R.string.reminder_repeat_list_separator, null)) {
                    DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, locale)
                }
                text.get(R.string.reminder_repeat_compact_on_weekdays, null, base, names)
            } else base
            CustomRepeatFrequency.Monthly -> when {
                patternMode == RepeatPatternMode.OnThe ->
                    text.get(R.string.reminder_repeat_compact_on_ordinal, null, base, repeatOrdinalLabel(ordinal, false), repeatWeekdayOptionLabel(weekdayOption, false))
                monthDays.isNotEmpty() -> text.get(R.string.reminder_repeat_compact_on_days, null, base, formatOrdinalDayList(monthDays, text))
                else -> base
            }
            CustomRepeatFrequency.Yearly -> {
                val monthText = yearMonths.filter { it in 0..11 }.sorted()
                    .map { Month.of(it + 1).getDisplayName(TextStyle.SHORT, locale) }
                    .let { formatRepeatList(it, text) }
                val dayText = when {
                    patternMode == RepeatPatternMode.OnThe ->
                        text.get(R.string.reminder_repeat_event_year_ordinal, null, repeatOrdinalLabel(ordinal, false), repeatWeekdayOptionLabel(weekdayOption, false))
                    yearDays.isNotEmpty() -> text.get(R.string.reminder_repeat_event_year_days, null, formatOrdinalDayList(yearDays, text))
                    else -> ""
                }
                val parts = listOfNotNull(
                    monthText.takeIf { it.isNotEmpty() }?.let { text.get(R.string.reminder_repeat_event_in_months, null, it) },
                    dayText.takeIf { it.isNotEmpty() },
                ).joinToString(" ")
                if (parts.isNotEmpty()) text.get(R.string.reminder_repeat_compact_year_detail, null, base, parts) else base
            }
            else -> base
        }
    }
}

internal fun buildCustomRepeatDescription(
    frequency: CustomRepeatFrequency,
    interval: Int,
    weekdays: Set<Int>,
    monthDays: Set<Int>,
    yearMonths: Set<Int>,
    yearDays: Set<Int>,
    patternMode: RepeatPatternMode = RepeatPatternMode.Each,
    ordinal: RepeatOrdinal = RepeatOrdinal.First,
    weekdayOption: RepeatWeekdayOption = RepeatWeekdayOption.Sunday,
    locale: Locale = Locale.getDefault(),
    text: RepeatResourceText = repeatResourceText(locale.language == "zh"),
): String {
    val isZh = locale.language == "zh"
    val n = interval.coerceAtLeast(1)
    val unit = customFrequencyUnitLabel(frequency, n, isZh, text)
    val prefix = if (n == 1) text.get(R.string.reminder_repeat_event_prefix_once, null, unit)
    else text.get(R.string.reminder_repeat_event_prefix_many, null, n, unit)
    fun unqualified() = text.get(R.string.reminder_repeat_event_unqualified, null, prefix)
    fun ordinalText() = repeatOrdinalLabel(ordinal, isZh, text)
    fun weekdayText() = repeatWeekdayOptionLabel(weekdayOption, isZh, text)

    return when (frequency) {
        CustomRepeatFrequency.Hourly, CustomRepeatFrequency.Daily -> unqualified()
        CustomRepeatFrequency.Weekly -> {
            if (weekdays.isEmpty()) unqualified()
            else {
                val names = weekdays.sorted().joinToString(text.get(R.string.reminder_repeat_list_separator, null)) {
                    DayOfWeek.of(it).getDisplayName(TextStyle.FULL, locale)
                }
                text.get(R.string.reminder_repeat_event_on_weekdays, null, prefix, names)
            }
        }
        CustomRepeatFrequency.Monthly -> when {
            patternMode == RepeatPatternMode.OnThe ->
                text.get(R.string.reminder_repeat_event_on_ordinal, null, prefix, ordinalText(), weekdayText())
            monthDays.isNotEmpty() ->
                text.get(R.string.reminder_repeat_event_on_days, null, prefix, formatOrdinalDayList(monthDays, text))
            else -> unqualified()
        }
        CustomRepeatFrequency.Yearly -> {
            val months = yearMonths.filter { it in 0..11 }.sorted()
            val monthText = formatRepeatList(months.map { month ->
                if (isZh) text.get(R.string.reminder_repeat_numeric_month, null, month + 1)
                else Month.of(month + 1).getDisplayName(TextStyle.FULL, locale)
            }, text)
            val dayText = when {
                patternMode == RepeatPatternMode.OnThe ->
                    text.get(R.string.reminder_repeat_event_year_ordinal, null, ordinalText(), weekdayText())
                yearDays.isNotEmpty() ->
                    text.get(R.string.reminder_repeat_event_year_days, null, formatOrdinalDayList(yearDays, text))
                else -> ""
            }
            val detail = listOfNotNull(
                monthText.takeIf { it.isNotEmpty() }?.let { text.get(R.string.reminder_repeat_event_in_months, null, it) },
                dayText.takeIf { it.isNotEmpty() },
            ).joinToString(text.get(R.string.reminder_repeat_year_detail_separator, null))
            if (detail.isEmpty()) unqualified() else text.get(R.string.reminder_repeat_event_year_detail, null, prefix, detail)
        }
    }
}

internal fun timeZoneCityDisplayName(
    zoneId: String,
    locale: Locale = Locale.getDefault(),
): String {
    val tail = zoneId.substringAfterLast('/').replace('_', ' ')
    if (tail.isNotBlank() && zoneId.contains('/')) return tail
    return runCatching {
        java.util.TimeZone.getTimeZone(zoneId).getDisplayName(false, java.util.TimeZone.LONG, locale)
    }.getOrDefault(zoneId)
}

internal fun normalizeUrlWithHttps(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    if (trimmed.contains("://") ||
        trimmed.startsWith("mailto:", ignoreCase = true) ||
        trimmed.startsWith("tel:", ignoreCase = true)
    ) {
        return trimmed
    }
    return "https://$trimmed"
}

internal fun extractUrlHostLabel(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return ""
    val normalized = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    return runCatching {
        val host = java.net.URI(normalized).host?.removePrefix("www.")
        if (!host.isNullOrBlank()) host else trimmed.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/')
    }.getOrDefault(trimmed.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/'))
}

internal fun earlyReminderOptions(): List<Int?> = listOf(
    null,
    0,
    5,
    15,
    30,
    60,
    120,
    1440,
    2880,
    10080,
    43200,
)

internal fun earlyReminderLabel(minutes: Int?, isZh: Boolean): String = when (minutes) {
    null -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_none, isZh)
    0 -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_on_time, isZh)
    5 -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_5_minutes_before, isZh)
    15 -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_15_minutes_before, isZh)
    30 -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_30_minutes_before, isZh)
    60 -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_1_hour_before, isZh)
    120 -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_2_hours_before, isZh)
    1440 -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_1_day_before, isZh)
    2880 -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_2_days_before, isZh)
    10080 -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_1_week_before, isZh)
    43200 -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_1_month_before, isZh)
    else -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_min_before, isZh, "${minutes}")
}

internal fun quickLocationPreset(label: String): ReminderLocationPreset {
    val text = label.trim().lowercase(java.util.Locale.ROOT)
    return when {
        text in MatchTerms.locationPresetAliases("getting_in") -> ReminderLocationPreset.GettingIn
        text in MatchTerms.locationPresetAliases("getting_out") -> ReminderLocationPreset.GettingOut
        text in MatchTerms.locationPresetAliases("home") -> ReminderLocationPreset.Home
        else -> ReminderLocationPreset.Current
    }
}

internal fun locationTriggerLabel(trigger: LocationTriggerType, isZh: Boolean): String = when (trigger) {
    LocationTriggerType.Arriving -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_arriving, isZh)
    LocationTriggerType.Leaving -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_leaving, isZh)
}

internal fun locationDefaultTitle(preset: ReminderLocationPreset, isZh: Boolean): String = when (preset) {
    ReminderLocationPreset.None -> ""
    ReminderLocationPreset.Current -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_current_location, isZh)
    ReminderLocationPreset.Home -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_my_home, isZh)
    ReminderLocationPreset.GettingIn -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_getting_in_the_car, isZh)
    ReminderLocationPreset.GettingOut -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_getting_out_of_the_car, isZh)
    ReminderLocationPreset.Custom -> SharedText.stringForLanguage(R.string.copy_new_reminder_draft_custom_location, isZh)
}

internal fun formatCompletedTimestamp(
    completedAt: Long,
    completedPrefix: String,
    is24Hour: Boolean,
    locale: Locale = Locale.getDefault(),
): String {
    val zoned = Instant.ofEpochMilli(completedAt).atZone(ZoneId.systemDefault())
    val day = formatDateSubtitle(zoned.toLocalDate(), locale = locale)
    val time = formatTimeSubtitle(zoned.toLocalTime(), is24Hour = is24Hour, locale = locale)
    return SharedText.stringForLanguage(R.string.reminder_completed_timestamp, locale.language == "zh", completedPrefix, day, time)
}

internal fun formatInlineDateChip(
    date: LocalDate,
    today: LocalDate = LocalDate.now(),
    locale: Locale = Locale.getDefault(),
    readText: (Int) -> String = { SharedText.stringForLanguage(it, locale.language == "zh") },
): String {
    return when (date) {
        today -> readText(R.string.copy_new_reminder_draft_today)
        today.plusDays(1) -> readText(R.string.copy_new_reminder_draft_tomorrow)
        today.minusDays(1) -> readText(R.string.copy_new_reminder_draft_yesterday)
        else -> {
            val pattern = readText(R.string.reminder_date_compact)
            date.format(DateTimeFormatter.ofPattern(pattern, locale))
        }
    }
}

internal enum class TodayTimeBucket {
    Morning,
    Afternoon,
    Tonight,
}

internal fun classifyTodayBucket(
    reminder: ListReminder,
    zone: ZoneId = ZoneId.systemDefault(),
): TodayTimeBucket {
    if (!reminder.timeEnabled || reminder.dueAt == null) return TodayTimeBucket.Morning
    val hour = Instant.ofEpochMilli(reminder.dueAt).atZone(zone).hour
    return when {
        hour < 12 -> TodayTimeBucket.Morning
        hour < 18 -> TodayTimeBucket.Afternoon
        else -> TodayTimeBucket.Tonight
    }
}

internal sealed interface ScheduledBucket {
    val key: String
    val defaultDraftDate: LocalDate

    data class DayBucket(
        val date: LocalDate,
        val isToday: Boolean,
        val isTomorrow: Boolean,
        val isOverdue: Boolean = false,
    ) : ScheduledBucket {
        override val key: String get() = "day:$date"
        override val defaultDraftDate: LocalDate get() = date
    }

    data class RestOfMonthBucket(
        val startDate: LocalDate,
        val endDateInclusive: LocalDate,
        val month: java.time.Month,
        val year: Int,
    ) : ScheduledBucket {
        override val key: String get() = "rest:$year-${month.value}"
        override val defaultDraftDate: LocalDate get() = startDate
    }

    data class MonthBucket(
        val yearMonth: java.time.YearMonth,
    ) : ScheduledBucket {
        override val key: String get() = "month:$yearMonth"
        override val defaultDraftDate: LocalDate get() = yearMonth.atDay(1)
    }
}

/**
 * Builds the Apple Reminders Scheduled timeline starting at [today]:
 * - Day 1 (`today`) + Days 2..7 (`today + 1`..`today + 6`) = 7 individual day sections.
 * - If the 7th day (`today + 6`) is not the last day of its month, emits `RestOfMonthBucket`
 *   covering `today + 7`..end of that month (e.g. Dec 1 as day 7 -> "Rest of December";
 *   Nov 29 as day 7 -> "Rest of November").
 * - Then emits consecutive full `MonthBucket` entries through 12 months ahead (`today`'s month next year),
 *   plus any later months that contain scheduled active reminders.
 */
internal fun buildScheduledTimelineBuckets(
    today: LocalDate,
    reminders: List<ListReminder>,
    zone: ZoneId = ZoneId.systemDefault(),
): List<ScheduledBucket> = buildList {
    // Emit one DayBucket per distinct overdue date (< today) that has active scheduled reminders,
    // ordered chronologically (oldest first) so "Overdue" sits above the earliest past date.
    reminders
        .asSequence()
        .filter { !it.completed && it.dateEnabled }
        .mapNotNull { it.dueLocalDate(zone) }
        .filter { it.isBefore(today) }
        .distinct()
        .sorted()
        .forEach { d ->
            add(
                ScheduledBucket.DayBucket(
                    date = d,
                    isToday = false,
                    isTomorrow = false,
                    isOverdue = true,
                ),
            )
        }
    for (offset in 0L..6L) {
        val d = today.plusDays(offset)
        add(
            ScheduledBucket.DayBucket(
                date = d,
                isToday = offset == 0L,
                isTomorrow = offset == 1L,
                isOverdue = false,
            ),
        )
    }
    val seventhDay = today.plusDays(6)
    val restStart = seventhDay.plusDays(1)
    val hasRestOfMonth = restStart.month == seventhDay.month && restStart.year == seventhDay.year
    if (hasRestOfMonth) {
        add(
            ScheduledBucket.RestOfMonthBucket(
                startDate = restStart,
                endDateInclusive = seventhDay.withDayOfMonth(seventhDay.lengthOfMonth()),
                month = seventhDay.month,
                year = seventhDay.year,
            ),
        )
    }
    val firstFullMonth = if (hasRestOfMonth) {
        java.time.YearMonth.from(seventhDay).plusMonths(1)
    } else {
        java.time.YearMonth.from(restStart)
    }
    val oneYearLaterMonth = java.time.YearMonth.from(today).plusMonths(12)
    val maxReminderMonth = reminders
        .asSequence()
        .filter { !it.completed && it.dateEnabled }
        .mapNotNull { it.dueLocalDate(zone) }
        .map { java.time.YearMonth.from(it) }
        .maxOrNull()
    val endMonth = if (maxReminderMonth != null && maxReminderMonth.isAfter(oneYearLaterMonth)) {
        maxReminderMonth
    } else {
        oneYearLaterMonth
    }
    var cursor = firstFullMonth
    while (!cursor.isAfter(endMonth)) {
        add(ScheduledBucket.MonthBucket(cursor))
        cursor = cursor.plusMonths(1)
    }
}

/** Compare the two drafts, not the serialized dates. Opening the picker normalizes all-day
 * times and optional time zones, which must not turn a title edit into a schedule edit. */
internal fun NewReminderDraft.applyEdits(
    initial: NewReminderDraft,
    current: ListReminder,
    proposed: ListReminder,
): ListReminder {
    val scheduleChanged = dateEnabled != initial.dateEnabled || timeEnabled != initial.timeEnabled ||
        selectedDate != initial.selectedDate || selectedTime != initial.selectedTime || timeZoneId != initial.timeZoneId
    val placeChanged = locationEnabled != initial.locationEnabled || locationName != initial.locationName ||
        locationPreset != initial.locationPreset || locationLatitude != initial.locationLatitude ||
        locationLongitude != initial.locationLongitude
    val linkChanged = url != initial.url || webLinks != initial.webLinks
    val contactChanged = whenMessagingEnabled != initial.whenMessagingEnabled ||
        messagingContactName != initial.messagingContactName
    return current.copy(
        title = if (title != initial.title) proposed.title else current.title,
        notes = if (notes != initial.notes) proposed.notes else current.notes,
        priority = if (priority != initial.priority) priority else current.priority,
        flagged = if (flagged != initial.flagged) flagged else current.flagged,
        url = if (linkChanged) proposed.url else current.url,
        webLinks = if (linkChanged) proposed.webLinks else current.webLinks,
        sectionId = if (sectionId != initial.sectionId || targetListId != initial.targetListId) sectionId else current.sectionId,
        tags = if (tags != initial.tags) proposed.tags else current.tags,
        subtasks = if (subtasks != initial.subtasks) proposed.subtasks else current.subtasks,
        imageUris = if (imageUris != initial.imageUris) imageUris else current.imageUris,
        dueAt = if (scheduleChanged) proposed.dueAt else current.dueAt,
        repeatAnchorDay = current.repeatAnchorDay.takeIf {
            dateEnabled && selectedDate == initial.selectedDate && repeatPreset == initial.repeatPreset
        },
        dateEnabled = if (scheduleChanged) proposed.dateEnabled else current.dateEnabled,
        timeEnabled = if (scheduleChanged) proposed.timeEnabled else current.timeEnabled,
        timeZoneId = if (scheduleChanged) proposed.timeZoneId else current.timeZoneId,
        urgent = if (urgent != initial.urgent || scheduleChanged && !proposed.timeEnabled) proposed.urgent else current.urgent,
        repeatRule = if (toRepeatRule() != initial.toRepeatRule() || scheduleChanged && !dateEnabled)
            proposed.repeatRule else current.repeatRule,
        earlyReminderMinutes = if (earlyReminderMinutes != initial.earlyReminderMinutes || scheduleChanged && !dateEnabled)
            proposed.earlyReminderMinutes else current.earlyReminderMinutes,
        locationEnabled = if (placeChanged) proposed.locationEnabled else current.locationEnabled,
        locationName = if (placeChanged) proposed.locationName else current.locationName,
        locationPreset = if (placeChanged) proposed.locationPreset else current.locationPreset,
        locationLatitude = if (placeChanged) proposed.locationLatitude else current.locationLatitude,
        locationLongitude = if (placeChanged) proposed.locationLongitude else current.locationLongitude,
        locationTrigger = if (locationTrigger != initial.locationTrigger) locationTrigger else current.locationTrigger,
        whenMessagingEnabled = if (contactChanged) proposed.whenMessagingEnabled else current.whenMessagingEnabled,
        messagingContactName = if (contactChanged) proposed.messagingContactName else current.messagingContactName,
    )
}
