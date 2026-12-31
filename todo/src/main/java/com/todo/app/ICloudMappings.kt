package com.todo.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import uniffi.quince_mobile.RSmartList

// The order within each family is part of Apple's BadgeEmblem name.
internal val appleIcons = buildMap {
    fun family(name: String, vararg symbols: String) {
        symbols.forEachIndexed { index, symbol -> put(if (symbols.size == 1) name else "$name${index + 1}", symbol) }
    }
    family("default", STANDARD_LIST_ICON)
    family("shopping", "cart.fill", "bag.fill", "basket.fill", "storefront.fill")
    family("bookmarks", "bookmark.fill", "key.fill")
    family("celebration", "gift.fill", "birthday.cake.fill")
    family("education", "graduationcap.fill", "backpack.fill", "pencil.and.ruler.fill", "doc.fill", "book.fill")
    family("finance", "wallet.pass.fill", "creditcard.fill", "banknote.fill")
    family("fitness", "dumbbell.fill")
    family("sport", "figure.run", "soccerball", "basketball.fill", "football.fill", "baseball.fill", "tennisball.fill")
    family("food", "fork.knife")
    family("wine", "wineglass.fill")
    family("health", "pills.fill", "stethoscope")
    family("lifestyle", "chair.lounge.fill", "bed.double.fill")
    family("location", "house.fill", "building.2.fill", "building.columns.fill")
    family("vacation", "tent.fill")
    family("media", "tv.fill", "music.note", "tv.and.mediabox", "gamecontroller.fill", "headphones")
    family("nature", "leaf.fill", "carrot.fill")
    family("people", "figure.stand", "figure.2", "figure.2.and.child.holdinghands")
    family("pet", "pawprint.fill", "dog.fill", "cat.fill")
    family("transport", "car.fill", "bus.fill", "tram.fill", "airplane")
    family("weather", "sun.max.fill", "moon.fill", "cloud.fill", "cloud.rain.fill", "snowflake")
    family("work", "doc.text", "briefcase.fill", "hammer.fill", "wrench.fill", "pencil")
    family("concept", "lightbulb.fill", "brain", "puzzlepiece.fill")
    family("symbol", "face.smiling", "star.fill", "heart.fill", "flag.fill", "bell.fill", "clock.fill", "checkmark.circle.fill")
}
internal fun chronoIconToAppleEmblem(icon: String): String? {
    if (icon.startsWith("emoji:")) {
        val emoji = icon.removePrefix("emoji:").trim()
        return if (emoji.isEmpty()) "default" else JSONObject().put("Emoji", emoji).toString()
    }
    return appleIcons.entries.firstOrNull { it.value == icon }?.key
        ?: if (icon == SMART_LIST_ICON || icon.isBlank()) "default" else null
}

internal fun appleEmblemToChronoIcon(emblem: String?): String? {
    if (emblem?.startsWith("{") == true) {
        return runCatching {
            JSONObject(emblem).optString("Emoji").takeIf { it.isNotBlank() }?.let { "emoji:$it" }
        }.getOrNull()
    }
    return appleIcons[emblem]
}

internal fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else List(length()) {
        val value = opt(it)
        if (value == null || value == JSONObject.NULL) "" else value.toString()
    }

internal fun ReminderRepeatRule.applePattern(): String? {
    if (preset != RepeatPreset.Custom || frequency !in setOf(CustomRepeatFrequency.Monthly, CustomRepeatFrequency.Yearly)) return null
    val data = JSONObject()
    if (frequency == CustomRepeatFrequency.Yearly && yearMonths.isNotEmpty()) {
        // Chrono stores yearMonths 0-indexed (0..11); Apple CloudKit expects 1-indexed (1..12).
        val appleMonths = yearMonths.filter { it in 0..11 }.map { it + 1 }.sorted()
        if (appleMonths.isNotEmpty()) data.put("MonthsOfTheYear", JSONArray(appleMonths))
    }
    if (patternMode == RepeatPatternMode.Each) {
        val dates = if (frequency == CustomRepeatFrequency.Yearly) yearDays else monthDays
        if (dates.isNotEmpty()) data.put("DaysOfTheMonth", JSONArray(dates.sorted()))
    } else {
        val n = if (ordinal == RepeatOrdinal.Last) -1 else ordinal.ordinal + 1
        val days = when (weekdayOption) {
            RepeatWeekdayOption.Day -> (1..7).toList()
            RepeatWeekdayOption.Weekday -> (2..6).toList()
            RepeatWeekdayOption.Weekend -> listOf(1, 7)
            else -> listOf(weekdayOption.ordinal + 1)
        }
        val byPosition = days.size > 1 || frequency == CustomRepeatFrequency.Yearly
        if (byPosition) data.put("SetPositions", JSONArray(listOf(n)))
        data.put("DaysOfTheWeek", JSONArray().also { a ->
            days.forEach { a.put(JSONObject().put("dayOfTheWeek", it).put("weekNumber", if (byPosition) 0 else n)) }
        })
    }
    return data.takeIf { it.length() > 0 }?.toString()
}

