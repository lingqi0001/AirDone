package com.todo.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Strict, dependency-free codec for the manual backup file.
 *
 * Writing reuses the same entity writers as the live stores so a backup always matches the
 * on-disk schema. Reading validates every field before the lenient store readers are allowed to
 * build domain objects: the live readers repair missing IDs and drop blank subtasks, which is
 * acceptable for resilience but unacceptable for an import that must never guess.
 */
internal object BackupCodec {

    fun encode(
        sourceId: String,
        exportedAt: Instant,
        data: AppSnapshot,
        includeMedia: Boolean,
        sizeLimits: Boolean = true,
    ): String {
        val lists = if (includeMedia) data.lists else data.lists.map(::stripListMedia)
        val templates = if (includeMedia) data.templates else data.templates.map(::stripTemplateMedia)
        val deleted = if (includeMedia) data.recentlyDeleted else data.recentlyDeleted.map(::stripDeletedMedia)
        val payload = JSONObject().apply {
            put("format", BACKUP_FORMAT)
            put("formatVersion", BACKUP_FORMAT_VERSION)
            put("sourceId", sourceId)
            put("exportedAt", exportedAt.toString())
            put("mediaIncluded", includeMedia)
            put(
                "data",
                writeData(
                    data.copy(
                        lists = lists,
                        templates = templates,
                        recentlyDeleted = deleted,
                    ),
                ),
            )
        }
        val encoded = payload.toString()
        if (sizeLimits && encoded.toByteArray(Charsets.UTF_8).size > BACKUP_MAX_BYTES) {
            fail("backup", "Backup is larger than 10 MB")
        }
        return encoded
    }

    fun decode(text: String, expectMediaIncluded: Boolean? = null, sizeLimits: Boolean = true): TodoBackup =
        StrictReader(expectMediaIncluded, sizeLimits).read(JSONObject(text))

    fun decodeSnapshot(text: String, sizeLimits: Boolean = true): AppSnapshot =
        decode(text, expectMediaIncluded = true, sizeLimits = sizeLimits).data

    /**
     * Legacy peers replace their entire snapshot. Return their unrecognized sections unchanged
     * without ever writing them to a local store, export or another peer.
     */
    fun retainingPeerSections(wire: String, peerWire: String): String {
        val envelope = JSONObject(wire)
        val data = envelope.getJSONObject("data")
        val peer = JSONObject(peerWire).getJSONObject("data")
        peer.keys().forEach { key ->
            if (!data.has(key)) data.put(key, peer.get(key))
        }
        val preferences = data.getJSONArray("preferences")
        val peerPreferences = peer.optJSONArray("preferences")
        if (peerPreferences != null) {
            for (i in 0 until peerPreferences.length()) {
                val group = peerPreferences.optJSONObject(i) ?: continue
                val name = group.optString("name")
                if (name != WEB_LINKS_PREF_GROUP && !PreferencesBackup.knows(name)) preferences.put(group)
            }
        }
        return envelope.toString()
    }

    private fun writeData(data: AppSnapshot): JSONObject = JSONObject().apply {
        val webLinksPref = encodeWebLinksPrefGroup(data)
        put("lists", writeUserLists(data.lists.map { it.copy(reminders = it.reminders.map(::stripReminderWebLinks)) }))
        put("pinnedListIds", JSONArray().apply { data.pinnedListIds.forEach(::put) })
        put(
            "smartListPreferences",
            JSONArray().apply {
                data.smartListPreferences.forEach { pref ->
                    put(JSONObject().put("id", pref.id).put("isVisible", pref.isVisible))
                }
            },
        )
        put("templates", writeTemplates(data.templates.map { it.copy(reminders = it.reminders.map(::stripReminderWebLinks)) }))
        put(
            "recentlyDeleted",
            writeRecentlyDeletedPayload(data.recentlyDeleted.map { it.copy(reminder = stripReminderWebLinks(it.reminder)) }).getJSONArray("items"),
        )
        put("tagCatalog", JSONArray().apply { data.tagCatalog.forEach(::put) })
        put("todaySectionOrder", JSONArray().apply { data.todaySectionOrder.forEach(::put) })
        put("groceryPreferences", JSONArray().apply {
            data.groceryPreferences.forEach { pref ->
                put(
                    JSONObject()
                        .put("listId", pref.listId)
                        .put("normalizedItem", pref.normalizedItem)
                        .put("categoryId", pref.category.id),
                )
            }
        })
        put("preferences", writePreferences(data.preferences.filter { it.name != WEB_LINKS_PREF_GROUP } + webLinksPref))
    }

    /**
     * The same document for Android 1.0.3 and older, whose reader rejects any field it does not know. What is
     * left out here stays as it is on both devices: a section that does not arrive is never treated as deleted.
     */
    fun forStrictReader(wire: String): String {
        val root = JSONObject(wire)
        val data = root.getJSONObject("data")
        fun strip(node: Any?) {
            when (node) {
                is JSONObject -> {
                    node.remove("webLinks")
                    node.keys().asSequence().toList().forEach { strip(node.opt(it)) }
                }
                is JSONArray -> (0 until node.length()).forEach { strip(node.opt(it)) }
            }
        }
        strip(data)
        return root.toString()
    }

    internal fun writePreferenceGroup(group: PrefsGroup): JSONObject = JSONObject()
        .put("name", group.name)
        .put(
            "entries",
            JSONArray().apply {
                group.entries.sortedBy { it.key }.forEach { entry ->
                    put(
                        JSONObject()
                            .put("key", entry.key)
                            .put("type", entry.type)
                            .put("value", if (entry.type == "set") JSONArray(entry.value) else entry.value),
                    )
                }
            },
        )

