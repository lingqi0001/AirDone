package com.todo.app

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class BackupCodecTest {

    private fun sampleSnapshot(): AppSnapshot {
        val section = ListSection(id = "section-1", title = "Packing", collapsed = true)
        val detail = ListReminder(
            id = "detail-1",
            title = "Passport",
            notes = "Check expiry",
            imageUris = listOf("/data/user/0/com.todo.app/files/reminder_images/a.jpg"),
        )
        val subtask = ReminderSubtask(id = "subtask-1", title = "Passport", completed = true, details = detail)
        val repeat = ReminderRepeatRule(
            preset = RepeatPreset.Weekly,
            interval = 2,
            weekdays = setOf(1, 3),
            endType = RepeatEndType.OnDate,
            endDateEpochDay = LocalDate.of(2027, 1, 1).toEpochDay(),
        )
        val reminder = ListReminder(
            id = "reminder-1",
            title = "Pack bags",
            notes = "Before noon",
            completed = false,
            sectionId = section.id,
            createdAt = 1_700_000_000_000L,
            dueAt = 1_800_000_000_000L,
            priority = 2,
            url = "https://example.com",
            timeEnabled = true,
            timeZoneId = "America/New_York",
            urgent = true,
            flagged = true,
            repeatRule = repeat,
            earlyReminderMinutes = 30,
            tags = listOf("travel", "family"),
            subtasks = listOf(subtask),
            locationEnabled = true,
            locationPreset = ReminderLocationPreset.Custom,
            locationName = "Home",
            locationTrigger = LocationTriggerType.Leaving,
            locationLatitude = 31.2304,
            locationLongitude = 121.4737,
            whenMessagingEnabled = true,
            messagingContactName = "Alex",
            imageUris = listOf("/data/user/0/com.todo.app/files/reminder_images/b.jpg"),
            isManualCategory = true,
        )
        val defaultList = UserList(
            id = "reminders",
            name = "Reminders",
            color = Color(0xFFFF9500.toInt()),
            icon = "list.bullet",
            count = 1,
            reminders = listOf(reminder),
            sections = listOf(section),
            columns = true,
            showCompleted = true,
            othersCollapsed = true,
            sort = "due",
            ascending = false,
        )
        val group = UserList(
            id = "group-1",
            name = "Trips",
            color = Color(0xFF34C759.toInt()),
            icon = "folder",
            isGroup = true,
        )
        val childList = UserList(
            id = "list-2",
            name = "Weekend",
            color = Color(0xFF007AFF.toInt()),
            icon = "list.bullet",
            parentGroupId = group.id,
            templateId = "template-1",
        )
        val smartList = UserList(
            id = "smart-1",
            name = "Travel tasks",
            color = Color(0xFFAF52DE.toInt()),
            icon = "sparkles",
            listType = UserListType.SmartList,
            smartFilters = SmartListFiltersState(
                matchMode = SmartFilterMatchMode.Any,
                tags = TagsFilterOption.AnySelectedTags,
                includedTags = listOf("travel"),
                date = DateFilterOption.RelativeRange,
                relativeDirection = RelativeDateDirection.InTheNext,
                relativeAmount = 2,
                relativeUnit = RelativeDateUnit.Week,
                flag = FlagFilterOption.Flagged,
                lists = ListsFilterOption.Include,
                selectedListIds = listOf(defaultList.id),
            ),
        )
        val template = ListTemplate(
            id = "template-1",
            name = "Travel",
            color = Color(0xFF5856D6.toInt()),
            icon = "airplane",
            reminders = listOf(
                ListReminder(
                    id = "template-reminder-1",
                    title = "Ticket",
                    notes = "PDF",
                    sectionId = "template-section-1",
                    createdAt = 1_700_000_000_000L,
                ),
            ),
            sections = listOf(ListSection(id = "template-section-1", title = "Documents")),
        )
        val deleted = DeletedReminder(
            reminder = ListReminder(
                id = "deleted-1",
                title = "Old task",
                createdAt = 1_700_000_000_000L,
                subtasks = listOf(ReminderSubtask(id = "deleted-subtask-1", title = "Old child")),
            ),
            deletedAt = System.currentTimeMillis() - 60_000L,
            originalListId = defaultList.id,
        )
        val smartPrefs = UserListStore.defaultSmartListPreferences() +
            SmartListPreference("pinned:${defaultList.id}", true)
        return AppSnapshot(
            lists = listOf(defaultList, group, childList, smartList),
            pinnedListIds = listOf(defaultList.id),
            smartListPreferences = smartPrefs,
            templates = listOf(template),
            recentlyDeleted = listOf(deleted),
            tagCatalog = listOf("family", "travel"),
            todaySectionOrder = TodayTimeBucket.entries.map { it.name },
            groceryPreferences = listOf(
                GroceryPreference(listId = defaultList.id, normalizedItem = "milk", category = GroceryCategory.DairyEggsCheese),
            ),
        )
    }

    private fun encode(snapshot: AppSnapshot, media: Boolean): String = BackupCodec.encode(
        sourceId = "source-1",
        exportedAt = Instant.parse("2026-11-26T00:00:00Z"),
        data = snapshot,
        includeMedia = media,
    )

    @Test
    fun monthEndAnchorSurvivesBackup() {
        val source = sampleSnapshot()
        val list = source.lists.first()
        val r = list.reminders.single().copy(
            repeatRule = ReminderRepeatRule(preset = RepeatPreset.Monthly),
            dueAt = Instant.parse("2030-02-28T11:30:00Z").toEpochMilli(),
            repeatAnchorDay = 31,
            timeZoneId = "UTC",
        )
        val updated = source.copy(lists = listOf(list.copy(reminders = listOf(r))) + source.lists.drop(1))
        val restored = BackupCodec.decode(encode(updated, media = false)).data.lists.first().reminders.single()
        assertEquals(31, restored.repeatAnchorDay)
        assertEquals(Instant.parse("2030-03-31T11:30:00Z").toEpochMilli(), completeReminder(restored, restored.dueAt!!).dueAt)
    }

    @Test
    fun exportRoundTripPreservesEveryFieldAndStripsMedia() {
        val original = sampleSnapshot()
        val decoded = BackupCodec.decode(encode(original, media = false), expectMediaIncluded = false)

        assertEquals("source-1", decoded.sourceId)
        assertEquals("2026-11-26T00:00:00Z", decoded.exportedAt)
        assertEquals(original.lists.map { it.id }, decoded.data.lists.map { it.id })
        assertEquals(original.lists[0].reminders.single().title, decoded.data.lists[0].reminders.single().title)
        assertEquals(original.lists[0].reminders.single().repeatRule, decoded.data.lists[0].reminders.single().repeatRule)
        assertEquals(original.lists[0].sections, decoded.data.lists[0].sections)
        assertEquals(original.lists[0].smartFilters, decoded.data.lists[0].smartFilters)
        assertEquals(original.lists[3].smartFilters, decoded.data.lists[3].smartFilters)
        assertEquals(original.templates.single().reminders.single().title, decoded.data.templates.single().reminders.single().title)
        assertEquals(original.recentlyDeleted.single().reminder.subtasks.single().title, decoded.data.recentlyDeleted.single().reminder.subtasks.single().title)
        assertEquals(original.tagCatalog, decoded.data.tagCatalog)
        assertEquals(original.todaySectionOrder, decoded.data.todaySectionOrder)
        assertEquals(original.groceryPreferences, decoded.data.groceryPreferences)

        val reminder = decoded.data.lists[0].reminders.single()
        assertTrue(reminder.imageUris.isEmpty())
        assertTrue(reminder.subtasks.single().details!!.imageUris.isEmpty())
        assertTrue(decoded.data.recentlyDeleted.single().reminder.imageUris.isEmpty())
        assertTrue(decoded.data.templates.single().reminders.single().imageUris.isEmpty())
    }

    @Test
    fun internalSnapshotKeepsImagePathsForRollback() {
        val original = sampleSnapshot()
        val decoded = BackupCodec.decode(encode(original, media = true), expectMediaIncluded = true)
        assertEquals(
            original.lists[0].reminders.single().imageUris,
            decoded.data.lists[0].reminders.single().imageUris,
        )
        assertEquals(
            original.lists[0].reminders.single().subtasks.single().details!!.imageUris,
            decoded.data.lists[0].reminders.single().subtasks.single().details!!.imageUris,
        )
    }

    @Test
    fun exportRejectsFutureVersion() {
        val json = JSONObject(encode(sampleSnapshot(), media = false))
        json.put("formatVersion", 2)
        assertThrows(BackupException::class.java) { BackupCodec.decode(json.toString()) }
    }

    @Test
    fun exportRejectsUnknownEnumValue() {
        val json = JSONObject(encode(sampleSnapshot(), media = false))
        json.getJSONObject("data").getJSONArray("lists").getJSONObject(0)
            .put("sort", "random")
        assertThrows(BackupException::class.java) { BackupCodec.decode(json.toString()) }
    }

    @Test
    fun locationCoordinatesRoundTripAndAreRangeChecked() {
        val decoded = BackupCodec.decode(encode(sampleSnapshot(), media = false), expectMediaIncluded = false)
        val reminder = decoded.data.lists[0].reminders.single()
        assertEquals(31.2304, reminder.locationLatitude!!, 0.0)
        assertEquals(121.4737, reminder.locationLongitude!!, 0.0)
        assertEquals(reminder, readReminders(writeReminders(listOf(reminder))).single())

        val json = JSONObject(encode(sampleSnapshot(), media = false))
        json.getJSONObject("data").getJSONArray("lists").getJSONObject(0)
            .getJSONArray("reminders").getJSONObject(0).put("locationLatitude", 91.0)
        assertThrows(BackupException::class.java) { BackupCodec.decode(json.toString()) }
    }

    @Test
    fun setPreferenceAcceptsArrayAndLegacyIosString() {
        fun decodeWith(value: Any): AppSnapshot {
            val json = JSONObject(encode(sampleSnapshot(), media = false))
            val entry = JSONObject().put("key", "hidden_items").put("type", "set").put("value", value)
            json.getJSONObject("data").put(
                "preferences",
                org.json.JSONArray().put(
                    JSONObject().put("name", "todo_home_cards").put("entries", org.json.JSONArray().put(entry)),
                ),
            )
            return BackupCodec.decode(json.toString()).data
        }
        val fromArray = decodeWith(org.json.JSONArray().put("a").put("b"))
        val fromString = decodeWith("[\"a\",\"b\"]")
        assertEquals(fromArray.preferences, fromString.preferences)
        assertEquals("[\"a\",\"b\"]", fromArray.preferences.single().entries.single().value)
        assertThrows(BackupException::class.java) { decodeWith("not a list") }
    }

    @Test
    fun draftKeepsCoordinatesOnlyForTheSamePlace() {
        val reminder = sampleSnapshot().lists[0].reminders.single()
        val draft = NewReminderDraft.fromReminder(reminder, "reminders")
        assertEquals(31.2304, draft.toReminder().locationLatitude!!, 0.0)
        assertEquals(null, draft.copy(locationName = "Office").toReminder().locationLatitude)
        assertEquals(null, draft.copy(locationEnabled = false).toReminder().locationLongitude)
    }

    @Test
    fun exportRejectsDanglingSectionReference() {
        val json = JSONObject(encode(sampleSnapshot(), media = false))
        json.getJSONObject("data").getJSONArray("lists").getJSONObject(0)
            .getJSONArray("reminders").getJSONObject(0).put("sectionId", "missing")
        assertThrows(BackupException::class.java) { BackupCodec.decode(json.toString()) }
    }

    @Test
    fun exportRejectsMediaWhenNotDeclared() {
        val json = JSONObject(encode(sampleSnapshot(), media = true))
        json.put("mediaIncluded", false)
        assertThrows(BackupException::class.java) { BackupCodec.decode(json.toString()) }
    }

    @Test
    fun duplicateReminderInsideOneListIsRepaired() {
        val json = JSONObject(encode(sampleSnapshot(), media = false))
        val reminders = json.getJSONObject("data").getJSONArray("lists").getJSONObject(0)
            .getJSONArray("reminders")
        val duplicate = JSONObject(reminders.getJSONObject(0).toString())
        duplicate.put("title", "Duplicate")
        reminders.put(duplicate)

        val decoded = BackupCodec.decode(json.toString())

        assertTrue(decoded.repairedIds >= 1)
        val ids = decoded.data.lists[0].reminders.map { it.id }
        assertEquals(2, ids.size)
        assertEquals(ids.size, ids.distinct().size)
        assertEquals("Duplicate", decoded.data.lists[0].reminders[1].title)
    }

    @Test
    fun duplicateReminderIdsAreRepairedInsteadOfRejected() {
        val json = JSONObject(encode(sampleSnapshot(), media = false))
        val lists = json.getJSONObject("data").getJSONArray("lists")
        val duplicateList = JSONObject(lists.getJSONObject(0).toString())
        duplicateList.put("id", "copy-list")
        duplicateList.put("name", "Copy")
        lists.put(duplicateList)

        val decoded = BackupCodec.decode(json.toString())

        assertTrue(decoded.repairedIds >= 1)
        val reminderIds = decoded.data.lists.flatMap { list -> list.reminders.map { it.id } }
        assertEquals(reminderIds.size, reminderIds.distinct().size)
        val subtaskIds = decoded.data.lists.flatMap { list ->
            list.reminders.flatMap { reminder -> reminder.subtasks.map { it.id } }
        }
        assertEquals(subtaskIds.size, subtaskIds.distinct().size)
        decoded.data.lists.forEach { list ->
            val sectionIds = list.sections.map { it.id }.toSet()
            list.reminders.forEach { reminder ->
                reminder.sectionId?.let { assertTrue(it in sectionIds) }
            }
        }
    }

    @Test
    fun deletedRecordCollidingWithActiveReminderGetsANewId() {
        val original = sampleSnapshot()
        val colliding = original.recentlyDeleted.single().copy(
            reminder = original.lists[0].reminders.single().copy(title = "Deleted copy"),
        )
        val json = JSONObject(encode(original.copy(recentlyDeleted = listOf(colliding)), media = false))

        val decoded = BackupCodec.decode(json.toString())

        assertTrue(decoded.repairedIds >= 1)
        assertNotEquals("reminder-1", decoded.data.recentlyDeleted.single().reminder.id)
    }

    @Test
    fun digestIsStableAndContentSensitive() {
        val original = sampleSnapshot()
        val first = BackupCodec.listDigest(original.lists[0])
        val second = BackupCodec.listDigest(original.lists[0].copy(reminders = original.lists[0].reminders.map { it.copy() }))
        assertEquals(first, second)
        assertNotEquals(first, BackupCodec.listDigest(original.lists[0].copy(name = "Changed")))
        assertNotEquals(first, BackupCodec.listDigest(original.lists[0].copy(reminders = original.lists[0].reminders.map { it.copy(title = "Changed") })))
    }

    @Test
    fun digestIgnoresImagePathsSoExportedCopiesMatch() {
        val original = sampleSnapshot()
        val withoutImages = original.lists[0].copy(reminders = original.lists[0].reminders.map(BackupCodec::stripReminderMedia))
        assertEquals(BackupCodec.listDigest(original.lists[0]), BackupCodec.listDigest(withoutImages))
        assertFalse(encode(original, media = false).contains("reminder_images"))
    }

    @Test
    fun duplicateIdRepairIsDeterministicAcrossRepeatedDecodes() {
        val original = sampleSnapshot()
        val json = JSONObject(encode(original, media = false))
        val lists = json.getJSONObject("data").getJSONArray("lists")
        val firstReminders = lists.getJSONObject(0).getJSONArray("reminders")
        val duplicate = JSONObject(firstReminders.getJSONObject(0).toString())
        duplicate.put("title", "Duplicate")
        firstReminders.put(duplicate)

        val firstDecode = BackupCodec.decode(json.toString())
        val secondDecode = BackupCodec.decode(json.toString())

        assertEquals(firstDecode.repairedIds, secondDecode.repairedIds)
        assertEquals(
            firstDecode.data.lists[0].reminders[1].id,
            secondDecode.data.lists[0].reminders[1].id,
        )
    }

    @Test
    fun fullEditionBackupImportsOnlyReminders() {
        val json = JSONObject(encode(sampleSnapshot(), media = false))
        val data = json.getJSONObject("data")
        val otherSections = listOf("calendars", "events", "countdowns", "courses", "timeLogs", "zines")
        for (key in otherSections) {
            assertFalse(data.has(key))
            data.put(key, JSONArray().put(JSONObject().put("id", "other")))
        }

        val decoded = BackupCodec.decode(json.toString(), expectMediaIncluded = false)
        assertEquals(sampleSnapshot().lists.map { it.id }, decoded.data.lists.map { it.id })
        val exported = JSONObject(encode(decoded.data, media = false)).getJSONObject("data")
        otherSections.forEach { assertFalse(exported.has(it)) }
    }

    @Test
    fun fractionalEpochMillisTimestampsAreRoundedCleanly() {
        val json = JSONObject(encode(sampleSnapshot(), media = false))
        val data = json.getJSONObject("data")
        val reminder = data.getJSONArray("lists").getJSONObject(0)
            .getJSONArray("reminders").getJSONObject(0)
        reminder.put("createdAt", 1_700_000_000_123.6)
        reminder.put("dueAt", 1_800_000_000_456.4)
        reminder.put("completedAt", 1_750_000_000_789.5)
        val deletedAt = System.currentTimeMillis() - 60_000L
        data.getJSONArray("recentlyDeleted").getJSONObject(0)
            .put("deletedAt", deletedAt + 0.49)

        val decoded = BackupCodec.decode(json.toString(), expectMediaIncluded = false).data
        val decodedReminder = decoded.lists[0].reminders.single()
        assertEquals(1_700_000_000_124L, decodedReminder.createdAt)
        assertEquals(1_800_000_000_456L, decodedReminder.dueAt)
        assertEquals(1_750_000_000_790L, decodedReminder.completedAt)
        assertEquals(deletedAt, decoded.recentlyDeleted.single().deletedAt)
    }

    @Test
    fun nonWholeNumberOnIntegerFieldIsStillRejected() {
        val json = JSONObject(encode(sampleSnapshot(), media = false))
        json.getJSONObject("data").getJSONArray("lists").getJSONObject(0)
            .getJSONArray("reminders").getJSONObject(0).put("priority", 1.5)
        val error = assertThrows(BackupException::class.java) {
            BackupCodec.decode(json.toString(), expectMediaIncluded = false)
        }
        assertTrue(error.message.orEmpty().contains("Expected a whole number"))
    }

    @Test
    fun decodeTracksMediaIncludedFlagInBothModes() {
        val original = sampleSnapshot()
        val withMedia = BackupCodec.decode(encode(original, media = true), expectMediaIncluded = null)
        val withoutMedia = BackupCodec.decode(encode(original, media = false), expectMediaIncluded = null)

        assertTrue(withMedia.mediaIncluded)
        assertFalse(withoutMedia.mediaIncluded)
        assertEquals(
            original.lists[0].reminders.single().imageUris,
            withMedia.data.lists[0].reminders.single().imageUris,
        )
        assertTrue(withoutMedia.data.lists[0].reminders.single().imageUris.isEmpty())
    }

    @Test
    fun webLinksAndStateJsonRoundTripCleanly() {
        val stateJson = JSONObject()
            .put("at", 1_796_000_000_000L)
            .put("protected", true)
            .put("features", org.json.JSONArray(listOf("scroll", "zoom")))
            .put(
                "progress",
                JSONObject()
                    .put("scroll", JSONObject().put("pixels", 120))
                    .put("zoom", 125),
            )
            .toString()
        val links = listOf(
            ReminderWebLink(url = "https://example.com/a", title = "Example A", icon = "https://example.com/a.ico", stateJson = stateJson),
            ReminderWebLink(url = "https://example.org/b", title = "Example B"),
        )
        val base = sampleSnapshot()
        val updatedReminder = base.lists[0].reminders.single().copy(webLinks = links)
        val updatedSnapshot = base.copy(lists = listOf(base.lists[0].copy(reminders = listOf(updatedReminder))) + base.lists.drop(1))

        val decoded = BackupCodec.decode(encode(updatedSnapshot, media = false), expectMediaIncluded = false).data
        val decodedLinks = decoded.lists[0].reminders.single().webLinks
        assertEquals(2, decodedLinks.size)
        assertEquals("https://example.com/a", decodedLinks[0].url)
        assertEquals("Example A", decodedLinks[0].title)
        assertEquals("https://example.org/b", decodedLinks[1].url)
        val parsedState = decodedLinks[0].parsedState()!!
        assertEquals(1_796_000_000_000L, parsedState.at)
        assertTrue(parsedState.isProtected)
        assertEquals(2, parsedState.items.size)
        assertTrue(decoded.preferences.none { it.name == WEB_LINKS_PREF_GROUP })
    }

    @Test
    fun wireEncodingUsesSidecarAndStaysCompatibleWithLegacyClients() {
        val links = listOf(
            ReminderWebLink(url = "https://example.com", title = "Primary"),
            ReminderWebLink(url = "https://example.org/second", title = "Second"),
        )
        val base = sampleSnapshot()
        val updatedReminder = base.lists[0].reminders.single().copy(webLinks = links)
        val updatedSnapshot = base.copy(lists = listOf(base.lists[0].copy(reminders = listOf(updatedReminder))) + base.lists.drop(1))

        val encodedText = encode(updatedSnapshot, media = false)
        val root = JSONObject(encodedText)
        val wireReminder = root.getJSONObject("data").getJSONArray("lists").getJSONObject(0)
            .getJSONArray("reminders").getJSONObject(0)
        assertFalse(wireReminder.has("webLinks"))
        assertEquals("https://example.com", wireReminder.getString("url"))

        val decoded = BackupCodec.decode(encodedText, expectMediaIncluded = false)
        assertTrue(decoded.includesWebLinks)
        assertEquals(2, decoded.data.lists[0].reminders.single().webLinks.size)

        // Strip todo_web_links to simulate an older Android upload.
        val prefs = root.getJSONObject("data").getJSONArray("preferences")
        val filteredPrefs = org.json.JSONArray()
        for (i in 0 until prefs.length()) {
            val g = prefs.getJSONObject(i)
            if (g.optString("name") != WEB_LINKS_PREF_GROUP) filteredPrefs.put(g)
        }
        root.getJSONObject("data").put("preferences", filteredPrefs)
        val legacyDecoded = BackupCodec.decode(root.toString(), expectMediaIncluded = false)
        assertFalse(legacyDecoded.includesWebLinks)

        val preserved = preserveMissingWebLinks(legacyDecoded.data, updatedSnapshot)
        assertEquals(links, preserved.lists[0].reminders.single().webLinks)

        // Unknown future fields should not break decode.
        wireReminder.put("futureFeatureFlag", true)
        root.getJSONObject("data").put("futureSection", org.json.JSONArray())
        val futureDecoded = BackupCodec.decode(root.toString(), expectMediaIncluded = false)
        assertEquals("Pack bags", futureDecoded.data.lists[0].reminders.single().title)
    }
}