internal fun ReminderRepeatRule.withApplePattern(raw: String?): ReminderRepeatRule {
    if (raw.isNullOrBlank()) return this
    val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return this
    fun values(k: String): Set<Int> {
        val arr = obj.optJSONArray(k) ?: return emptySet()
        return buildSet {
            for (i in 0 until arr.length()) {
                when (val v = arr.opt(i)) {
                    is Number -> add(v.toInt())
                    is String -> v.toIntOrNull()?.let(::add)
                }
            }
        }
    }
    val dates = values("DaysOfTheMonth")
    val days = obj.optJSONArray("DaysOfTheWeek")
    val selected = buildSet {
        if (days != null) {
            for (i in 0 until days.length()) {
                val dow = days.optJSONObject(i)?.optInt("dayOfTheWeek", 0) ?: 0
                if (dow in 1..7) add(dow)
            }
        }
    }
    val n = values("SetPositions").firstOrNull()
        ?: (0 until (days?.length() ?: 0)).firstNotNullOfOrNull {
            days?.optJSONObject(it)?.optInt("weekNumber", 0)?.takeIf { w -> w != 0 }
        }
        ?: 0
    val resolvedWeekday = if (selected.isEmpty()) {
        weekdayOption
    } else when (selected) {
        (1..7).toSet() -> RepeatWeekdayOption.Day
        (2..6).toSet() -> RepeatWeekdayOption.Weekday
        setOf(1, 7) -> RepeatWeekdayOption.Weekend
        else -> RepeatWeekdayOption.entries.getOrNull(selected.first() - 1) ?: RepeatWeekdayOption.Sunday
    }
    return copy(
        preset = RepeatPreset.Custom,
        monthDays = if (frequency == CustomRepeatFrequency.Monthly) dates else emptySet(),
        yearDays = if (frequency == CustomRepeatFrequency.Yearly) dates else emptySet(),
        // Apple CloudKit MonthsOfTheYear is 1..12; Chrono stores 0..11.
        yearMonths = values("MonthsOfTheYear").filter { it in 1..12 }.map { it - 1 }.toSet(),
        patternMode = if (n != 0) RepeatPatternMode.OnThe else RepeatPatternMode.Each,
        ordinal = if (n == -1) RepeatOrdinal.Last else RepeatOrdinal.entries.getOrNull(n - 1) ?: RepeatOrdinal.First,
        weekdayOption = resolvedWeekday,
    )
}