    private fun writePreferences(groups: List<PrefsGroup>): JSONArray = JSONArray().apply {
        groups.sortedBy { it.name }.forEach { group ->
            put(writePreferenceGroup(group))
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Media stripping
    // ---------------------------------------------------------------------------------------------

    internal fun stripReminderMedia(reminder: ListReminder): ListReminder = reminder.copy(
        imageUris = emptyList(),
        subtasks = reminder.subtasks.map { child ->
            child.copy(details = child.details?.let(::stripReminderMedia))
        },
    )

    internal fun stripListMedia(list: UserList): UserList =
        list.copy(reminders = list.reminders.map(::stripReminderMedia))

    internal fun stripTemplateMedia(template: ListTemplate): ListTemplate =
        template.copy(reminders = template.reminders.map(::stripReminderMedia))

    internal fun stripDeletedMedia(item: DeletedReminder): DeletedReminder =
        item.copy(reminder = stripReminderMedia(item.reminder))

    // ---------------------------------------------------------------------------------------------
    // Digests
    // ---------------------------------------------------------------------------------------------

    internal fun listDigest(list: UserList): String {
        val json = writeUserLists(listOf(stripListMedia(list))).getJSONObject(0)
        json.remove("count")
        return digestOf(json)
    }

    internal fun templateDigest(template: ListTemplate): String =
        digestOf(writeTemplates(listOf(stripTemplateMedia(template))).getJSONObject(0))

    internal fun deletedDigest(item: DeletedReminder): String {
        val reminder = writeReminders(listOf(stripReminderMedia(item.reminder))).getJSONObject(0)
        return digestOf(
            JSONObject()
                .put("deletedAt", item.deletedAt)
                .put("originalListId", item.originalListId ?: JSONObject.NULL)
                .put("reminder", reminder),
        )
    }

    internal fun reminderDigest(reminder: ListReminder): String =
        digestOf(writeReminders(listOf(stripReminderMedia(reminder))).getJSONObject(0))

    internal fun digestOf(json: JSONObject): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(canonicalJson(json).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    internal fun canonicalJson(value: Any?): String = when (value) {
        null, JSONObject.NULL -> "null"
        is JSONObject -> {
            val keys = mutableListOf<String>()
            val iterator = value.keys()
            while (iterator.hasNext()) keys.add(iterator.next())
            keys.sorted().joinToString(",", "{", "}") { key ->
                JSONObject.quote(key) + ":" + canonicalJson(value.opt(key))
            }
        }
        is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") { index ->
            canonicalJson(value.opt(index))
        }
        is String -> JSONObject.quote(value)
        is Boolean -> value.toString()
        is Number -> value.toString()
        else -> JSONObject.quote(value.toString())
    }

    // ---------------------------------------------------------------------------------------------
    // Strict reader
    // ---------------------------------------------------------------------------------------------

    private class StrictReader(
        private val expectMediaIncluded: Boolean?,
        private val sizeLimits: Boolean = true,
    ) {
        private val activeReminderIds = HashSet<String>()
        private val activeSubtaskIds = HashSet<String>()
        var repairedIds = 0
            private set
        private var includesPreferences = true
        private var includesWebLinks = false
        private val webLinksSidecar = linkedMapOf<String, List<ReminderWebLink>>()

        fun read(root: JSONObject): TodoBackup {
            root.requireOnly("backup", "format", "formatVersion", "sourceId", "exportedAt", "mediaIncluded", "data")
            val format = root.reqString("format", "backup", 64)
            if (format != BACKUP_FORMAT) fail("backup.format", "Not a Todo backup")
            val version = root.reqInt("formatVersion", "backup", 1..1)
            if (version != BACKUP_FORMAT_VERSION) fail("backup.formatVersion", "Unsupported backup version")
            val sourceId = root.reqString("sourceId", "backup", 128).also {
                if (it.isBlank()) fail("backup.sourceId", "Missing backup source")
            }
            val exportedAt = root.reqString("exportedAt", "backup", 64)
            runCatching { Instant.parse(exportedAt) }
                .getOrElse { fail("backup.exportedAt", "Invalid export time") }
            val mediaIncluded = root.reqBool("mediaIncluded", "backup")
            if (expectMediaIncluded != null && mediaIncluded != expectMediaIncluded) {
                fail("backup.mediaIncluded", "Unexpected media flag")
            }
            val data = root.reqObject("data", "backup")
            val snapshot = readData(data, mediaIncluded)
            return TodoBackup(
                sourceId = sourceId,
                exportedAt = exportedAt,
                data = snapshot,
                repairedIds = repairedIds,
                includesPreferences = includesPreferences,
                includesWebLinks = includesWebLinks,
                mediaIncluded = mediaIncluded,
            )
        }

        private fun readData(obj: JSONObject, mediaIncluded: Boolean): AppSnapshot {
            obj.requireOnly(
                "backup.data",
                "lists", "pinnedListIds", "smartListPreferences", "templates",
                "recentlyDeleted", "tagCatalog", "todaySectionOrder", "groceryPreferences",
                "preferences",
            )
            includesPreferences = obj.has("preferences")
            val listArray = obj.reqArray("lists", "backup.data")
            if (sizeLimits && listArray.length() > BACKUP_MAX_LISTS) fail("backup.data.lists", "Too many lists")
            val lists = (0 until listArray.length()).map { index ->
                readList(listArray.reqObject(index, "backup.data.lists[$index]"), "backup.data.lists[$index]", mediaIncluded)
            }
            // An empty list array is valid: a user may have deleted every list, and a rollback
            // snapshot must be able to represent that state.
            val listIds = lists.map { it.id }.toSet()
            if (listIds.size != lists.size) fail("backup.data.lists", "Duplicate list identifier")
            val templates = readTemplates(obj, mediaIncluded)
            val templateIds = templates.map { it.id }.toSet()
            if (templateIds.size != templates.size) fail("backup.data.templates", "Duplicate template identifier")
            lists.forEachIndexed { index, list ->
                list.parentGroupId?.let { parentId ->
                    val parent = lists.firstOrNull { it.id == parentId }
                    if (parent == null || !parent.isGroup) {
                        fail("backup.data.lists[$index].parentGroupId", "Unknown group")
                    }
                    if (list.isGroup) fail("backup.data.lists[$index].parentGroupId", "Groups cannot be nested")
                }
                list.templateId?.let { templateId ->
                    if (templateId !in templateIds) {
                        fail("backup.data.lists[$index].templateId", "Unknown template")
                    }
                }
            }
            val pinned = readStringArray(obj, "pinnedListIds", "backup.data", if (sizeLimits) BACKUP_MAX_LISTS else Int.MAX_VALUE)
            if (pinned.size != pinned.distinct().size) fail("backup.data.pinnedListIds", "Duplicate list identifier")
            val smartPrefs = readSmartPreferences(obj)
            val deleted = readDeleted(obj, mediaIncluded)
            val tagCatalog = readStringArray(obj, "tagCatalog", "backup.data", if (sizeLimits) BACKUP_MAX_TAGS else Int.MAX_VALUE)
            if (tagCatalog.size != tagCatalog.distinct().size) fail("backup.data.tagCatalog", "Duplicate tag")
            val todayOrder = readStringArray(obj, "todaySectionOrder", "backup.data", 3)
            if (todayOrder.size != 3 || todayOrder.distinct().size != 3) {
                fail("backup.data.todaySectionOrder", "Expected three sections")
            }
            todayOrder.forEach { name ->
                if (TodayTimeBucket.entries.none { it.name == name }) {
                    fail("backup.data.todaySectionOrder", "Unknown section")
                }
            }
            val grocery = readGroceryPreferences(obj)
            val rawSnapshot = AppSnapshot(
                lists = lists,
                pinnedListIds = pinned,
                smartListPreferences = smartPrefs,
                templates = templates,
                recentlyDeleted = deleted,
                tagCatalog = tagCatalog,
                todaySectionOrder = todayOrder,
                groceryPreferences = grocery,
                preferences = readPreferences(obj),
            )
            return applyWebLinksSidecar(rawSnapshot, webLinksSidecar)
        }

        /** Unknown files and keys are dropped, never applied: only [PreferencesBackup]'s whitelist can be restored. */
        private fun readPreferences(obj: JSONObject): List<PrefsGroup> {
            if (!obj.has("preferences")) return emptyList()
            val array = obj.reqArray("preferences", "backup.data")
            if (sizeLimits && array.length() > BACKUP_MAX_PREF_GROUPS) fail("backup.data.preferences", "Too many preference groups")
            var total = 0
            val groups = LinkedHashMap<String, PrefsGroup>()
            for (index in 0 until array.length()) {
                val path = "backup.data.preferences[$index]"
                val group = array.reqObject(index, path)
                group.requireOnly(path, "name", "entries")
                val name = group.reqString("name", path, if (sizeLimits) 128 else Int.MAX_VALUE)
                val entriesArray = group.reqArray("entries", path)
                total += entriesArray.length()
                if (sizeLimits && total > BACKUP_MAX_PREF_ENTRIES) fail("backup.data.preferences", "Too many preference entries")
                val entries = LinkedHashMap<String, PrefEntry>()
                for (i in 0 until entriesArray.length()) {
                    val entryPath = "$path.entries[$i]"
                    val entry = entriesArray.reqObject(i, entryPath)
                    entry.requireOnly(entryPath, "key", "type", "value")
                    val key = entry.reqString("key", entryPath, if (sizeLimits) 256 else Int.MAX_VALUE)
                    val type = entry.reqString("type", entryPath, 16)
                    if (type !in PreferencesBackup.TYPES) fail("$entryPath.type", "Unknown value type")
                    val value = if (type == "set") {
                        // Older iOS builds send the set as a JSON-encoded string instead of an array.
                        when (val raw = entry.opt("value")) {
                            is JSONArray -> raw.toString()
                            is String -> raw
                            else -> entry.reqArray("value", entryPath).toString()
                        }
                    } else {
                        entry.reqString("value", entryPath, if (sizeLimits) BACKUP_MAX_PREF_VALUE else Int.MAX_VALUE)
                    }
                    if (!PreferencesBackup.isValid(type, value)) fail("$entryPath.value", "Invalid value")
                    if (name == WEB_LINKS_PREF_GROUP) {
                        if (entries.put(key, PrefEntry(key, type, value)) != null) fail("$entryPath.key", "Duplicate key")
                        continue
                    }
                    if (!PreferencesBackup.isAllowed(name, key)) continue
                    if (entries.put(key, PrefEntry(key, type, value)) != null) fail("$entryPath.key", "Duplicate key")
                }
                if (groups.containsKey(name)) fail("$path.name", "Duplicate group")
                if (name == WEB_LINKS_PREF_GROUP) {
                    includesWebLinks = true
                    webLinksSidecar.putAll(parseWebLinksPrefEntries(entries.values.toList()))
                } else if (PreferencesBackup.knows(name)) {
                    groups[name] = PrefsGroup(name, entries.values.sortedBy { it.key })
                }
            }
            return groups.values.toList()
        }

        private fun readList(obj: JSONObject, path: String, mediaIncluded: Boolean): UserList {
            obj.requireOnly(
                path,
                "id", "name", "colorArgb", "icon", "count", "reminders", "sections",
                "columns", "showCompleted", "othersCollapsed", "sort", "ascending",
                "isGroup", "parentGroupId", "templateId", "listType", "smartFilters",
            )
            val id = obj.reqId("id", path)
            val name = obj.reqString("name", path, if (sizeLimits) BACKUP_MAX_TITLE else Int.MAX_VALUE)
            if (name.isBlank()) fail("$path.name", "List name cannot be empty")
            val color = obj.reqInt("colorArgb", path, Int.MIN_VALUE..Int.MAX_VALUE)
            val icon = obj.reqString("icon", path, if (sizeLimits) 128 else Int.MAX_VALUE)
            if (icon.isBlank()) fail("$path.icon", "List icon cannot be empty")
            obj.reqInt("count", path, 0..Int.MAX_VALUE)
            val sectionsArray = obj.reqArray("sections", path)
            if (sizeLimits && sectionsArray.length() > BACKUP_MAX_LISTS) fail("$path.sections", "Too many sections")
            val sections = (0 until sectionsArray.length()).map { index ->
                readSection(sectionsArray.reqObject(index, "$path.sections[$index]"), "$path.sections[$index]")
            }
            val sectionIds = sections.map { it.id }.toSet()
            if (sectionIds.size != sections.size) fail("$path.sections", "Duplicate section identifier")
            val remindersArray = obj.reqArray("reminders", path)
            if (sizeLimits && remindersArray.length() > BACKUP_MAX_REMINDERS) fail("$path.reminders", "Too many reminders")
            val reminders = (0 until remindersArray.length()).map { index ->
                readReminder(remindersArray.reqObject(index, "$path.reminders[$index]"), "$path.reminders[$index]", mediaIncluded, 0)
            }
            reminders.forEachIndexed { index, reminder ->
                reminder.sectionId?.let { sectionId ->
                    if (sectionId !in sectionIds) fail("$path.reminders[$index].sectionId", "Unknown section")
                }
            }
            val isGroup = obj.reqBool("isGroup", path)
            val parentGroupId = obj.optNullableString("parentGroupId", path, 128)
            val templateId = obj.optNullableString("templateId", path, 128)
            val sort = obj.reqString("sort", path, 16)
            if (sort !in LIST_SORTS) fail("$path.sort", "Unknown sort order")
            val listTypeKey = obj.optNullableString("listType", path, 32)
            if (listTypeKey != null && UserListType.entries.none { it.storageKey == listTypeKey }) {
                fail("$path.listType", "Unknown list type")
            }
            val listType = UserListType.fromKey(listTypeKey)
            val smartFilters = obj.optObject("smartFilters", path)?.let { readSmartFilters(it, "$path.smartFilters") }
            if (listType == UserListType.SmartList && smartFilters == null) {
                fail("$path.smartFilters", "Smart List is missing filters")
            }
            return UserList(
                id = id,
                name = name,
                color = Color(color),
                icon = icon,
                count = reminders.count { !it.completed },
                reminders = reminders,
                sections = sections,
                columns = obj.reqBool("columns", path),
                showCompleted = obj.reqBool("showCompleted", path),
                othersCollapsed = obj.reqBool("othersCollapsed", path),
                sort = sort,
                ascending = obj.reqBool("ascending", path),
                isGroup = isGroup,
                parentGroupId = parentGroupId,
                templateId = templateId,
                listType = listType,
                smartFilters = smartFilters,
            )
        }

        private fun readSection(obj: JSONObject, path: String): ListSection {
            obj.requireOnly(path, "id", "title", "collapsed")
            val id = obj.reqId("id", path)
            val title = obj.reqString("title", path, if (sizeLimits) BACKUP_MAX_TITLE else Int.MAX_VALUE)
            if (title.isBlank()) fail("$path.title", "Section title cannot be empty")
            return ListSection(id = id, title = title, collapsed = obj.reqBool("collapsed", path))
        }

        private fun readReminder(
            obj: JSONObject,
            path: String,
            mediaIncluded: Boolean,
            depth: Int,
        ): ListReminder {
            if (depth > BACKUP_MAX_NESTING) fail(path, "Nesting is too deep")
            obj.requireOnly(
                path,
                "id", "title", "notes", "completed", "completedAt", "sectionId", "createdAt",
                "dueAt", "priority", "url", "webLinks", "dateEnabled", "timeEnabled", "timeZoneId",
                "urgent", "flagged", "repeatRule", "repeatAnchorDay", "earlyReminderMinutes", "tags", "subtasks",
                "locationEnabled", "locationPreset", "locationName", "locationTrigger",
                "locationLatitude", "locationLongitude",
                "whenMessagingEnabled", "messagingContactName", "imageUris", "isManualCategory", "countdownId",
            )
            val rawId = obj.reqId("id", path)
            // Only top-level reminders own alarm request codes. Nested detail records often reuse
            // their subtask id and must not collide with the active reminder id space.
            // Existing user data can contain duplicate ids (for example after a cross-list copy),
            // so repair the duplicate instead of rejecting the whole backup.
            val id = if (depth == 0 && !activeReminderIds.add(rawId)) {
                repairedIds++
                deterministicContentId(path, rawId).also { activeReminderIds.add(it) }
            } else {
                rawId
            }
            val title = obj.reqString("title", path, if (sizeLimits) BACKUP_MAX_TITLE else Int.MAX_VALUE)
            val notes = obj.reqString("notes", path, if (sizeLimits) BACKUP_MAX_TEXT else Int.MAX_VALUE)
            val dueAt = obj.optNullableEpochMillis("dueAt", path)
            val timeZoneId = obj.optNullableString("timeZoneId", path, 128)?.also { zone ->
                runCatching { ZoneId.of(zone) }.getOrElse { fail("$path.timeZoneId", "Unknown time zone") }
            }
            val repeatRule = obj.optObject("repeatRule", path)?.let { readRepeatRule(it, "$path.repeatRule") }
            val tags = obj.optStringArray("tags", path, if (sizeLimits) 100 else Int.MAX_VALUE).also { list ->
                if (list.size != list.distinct().size) fail("$path.tags", "Duplicate tag")
                list.forEach { if (it.isBlank() || (sizeLimits && it.length > 100)) fail("$path.tags", "Invalid tag") }
            }
            val subtasksArray = obj.optArray("subtasks", path)
            if (sizeLimits && subtasksArray != null && subtasksArray.length() > BACKUP_MAX_SUBTASKS) {
                fail("$path.subtasks", "Too many subtasks")
            }
            val subtasks = subtasksArray?.let { array ->
                (0 until array.length()).map { index ->
                    readSubtask(array.reqObject(index, "$path.subtasks[$index]"), "$path.subtasks[$index]", mediaIncluded, depth + 1)
                }
            }.orEmpty()
            val imageUris = obj.optStringArray("imageUris", path, if (sizeLimits) 20 else Int.MAX_VALUE).also { uris ->
                if (uris.isNotEmpty() && !mediaIncluded) fail("$path.imageUris", "Backup must not contain media")
            }
            val webLinksArray = obj.optArray("webLinks", path)
            if (sizeLimits && webLinksArray != null && webLinksArray.length() > MAX_REMINDER_WEB_LINKS) {
                fail("$path.webLinks", "Too many web links")
            }
            val webLinks = webLinksArray?.let { array ->
                buildList {
                    val seenUrls = HashSet<String>()
                    for (index in 0 until array.length()) {
                        val itemPath = "$path.webLinks[$index]"
                        val item = array.reqObject(index, itemPath)
                        item.requireOnly(itemPath, "url", "title", "icon", "state")
                        val linkUrl = item.reqString("url", itemPath, if (sizeLimits) BACKUP_MAX_URL else Int.MAX_VALUE)
                        val normalized = normalizeWebUrl(linkUrl) ?: fail("$itemPath.url", "Invalid web link URL")
                        if (!seenUrls.add(normalized)) continue
                        val linkTitle = item.optString("title", itemPath, if (sizeLimits) BACKUP_MAX_TITLE else Int.MAX_VALUE)
                        val linkIcon = item.optString("icon", itemPath, if (sizeLimits) MAX_WEB_LINK_ICON_LEN else Int.MAX_VALUE)
                        val stateObj = item.optObject("state", itemPath)
                        add(ReminderWebLink(url = normalized, title = linkTitle, icon = linkIcon, stateJson = stateObj?.toString()))
                    }
                }
            }.orEmpty()
            if (webLinks.isNotEmpty()) includesWebLinks = true
            val early = obj.optNullableInt("earlyReminderMinutes", path, 0..100_000)
            val locationPresetKey = obj.optNullableString("locationPreset", path, 32)
            val locationTriggerKey = obj.optNullableString("locationTrigger", path, 32)
            return ListReminder(
                id = id,
                title = title,
                notes = notes,
                completed = obj.reqBool("completed", path),
                completedAt = obj.optNullableEpochMillis("completedAt", path),
                sectionId = obj.optNullableString("sectionId", path, 128),
                createdAt = obj.reqEpochMillis("createdAt", path),
                dueAt = dueAt,
                priority = obj.reqInt("priority", path, 0..3),
                url = obj.optString("url", path, if (sizeLimits) BACKUP_MAX_URL else Int.MAX_VALUE),
                webLinks = webLinks,
                dateEnabled = obj.reqBool("dateEnabled", path),
                timeEnabled = obj.reqBool("timeEnabled", path),
                timeZoneId = timeZoneId,
                urgent = obj.reqBool("urgent", path),
                flagged = obj.reqBool("flagged", path),
                repeatRule = repeatRule,
                repeatAnchorDay = obj.optNullableInt("repeatAnchorDay", path, 29..31),
                earlyReminderMinutes = early,
                tags = tags,
                subtasks = subtasks,
                locationEnabled = obj.optBool("locationEnabled", path) ?: false,
                locationPreset = if (locationPresetKey == null) {
                    ReminderLocationPreset.None
                } else {
                    enumByKey(ReminderLocationPreset.entries, locationPresetKey, "$path.locationPreset") { it.storageKey }
                },
                locationName = obj.optString("locationName", path, if (sizeLimits) BACKUP_MAX_TITLE else Int.MAX_VALUE),
                locationTrigger = if (locationTriggerKey == null) {
                    LocationTriggerType.Arriving
                } else {
                    enumByKey(LocationTriggerType.entries, locationTriggerKey, "$path.locationTrigger") { it.storageKey }
                },
                locationLatitude = obj.optNullableCoordinate("locationLatitude", path, 90.0),
                locationLongitude = obj.optNullableCoordinate("locationLongitude", path, 180.0),
                whenMessagingEnabled = obj.optBool("whenMessagingEnabled", path) ?: false,
                messagingContactName = obj.optString("messagingContactName", path, if (sizeLimits) BACKUP_MAX_TITLE else Int.MAX_VALUE),
                imageUris = imageUris,
                isManualCategory = obj.optBool("isManualCategory", path) ?: false,
            )
        }

        private fun readSubtask(
            obj: JSONObject,
            path: String,
            mediaIncluded: Boolean,
            depth: Int,
        ): ReminderSubtask {
            obj.requireOnly(path, "id", "title", "completed", "details")
            val rawId = obj.reqId("id", path)
            val id = if (!activeSubtaskIds.add(rawId)) {
                repairedIds++
                deterministicContentId(path, rawId).also { activeSubtaskIds.add(it) }
            } else {
                rawId
            }
            val title = obj.reqString("title", path, if (sizeLimits) BACKUP_MAX_TITLE else Int.MAX_VALUE)
            if (title.isBlank()) fail("$path.title", "Subtask title cannot be empty")
            val details = obj.optObject("details", path)?.let { detail ->
                readReminder(detail, "$path.details", mediaIncluded, depth + 1)
                    .copy(subtasks = emptyList())
            }
            return ReminderSubtask(
                id = id,
                title = title,
                completed = obj.reqBool("completed", path),
                details = details,
            )
        }

        private fun readRepeatRule(obj: JSONObject, path: String): ReminderRepeatRule {
            obj.requireOnly(
                path,
                "preset", "frequency", "interval", "weekdays", "monthDays", "monthDay",
                "yearMonths", "yearMonth", "yearDays", "yearDay", "patternMode", "ordinal",
                "weekdayOption", "endType", "endDateEpochDay",
            )
            val presetKey = obj.reqString("preset", path, 32)
            val preset = enumByKey(RepeatPreset.entries, presetKey, "$path.preset") { it.storageKey }
            if (preset == RepeatPreset.Never) fail("$path.preset", "Inactive repeat rule")
            val frequency = enumByKey(CustomRepeatFrequency.entries, obj.reqString("frequency", path, 32), "$path.frequency") { it.storageKey }
            val interval = obj.reqInt("interval", path, 1..999)
            val weekdays = obj.reqIntSet("weekdays", path, 1..7)
            val monthDays = obj.reqIntSet("monthDays", path, 1..31)
            val yearMonths = obj.reqIntSet("yearMonths", path, 0..11)
            val yearDays = obj.reqIntSet("yearDays", path, 1..31)
            obj.optNullableInt("monthDay", path, 1..31)?.let { legacy ->
                if (monthDays.isNotEmpty() && monthDays.min() != legacy) fail("$path.monthDay", "Inconsistent day")
            }
            obj.optNullableInt("yearMonth", path, 0..11)?.let { legacy ->
                if (yearMonths.isNotEmpty() && yearMonths.min() != legacy) fail("$path.yearMonth", "Inconsistent month")
            }
            obj.optNullableInt("yearDay", path, 1..31)?.let { legacy ->
                if (yearDays.isNotEmpty() && yearDays.min() != legacy) fail("$path.yearDay", "Inconsistent day")
            }
            return ReminderRepeatRule(
                preset = preset,
                frequency = frequency,
                interval = interval,
                weekdays = weekdays,
                monthDays = monthDays,
                yearMonths = yearMonths,
                yearDays = yearDays,
                patternMode = enumByKey(RepeatPatternMode.entries, obj.reqString("patternMode", path, 32), "$path.patternMode") { it.storageKey },
                ordinal = enumByKey(RepeatOrdinal.entries, obj.reqString("ordinal", path, 32), "$path.ordinal") { it.storageKey },
                weekdayOption = enumByKey(RepeatWeekdayOption.entries, obj.reqString("weekdayOption", path, 32), "$path.weekdayOption") { it.storageKey },
                endType = enumByKey(RepeatEndType.entries, obj.reqString("endType", path, 32), "$path.endType") { it.storageKey },
                endDateEpochDay = obj.optNullableLong("endDateEpochDay", path, MIN_EPOCH_DAY..MAX_EPOCH_DAY),
            )
        }

        private fun readSmartFilters(obj: JSONObject, path: String): SmartListFiltersState {
            obj.requireOnly(
                path,
                "matchMode", "tags", "includedTags", "excludedTags", "date", "includePastDue",
                "dateFromEpochDay", "dateToEpochDay", "relativeDirection", "relativeAmount",
                "relativeUnit", "time", "location", "locationPreset", "locationName", "flag",
                "priority", "lists", "selectedListIds",
            )
            return SmartListFiltersState(
                matchMode = enumByName(SmartFilterMatchMode.entries, obj.reqString("matchMode", path, 32), "$path.matchMode"),
                tags = enumByName(TagsFilterOption.entries, obj.reqString("tags", path, 32), "$path.tags"),
                includedTags = obj.optStringArray("includedTags", path, if (sizeLimits) 100 else Int.MAX_VALUE),
                excludedTags = obj.optStringArray("excludedTags", path, if (sizeLimits) 100 else Int.MAX_VALUE),
                date = enumByName(DateFilterOption.entries, obj.reqString("date", path, 32), "$path.date"),
                includePastDue = obj.reqBool("includePastDue", path),
                dateFromEpochDay = obj.reqLong("dateFromEpochDay", path, MIN_EPOCH_DAY..MAX_EPOCH_DAY),
                dateToEpochDay = obj.reqLong("dateToEpochDay", path, MIN_EPOCH_DAY..MAX_EPOCH_DAY),
                relativeDirection = enumByName(RelativeDateDirection.entries, obj.reqString("relativeDirection", path, 32), "$path.relativeDirection"),
                relativeAmount = obj.reqInt("relativeAmount", path, 1..99),
                relativeUnit = enumByName(RelativeDateUnit.entries, obj.reqString("relativeUnit", path, 32), "$path.relativeUnit"),
                time = enumByName(TimeFilterOption.entries, obj.reqString("time", path, 32), "$path.time"),
                location = enumByName(LocationFilterOption.entries, obj.reqString("location", path, 32), "$path.location"),
                locationPreset = enumByKey(ReminderLocationPreset.entries, obj.reqString("locationPreset", path, 32), "$path.locationPreset") { it.storageKey },
                locationName = obj.reqString("locationName", path, if (sizeLimits) BACKUP_MAX_TITLE else Int.MAX_VALUE),
                flag = enumByName(FlagFilterOption.entries, obj.reqString("flag", path, 32), "$path.flag"),
                priority = enumByName(PriorityFilterOption.entries, obj.reqString("priority", path, 32), "$path.priority"),
                lists = enumByName(ListsFilterOption.entries, obj.reqString("lists", path, 32), "$path.lists"),
                selectedListIds = obj.optStringArray("selectedListIds", path, if (sizeLimits) 500 else Int.MAX_VALUE),
            )
        }

        private fun readTemplates(root: JSONObject, mediaIncluded: Boolean): List<ListTemplate> {
            val array = root.reqArray("templates", "backup.data")
            if (sizeLimits && array.length() > BACKUP_MAX_TEMPLATES) fail("backup.data.templates", "Too many templates")
            return (0 until array.length()).map { index ->
                val path = "backup.data.templates[$index]"
                val obj = array.reqObject(index, path)
                obj.requireOnly(path, "id", "name", "color", "icon", "reminders", "sections")
                val id = obj.reqId("id", path)
                val name = obj.reqString("name", path, if (sizeLimits) BACKUP_MAX_TITLE else Int.MAX_VALUE)
                if (name.isBlank()) fail("$path.name", "Template name cannot be empty")
                val sectionsArray = obj.reqArray("sections", path)
                if (sizeLimits && sectionsArray.length() > BACKUP_MAX_LISTS) fail("$path.sections", "Too many sections")
                val sections = (0 until sectionsArray.length()).map { sectionIndex ->
                    readSection(sectionsArray.reqObject(sectionIndex, "$path.sections[$sectionIndex]"), "$path.sections[$sectionIndex]")
                }
                val sectionIds = sections.map { it.id }.toSet()
                if (sectionIds.size != sections.size) fail("$path.sections", "Duplicate section identifier")
                val remindersArray = obj.reqArray("reminders", path)
                if (sizeLimits && remindersArray.length() > BACKUP_MAX_REMINDERS) fail("$path.reminders", "Too many reminders")
                val localReminderIds = HashSet<String>()
                val localSubtaskIds = HashSet<String>()
                val reminders = (0 until remindersArray.length()).map { reminderIndex ->
                    val reminderPath = "$path.reminders[$reminderIndex]"
                    val reminderObj = remindersArray.reqObject(reminderIndex, reminderPath)
                    val reminder = readTemplateReminder(reminderObj, reminderPath, mediaIncluded, localReminderIds, localSubtaskIds)
                    reminder.sectionId?.let { if (it !in sectionIds) fail("$reminderPath.sectionId", "Unknown section") }
                    reminder
                }
                ListTemplate(
                    id = id,
                    name = name,
                    color = Color(obj.reqInt("color", path, Int.MIN_VALUE..Int.MAX_VALUE)),
                    icon = obj.reqString("icon", path, if (sizeLimits) 128 else Int.MAX_VALUE),
                    reminders = reminders,
                    sections = sections,
                )
            }
        }

        private fun readTemplateReminder(
            obj: JSONObject,
            path: String,
            mediaIncluded: Boolean,
            reminderIds: MutableSet<String>,
            subtaskIds: MutableSet<String>,
        ): ListReminder {
            // Template reminders do not participate in the active reminder id space; validate them
            // with a scoped reader so the same id may legitimately exist in another template.
            val scoped = StrictReader(expectMediaIncluded, sizeLimits)
            val parsed = scoped.readReminder(obj, path, mediaIncluded, 0)
            repairedIds += scoped.repairedIds
            val resolved = if (!reminderIds.add(parsed.id)) {
                repairedIds++
                val newId = deterministicContentId(path, parsed.id)
                reminderIds.add(newId)
                parsed.copy(id = newId)
            } else {
                parsed
            }
            val scopedSubtaskIds = collectSubtaskIds(resolved)
            scopedSubtaskIds.forEach { id ->
                if (!subtaskIds.add(id)) fail("$path.subtasks", "Duplicate subtask identifier")
            }
            return resolved
        }

        private fun deterministicContentId(scope: String, rawId: String): String =
            java.util.UUID.nameUUIDFromBytes("todo-backup-repair:$scope:$rawId".toByteArray(Charsets.UTF_8)).toString()

        private fun reassignReminderTree(reminder: ListReminder, scope: String): ListReminder = reminder.copy(
            id = deterministicContentId(scope, reminder.id),
            subtasks = reminder.subtasks.mapIndexed { index, child ->
                child.copy(
                    id = deterministicContentId("$scope.subtasks[$index]", child.id),
                    details = child.details?.let { detail ->
                        reassignReminderTree(detail, "$scope.subtasks[$index].details").copy(subtasks = emptyList())
                    },
                )
            },
        )

        private fun collectSubtaskIds(reminder: ListReminder): List<String> = buildList {
            reminder.subtasks.forEach { child ->
                add(child.id)
                child.details?.let { addAll(collectSubtaskIds(it)) }
            }
        }

        private fun readDeleted(root: JSONObject, mediaIncluded: Boolean): List<DeletedReminder> {
            val array = root.reqArray("recentlyDeleted", "backup.data")
            if (sizeLimits && array.length() > BACKUP_MAX_DELETED) fail("backup.data.recentlyDeleted", "Too many deleted items")
            val ids = HashSet<String>()
            return (0 until array.length()).map { index ->
                val path = "backup.data.recentlyDeleted[$index]"
                val obj = array.reqObject(index, path)
                obj.requireOnly(path, "deletedAt", "originalListId", "reminder")
                val deletedAt = obj.reqEpochMillis("deletedAt", path)
                val reminderObj = obj.reqObject("reminder", path)
                val scoped = StrictReader(expectMediaIncluded, sizeLimits)
                val reminder = scoped.readReminder(reminderObj, "$path.reminder", mediaIncluded, 0)
                repairedIds += scoped.repairedIds
                val collides = reminder.id in activeReminderIds || !ids.add(reminder.id)
                val resolved = if (collides) {
                    repairedIds++
                    reassignReminderTree(reminder, path).also { ids.add(it.id) }
                } else {
                    reminder
                }
                DeletedReminder(
                    reminder = resolved,
                    deletedAt = deletedAt,
                    originalListId = obj.optNullableString("originalListId", path, 128),
                )
            }
        }

        private fun readGroceryPreferences(root: JSONObject): List<GroceryPreference> {
            val array = root.reqArray("groceryPreferences", "backup.data")
            if (sizeLimits && array.length() > BACKUP_MAX_GROCERY_PREFERENCES) {
                fail("backup.data.groceryPreferences", "Too many grocery preferences")
            }
            val keys = HashSet<String>()
            return (0 until array.length()).map { index ->
                val path = "backup.data.groceryPreferences[$index]"
                val obj = array.reqObject(index, path)
                obj.requireOnly(path, "listId", "normalizedItem", "categoryId")
                val listId = obj.reqString("listId", path, if (sizeLimits) 128 else Int.MAX_VALUE)
                val item = obj.reqString("normalizedItem", path, if (sizeLimits) 256 else Int.MAX_VALUE)
                if (listId.isBlank() || item.isBlank()) fail(path, "Empty preference key")
                if (!keys.add("$listId\u0000$item")) fail(path, "Duplicate preference")
                val categoryId = obj.reqString("categoryId", path, if (sizeLimits) 64 else Int.MAX_VALUE)
                val category = GroceryCategory.entries.firstOrNull { it.id == categoryId }
                    ?: fail("$path.categoryId", "Unknown category")
                GroceryPreference(listId = listId, normalizedItem = item, category = category)
            }
        }

        private fun readSmartPreferences(root: JSONObject): List<SmartListPreference> {
            val array = root.reqArray("smartListPreferences", "backup.data")
            val defaults = UserListStore.defaultSmartListPreferences().map { it.id }
            val parsed = (0 until array.length()).map { index ->
                val path = "backup.data.smartListPreferences[$index]"
                val obj = array.reqObject(index, path)
                obj.requireOnly(path, "id", "isVisible")
                val id = obj.reqString("id", path, 128)
                if (id.isBlank()) fail("$path.id", "Empty identifier")
                if (id !in defaults && !id.startsWith("pinned:")) fail("$path.id", "Unknown smart list")
                SmartListPreference(id = id, isVisible = obj.reqBool("isVisible", path))
            }
            if (parsed.size != parsed.map { it.id }.distinct().size) {
                fail("backup.data.smartListPreferences", "Duplicate identifier")
            }
            defaults.forEach { id ->
                if (parsed.none { it.id == id }) fail("backup.data.smartListPreferences", "Missing smart list")
            }
            return parsed
        }

        private fun readStringArray(
            obj: JSONObject,
            key: String,
            path: String,
            max: Int,
        ): List<String> {
            val array = obj.reqArray(key, path)
            if (array.length() > max) fail("$path.$key", "Too many entries")
            return (0 until array.length()).map { index ->
                val value = array.reqString(index, "$path.$key[$index]", if (sizeLimits) 128 else Int.MAX_VALUE)
                if (value.isBlank()) fail("$path.$key[$index]", "Empty identifier")
                value
            }
        }

        private fun JSONObject.reqId(key: String, path: String): String {
            val value = reqString(key, path, if (sizeLimits) 128 else Int.MAX_VALUE)
            if (value.isBlank()) fail("$path.$key", "Empty identifier")
            return value
        }

        private fun JSONObject.optStringArray(key: String, path: String, maxItems: Int): List<String> {
            val array = optArray(key, path) ?: return emptyList()
            if (array.length() > maxItems) fail("$path.$key", "Too many entries")
            return (0 until array.length()).map { index -> array.reqString(index, "$path.$key[$index]", if (sizeLimits) 256 else Int.MAX_VALUE) }
        }

        private fun JSONObject.reqIntSet(key: String, path: String, range: IntRange): Set<Int> {
            val array = optArray(key, path) ?: return emptySet()
            if (sizeLimits && array.length() > 64) fail("$path.$key", "Too many values")
            return buildSet {
                for (index in 0 until array.length()) {
                    val value = array.opt(index)
                    if (value !is Number) fail("$path.$key[$index]", "Expected a number")
                    val double = value.toDouble()
                    if (!double.isFinite() || double % 1.0 != 0.0) fail("$path.$key[$index]", "Expected a whole number")
                    val int = value.toInt()
                    if (int !in range) fail("$path.$key[$index]", "Number is out of range")
                    add(int)
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // JSON helpers
    // ---------------------------------------------------------------------------------------------

    private val LIST_SORTS = setOf("manual", "due", "created", "priority", "title")
    private const val MIN_EPOCH_DAY = -100_000L
    private const val MAX_EPOCH_DAY = 100_000L
    private const val MAX_EPOCH_MILLIS = 253_402_300_799_000L

    private fun fail(path: String, message: String): Nothing {
        val kind = when {
            path == "backup.formatVersion" -> BackupError.UnsupportedVersion
            message.startsWith("Too many") || message.contains("too deep") -> BackupError.LimitExceeded
            else -> BackupError.InvalidFormat
        }
        throw BackupException(kind, "$path: $message")
    }

    @Suppress("UNUSED_PARAMETER")
    private fun JSONObject.requireOnly(path: String, vararg allowed: String) {
        // Forward-compatible: tolerate unknown keys added by newer app versions so users on
        // older versions can still decode and sync all other sections cleanly.
    }

    private fun JSONObject.reqValue(key: String, path: String): Any {
        if (!has(key)) fail("$path.$key", "Missing field")
        return opt(key) ?: fail("$path.$key", "Missing field")
    }

    private fun JSONObject.reqString(key: String, path: String, max: Int): String {
        val value = reqValue(key, path)
        if (value === JSONObject.NULL || value !is String) fail("$path.$key", "Expected text")
        if (value.length > max) fail("$path.$key", "Text is too long")
        return value
    }

    private fun JSONObject.optString(key: String, path: String, max: Int): String {
        if (!has(key)) return ""
        val value = opt(key)
        if (value === JSONObject.NULL) return ""
        if (value !is String) fail("$path.$key", "Expected text")
        if (value.length > max) fail("$path.$key", "Text is too long")
        return value
    }

    private fun JSONObject.optNullableString(key: String, path: String, max: Int): String? {
        if (!has(key)) return null
        val value = opt(key)
        if (value === JSONObject.NULL) return null
        if (value !is String) fail("$path.$key", "Expected text")
        if (value.length > max) fail("$path.$key", "Text is too long")
        return value
    }

    private fun JSONObject.reqInt(key: String, path: String, range: IntRange): Int {
        val value = reqValue(key, path)
        if (value !is Number) fail("$path.$key", "Expected a number")
        val double = value.toDouble()
        if (!double.isFinite() || double % 1.0 != 0.0) fail("$path.$key", "Expected a whole number")
        val long = value.toLong()
        if (long < Int.MIN_VALUE || long > Int.MAX_VALUE || long !in range) {
            fail("$path.$key", "Number is out of range")
        }
        return long.toInt()
    }

    private fun JSONObject.optNullableCoordinate(key: String, path: String, limit: Double): Double? {
        if (!has(key)) return null
        val value = opt(key)
        if (value === JSONObject.NULL) return null
        if (value !is Number) fail("$path.$key", "Expected a number")
        val double = value.toDouble()
        if (!double.isFinite() || double < -limit || double > limit) fail("$path.$key", "Coordinate is out of range")
        return double
    }

    private fun JSONObject.optNullableInt(key: String, path: String, range: IntRange): Int? {
        if (!has(key)) return null
        if (opt(key) === JSONObject.NULL) return null
        return reqInt(key, path, range)
    }

    private fun JSONObject.reqLong(key: String, path: String, range: LongRange): Long {
        val value = reqValue(key, path)
        if (value !is Number) fail("$path.$key", "Expected a number")
        val double = value.toDouble()
        if (!double.isFinite() || double % 1.0 != 0.0) fail("$path.$key", "Expected a whole number")
        if (double < Long.MIN_VALUE.toDouble() || double > Long.MAX_VALUE.toDouble()) {
            fail("$path.$key", "Number is out of range")
        }
        val long = value.toLong()
        if (long !in range) fail("$path.$key", "Number is out of range")
        return long
    }

    private fun JSONObject.optNullableLong(key: String, path: String, range: LongRange): Long? {
        if (!has(key)) return null
        if (opt(key) === JSONObject.NULL) return null
        return reqLong(key, path, range)
    }

    /**
     * Reads an epoch-millisecond timestamp, rounding finite fractional values produced by
     * encoders like Swift's `JSONEncoder.DateEncodingStrategy.millisecondsSince1970`.
     */
    private fun JSONObject.reqEpochMillis(key: String, path: String): Long {
        val value = reqValue(key, path)
        if (value !is Number) fail("$path.$key", "Expected a number")
        val long = when (value) {
            is Long -> value
            is Int -> value.toLong()
            else -> {
                val double = value.toDouble()
                if (!double.isFinite()) fail("$path.$key", "Number is out of range")
                if (double < 0.0 || double > MAX_EPOCH_MILLIS.toDouble()) {
                    fail("$path.$key", "Number is out of range")
                }
                kotlin.math.round(double).toLong()
            }
        }
        if (long !in 0L..MAX_EPOCH_MILLIS) fail("$path.$key", "Number is out of range")
        return long
    }

    private fun JSONObject.optNullableEpochMillis(key: String, path: String): Long? {
        if (!has(key)) return null
        if (opt(key) === JSONObject.NULL) return null
        return reqEpochMillis(key, path)
    }

    private fun JSONObject.reqBool(key: String, path: String): Boolean {
        val value = reqValue(key, path)
        if (value !is Boolean) fail("$path.$key", "Expected true or false")
        return value
    }

    private fun JSONObject.optBool(key: String, path: String): Boolean? {
        if (!has(key)) return null
        val value = opt(key)
        if (value === JSONObject.NULL) return null
        if (value !is Boolean) fail("$path.$key", "Expected true or false")
        return value
    }

    private fun JSONObject.reqArray(key: String, path: String): JSONArray {
        val value = reqValue(key, path)
        if (value !is JSONArray) fail("$path.$key", "Expected a list")
        return value
    }

    private fun JSONObject.optArray(key: String, path: String): JSONArray? {
        if (!has(key)) return null
        val value = opt(key)
        if (value === JSONObject.NULL) return null
        if (value !is JSONArray) fail("$path.$key", "Expected a list")
        return value
    }

    private fun JSONObject.reqObject(key: String, path: String): JSONObject {
        val value = reqValue(key, path)
        if (value !is JSONObject) fail("$path.$key", "Expected an object")
        return value
    }

    private fun JSONObject.optObject(key: String, path: String): JSONObject? {
        if (!has(key)) return null
        val value = opt(key)
        if (value === JSONObject.NULL) return null
        if (value !is JSONObject) fail("$path.$key", "Expected an object")
        return value
    }

    private fun JSONArray.reqObject(index: Int, path: String): JSONObject {
        if (index !in 0 until length()) fail(path, "Missing item")
        val value = opt(index)
        if (value !is JSONObject) fail(path, "Expected an object")
        return value
    }

    private fun JSONArray.reqString(index: Int, path: String, max: Int): String {
        val value = opt(index)
        if (value !is String) fail(path, "Expected text")
        if (value.length > max) fail(path, "Text is too long")
        return value
    }

    private fun <E> enumByKey(
        entries: List<E>,
        key: String,
        path: String,
        keyOf: (E) -> String,
    ): E = entries.firstOrNull { keyOf(it) == key } ?: fail(path, "Unknown value")

    private fun <E : Enum<E>> enumByName(entries: List<E>, name: String, path: String): E =
        entries.firstOrNull { it.name == name } ?: fail(path, "Unknown value")
}