internal fun SmartListFiltersState.appleFilter(resolve: (String) -> String?): String {
    val json = JSONObject()
    json.put("operation", if (matchMode == SmartFilterMatchMode.Any) "or" else "and")
    fun option(name: String, value: Any = "") = JSONObject().put(name, value)
    fun appleDay(epochDay: Long): String {
        val d = LocalDate.ofEpochDay(epochDay)
        return "%02d-%02d-%04d".format(d.dayOfMonth, d.monthValue, d.year)
    }
    if (priority != PriorityFilterOption.Off) {
        val bands = when (priority) {
            PriorityFilterOption.Any -> listOf("high", "medium", "low")
            PriorityFilterOption.NoPriority -> listOf("none")
            else -> listOf(priority.name.lowercase())
        }
        json.put("priorities", JSONArray(bands))
    }
    if (flag != FlagFilterOption.Off) json.put("flagged", flag == FlagFilterOption.Flagged)
    when (tags) {
        TagsFilterOption.Off -> Unit
        TagsFilterOption.AnyTag -> json.put("hashtags", option("any"))
        TagsFilterOption.NoTags -> json.put("hashtags", option("untagged"))
        else -> {
            val include = includedTags.map { it.trim().removePrefix("#").trim() }.filter { it.isNotEmpty() }.distinct()
            val exclude = excludedTags.map { it.trim().removePrefix("#").trim() }.filter { it.isNotEmpty() }.distinct()
            if (include.isNotEmpty() || exclude.isNotEmpty()) {
                val inner = JSONObject()
                    .put("include", JSONArray(include))
                    .put("exclude", JSONArray(exclude))
                    .put("operation", if (tags == TagsFilterOption.AnySelectedTags) "or" else "and")
                json.put("hashtags", JSONObject().put("hashtags", inner))
            }
        }
    }
    if (lists != ListsFilterOption.Off) {
        val resolvedIds = selectedListIds
            .mapNotNull { resolve(it)?.substringAfter('/')?.trim()?.uppercase()?.takeIf(String::isNotEmpty) }
            .distinct()
        if (resolvedIds.isNotEmpty()) {
            val listObj = JSONObject()
                .put("include", JSONArray(if (lists == ListsFilterOption.Include) resolvedIds else emptyList<String>()))
                .put("exclude", JSONArray(if (lists == ListsFilterOption.Exclude) resolvedIds else emptyList<String>()))
            if (lists == ListsFilterOption.Include && resolvedIds.size > 1) {
                listObj.put("operation", "or")
            }
            json.put("lists", listObj)
        }
    }
    if (time != TimeFilterOption.Off) json.put("time", option(time.name.replaceFirstChar { it.lowercase() }))
    val start = appleDay(dateFromEpochDay)
    val end = appleDay(dateToEpochDay)
    val dateJson = when (date) {
        DateFilterOption.Off -> null
        DateFilterOption.Any -> option("any")
        DateFilterOption.Today -> option("today", includePastDue)
        DateFilterOption.NoDate -> option("noDate")
        DateFilterOption.OnADate -> option("onDate", start)
        DateFilterOption.BeforeADate -> option("beforeDate", start)
        DateFilterOption.AfterADate -> option("afterDate", start)
        DateFilterOption.SpecifiedRange -> option("dateRange", JSONArray(listOf(start, end)))
        DateFilterOption.RelativeRange -> option(
            "relativeRange",
            JSONObject().apply {
                val isPast = relativeDirection == RelativeDateDirection.InThePast
                put("direction", if (isPast) "inPast" else "inNext")
                put("units", relativeUnit.name.lowercase())
                put("magnitude", relativeAmount.coerceAtLeast(1).toString())
                if (!isPast && includePastDue) put("includePastDue", true)
            },
        )
    }
    if (dateJson != null) json.put("date", dateJson)
    if (location == LocationFilterOption.NoLocation) json.put("location", option("noLocation"))
    if (location == LocationFilterOption.Specific) json.put("location", option("title", locationName).put("preset", locationPreset.storageKey))
    return json.toString()
}

internal fun decodeAppleFilter(raw: String?): SmartListFiltersState {
    val obj = runCatching { JSONObject(raw?.takeIf { it.isNotBlank() } ?: "{}") }.getOrElse { JSONObject() }
    val rawTags = obj.optJSONObject("hashtags") ?: obj.optJSONObject("tags") ?: JSONObject()
    val tags = rawTags.optJSONObject("hashtags") ?: rawTags
    val lists = obj.optJSONObject("lists") ?: JSONObject()
    val date = obj.optJSONObject("date") ?: JSONObject()
    val rel = date.optJSONObject("relativeRange")
    val range = date.optJSONArray("dateRange")
    val loc = obj.optJSONObject("location")
    val priority = obj.optJSONArray("priorities").strings()
    val today = LocalDate.now().toEpochDay()
    fun day(text: String?): Long = runCatching {
        val cleaned = text?.trim()?.substringBefore('T')?.takeIf { it.isNotEmpty() } ?: return@runCatching today
        val p = cleaned.replace('/', '-').split('-')
        if (p.size != 3) return@runCatching today
        val parsed = when {
            p[0].length == 4 -> LocalDate.of(p[0].toInt(), p[1].toInt(), p[2].toInt())
            p[2].length == 4 -> {
                val a = p[0].toInt()
                val b = p[1].toInt()
                val year = p[2].toInt()
                // Apple writes DD-MM-YYYY; accept MM/DD/YYYY when the second part exceeds 12.
                if (b > 12 && a <= 12) LocalDate.of(year, a, b) else LocalDate.of(year, b, a)
            }
            else -> LocalDate.parse(cleaned)
        }
        parsed.toEpochDay()
    }.getOrDefault(today)
    val includedLists = lists.optJSONArray("include").strings()
    val excludedLists = lists.optJSONArray("exclude").strings()
    val includedTagsList = tags.optJSONArray("include").strings()
    val excludedTagsList = tags.optJSONArray("exclude").strings()
    val singleDateText = when {
        date.has("onDate") -> date.optString("onDate")
        date.has("beforeDate") -> date.optString("beforeDate")
        date.has("afterDate") -> date.optString("afterDate")
        else -> null
    }
    return SmartListFiltersState(
        matchMode = if (obj.optString("operation") in listOf("or","any")) SmartFilterMatchMode.Any else SmartFilterMatchMode.All,
        priority = when {
            priority.size > 1 -> PriorityFilterOption.Any
            priority.firstOrNull() == "none" -> PriorityFilterOption.NoPriority
            else -> PriorityFilterOption.entries.firstOrNull { it.name.equals(priority.firstOrNull(), true) } ?: PriorityFilterOption.Off
        },
        flag = when { !obj.has("flagged") -> FlagFilterOption.Off; obj.optBoolean("flagged") -> FlagFilterOption.Flagged; else -> FlagFilterOption.NotFlagged },
        tags = when {
            tags.has("any") -> TagsFilterOption.AnyTag
            tags.has("untagged") -> TagsFilterOption.NoTags
            includedTagsList.isEmpty() && excludedTagsList.isEmpty() -> TagsFilterOption.Off
            tags.optString("operation") == "or" -> TagsFilterOption.AnySelectedTags
            else -> TagsFilterOption.AllSelectedTags
        },
        includedTags = includedTagsList,
        excludedTags = excludedTagsList,
        lists = when {
            excludedLists.isNotEmpty() -> ListsFilterOption.Exclude
            includedLists.isNotEmpty() -> ListsFilterOption.Include
            else -> ListsFilterOption.Off
        },
        selectedListIds = (includedLists + excludedLists)
            .map { ICLOUD_ID_PREFIX + "List/" + it.substringAfter('/') },
        time = TimeFilterOption.entries.firstOrNull { obj.optJSONObject("time")?.has(it.name.replaceFirstChar { c -> c.lowercase() }) == true } ?: TimeFilterOption.Off,
        date = when {
            date.has("any") -> DateFilterOption.Any
            date.has("today") -> DateFilterOption.Today
            date.has("noDate") -> DateFilterOption.NoDate
            date.has("onDate") -> DateFilterOption.OnADate
            date.has("beforeDate") -> DateFilterOption.BeforeADate
            date.has("afterDate") -> DateFilterOption.AfterADate
            range != null -> DateFilterOption.SpecifiedRange
            rel != null -> DateFilterOption.RelativeRange
            else -> DateFilterOption.Off
        },
        dateFromEpochDay = day(range?.optString(0) ?: singleDateText),
        dateToEpochDay = day(range?.optString(1)),
        relativeDirection = if (rel?.optString("direction")?.contains("past", true) == true) RelativeDateDirection.InThePast else RelativeDateDirection.InTheNext,
        relativeUnit = RelativeDateUnit.entries.firstOrNull { it.name.equals(rel?.optString("units"), true) } ?: RelativeDateUnit.Day,
        relativeAmount = rel?.optInt("magnitude", 1) ?: 1,
        includePastDue = rel?.optBoolean("includePastDue") ?: date.optBoolean("today"),
        location = when {
            loc == null || loc.length() == 0 -> LocationFilterOption.Off
            loc.has("noLocation") -> LocationFilterOption.NoLocation
            else -> LocationFilterOption.Specific
        },
        locationName = loc?.optString("title").orEmpty(),
        locationPreset = ReminderLocationPreset.fromKey(loc?.optString("preset")),
    )
}

internal class ICloudSidebar(private val raw: String, val smart: List<RSmartList>) {
    private val data = runCatching { JSONObject(raw.ifBlank { "{}" }) }.getOrElse { JSONObject() }
    val grocery = data.optJSONObject("grocery")
    val builtInGuids: Map<String, String> = smart
        .filter { it.kind != "custom" }
        .associate { it.kind to it.guid }
    val allPinGuids: List<String>? = data.optJSONObject("pins")?.let { o ->
        o.keys().asSequence().filter { o.optLong(it) > 0 }.sortedBy { o.optLong(it) }.toList()
    }
    val pins = allPinGuids?.map { ICLOUD_ID_PREFIX + it }
    private val pinnedHint = data.optJSONObject("pinnedHint")
    val hasPinnedHint: Boolean = pinnedHint?.optString("recordName")?.isNotBlank() == true
    val pinnedHintOrder: List<String> = pinnedHint?.optJSONArray("order").strings().map { it.uppercase() }
    val rank = data.optJSONArray("order").strings().mapIndexed { index, id -> id.uppercase() to index }.toMap()
    fun sort(lists: List<UserList>) = lists.sortedBy { rank[it.id.substringAfter('/').uppercase()] ?: Int.MAX_VALUE }
    fun withoutSmart(guids: Set<String>): ICloudSidebar =
        if (guids.isEmpty()) this else ICloudSidebar(raw, smart.filterNot { it.guid in guids })
}
