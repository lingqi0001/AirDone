package com.todo.app

import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.quince_mobile.RDetail
import uniffi.quince_mobile.RItem
import uniffi.quince_mobile.RList
import uniffi.quince_mobile.RSmartList
import java.time.LocalDate

class ICloudMappingsAndUploadTest {
    @Test
    fun iconMappingRoundTripsSymbolsAndEmoji() {
        assertEquals("shopping1", chronoIconToAppleEmblem("cart.fill"))
        assertEquals("cart.fill", appleEmblemToChronoIcon("shopping1"))
        assertEquals("default", chronoIconToAppleEmblem(STANDARD_LIST_ICON))
        assertEquals(STANDARD_LIST_ICON, appleEmblemToChronoIcon("default"))
        val emojiEmblem = chronoIconToAppleEmblem("emoji:🚀")
        assertEquals("emoji:🚀", appleEmblemToChronoIcon(emojiEmblem))
        assertEquals("default", chronoIconToAppleEmblem("emoji:   "))
        assertNull(appleEmblemToChronoIcon("""{"Emoji":""}"""))
        assertNull(appleEmblemToChronoIcon("unknown_emblem"))
    }

    @Test
    fun parseAppleHexColorSupportsRgbArgbAndFallback() {
        assertEquals(Color(0xFF34C759.toInt()), parseAppleHexColor("#34C759", 0))
        assertEquals(Color(0x80007AFF.toInt()), parseAppleHexColor("#80007AFF", 0))
        assertEquals(defaultICloudPreviewColor(2), parseAppleHexColor("not-a-hex", 2))
        assertEquals(defaultICloudPreviewColor(1), parseAppleHexColor(null, 1))
    }

    @Test
    fun customRepeatPatternRoundTripsMonthlyAndYearlyWithZeroIndexedMonths() {
        val monthlyEach = ReminderRepeatRule(
            preset = RepeatPreset.Custom,
            frequency = CustomRepeatFrequency.Monthly,
            interval = 2,
            patternMode = RepeatPatternMode.Each,
            monthDays = setOf(1, 15, 28),
        )
        val rawMonthly = monthlyEach.applePattern()
        val decodedMonthly = ReminderRepeatRule(
            preset = RepeatPreset.Custom,
            frequency = CustomRepeatFrequency.Monthly,
            interval = 2,
        ).withApplePattern(rawMonthly)
        assertEquals(RepeatPatternMode.Each, decodedMonthly.patternMode)
        assertEquals(setOf(1, 15, 28), decodedMonthly.monthDays)

        // Chrono stores yearMonths as 0..11 (2 = March, 10 = November); Apple expects 1..12 (3, 11).
        val yearlyOnThe = ReminderRepeatRule(
            preset = RepeatPreset.Custom,
            frequency = CustomRepeatFrequency.Yearly,
            interval = 1,
            patternMode = RepeatPatternMode.OnThe,
            yearMonths = setOf(2, 10),
            ordinal = RepeatOrdinal.Last,
            weekdayOption = RepeatWeekdayOption.Weekday,
        )
        val rawYearly = yearlyOnThe.applePattern()!!
        val monthsJson = JSONObject(rawYearly).getJSONArray("MonthsOfTheYear")
        assertEquals(listOf(3, 11), List(monthsJson.length()) { monthsJson.getInt(it) })

        val detail = RDetail(
            guid = "Reminder/1",
            tags = emptyList(),
            url = null,
            images = emptyList(),
            sectionGuid = null,
            timeZone = null,
            earlyAlertMinutes = null,
            repeatFrequency = 3L,
            repeatInterval = 1L,
            repeatEndAt = null,
            repeatDays = emptyList(),
            repeatPattern = rawYearly,
            locationKind = null,
            locationTitle = null,
            locationProximity = null,
            locationLat = null,
            locationLng = null,
            locationEvent = null,
            messagingHandle = null,
        )
        val mapped = mapAppleRepeatRule(detail)!!
        assertEquals(RepeatPreset.Custom, mapped.preset)
        assertEquals(CustomRepeatFrequency.Yearly, mapped.frequency)
        assertEquals(RepeatPatternMode.OnThe, mapped.patternMode)
        assertEquals(setOf(2, 10), mapped.yearMonths)
        assertEquals(RepeatOrdinal.Last, mapped.ordinal)
        assertEquals(RepeatWeekdayOption.Weekday, mapped.weekdayOption)

        // Malformed / blank repeat pattern should safely return base rule unchanged.
        assertEquals(monthlyEach, monthlyEach.withApplePattern("   "))
        assertEquals(monthlyEach, monthlyEach.withApplePattern("{bad-json"))
    }

    @Test
    fun smartListFilterRoundTripsAndHandlesEdgeCases() {
        val start = LocalDate.of(2026, 6, 1).toEpochDay()
        val end = LocalDate.of(2026, 6, 30).toEpochDay()
        val original = SmartListFiltersState(
            matchMode = SmartFilterMatchMode.Any,
            priority = PriorityFilterOption.High,
            flag = FlagFilterOption.Flagged,
            tags = TagsFilterOption.AnySelectedTags,
            includedTags = listOf("work", "urgent"),
            excludedTags = listOf("later"),
            lists = ListsFilterOption.Include,
            selectedListIds = listOf("${ICLOUD_ID_PREFIX}List/AAA", "local-only-list"),
            time = TimeFilterOption.Morning,
            date = DateFilterOption.SpecifiedRange,
            dateFromEpochDay = start,
            dateToEpochDay = end,
            location = LocationFilterOption.Specific,
            locationName = "Office",
            locationPreset = ReminderLocationPreset.Custom,
        )
        val encoded = original.appleFilter { id ->
            if (id.startsWith(ICLOUD_ID_PREFIX)) id.removePrefix(ICLOUD_ID_PREFIX) else null
        }
        val encodedJson = JSONObject(encoded)
        assertEquals("or", encodedJson.getString("operation"))
        assertEquals(
            listOf("work", "urgent"),
            encodedJson.getJSONObject("hashtags").getJSONObject("hashtags").getJSONArray("include").strings(),
        )
        assertEquals(
            listOf("01-06-2026", "30-06-2026"),
            encodedJson.getJSONObject("date").getJSONArray("dateRange").strings(),
        )
        assertEquals(0, encodedJson.getJSONObject("lists").getJSONArray("exclude").length())
        val relEncoded = JSONObject(
            SmartListFiltersState(
                date = DateFilterOption.RelativeRange,
                relativeDirection = RelativeDateDirection.InThePast,
                relativeUnit = RelativeDateUnit.Week,
                relativeAmount = 2,
                includePastDue = true,
            ).appleFilter { null },
        ).getJSONObject("date").getJSONObject("relativeRange")
        assertEquals("inPast", relEncoded.getString("direction"))
        assertFalse(relEncoded.has("includePastDue"))
        val decoded = decodeAppleFilter(encoded)
        assertEquals(SmartFilterMatchMode.Any, decoded.matchMode)
        assertEquals(PriorityFilterOption.High, decoded.priority)
        assertEquals(FlagFilterOption.Flagged, decoded.flag)
        assertEquals(TagsFilterOption.AnySelectedTags, decoded.tags)
        assertEquals(listOf("work", "urgent"), decoded.includedTags)
        assertEquals(listOf("later"), decoded.excludedTags)
        assertEquals(ListsFilterOption.Include, decoded.lists)
        assertEquals(listOf("${ICLOUD_ID_PREFIX}List/AAA"), decoded.selectedListIds)
        assertEquals(TimeFilterOption.Morning, decoded.time)
        assertEquals(DateFilterOption.SpecifiedRange, decoded.date)
        assertEquals(start, decoded.dateFromEpochDay)
        assertEquals(end, decoded.dateToEpochDay)
        assertEquals(LocationFilterOption.Specific, decoded.location)
        assertEquals("Office", decoded.locationName)

        // MM/DD/YYYY, ISO timestamps, empty location/lists, and malformed JSON.
        val usDate = decodeAppleFilter("""{"date":{"onDate":"06/25/2026"},"location":{},"lists":{"exclude":[]}}""")
        assertEquals(DateFilterOption.OnADate, usDate.date)
        assertEquals(LocalDate.of(2026, 6, 25).toEpochDay(), usDate.dateFromEpochDay)
        assertEquals(LocationFilterOption.Off, usDate.location)
        assertEquals(ListsFilterOption.Off, usDate.lists)

        val isoTimestamp = decodeAppleFilter("""{"date":{"afterDate":"2026-12-28T10:30:00Z"}}""")
        assertEquals(DateFilterOption.AfterADate, isoTimestamp.date)
        assertEquals(LocalDate.of(2026, 12, 28).toEpochDay(), isoTimestamp.dateFromEpochDay)

        val malformed = decodeAppleFilter("not-json")
        assertEquals(SmartFilterMatchMode.All, malformed.matchMode)
    }

    @Test
    fun sidebarParsesGroceryPinsOrderAndCustomSmartLists() {
        val sidebarJson = """
            {
              "grocery": {"List/g1": true, "List/s1": false},
              "pins": {"List/s1": 200, "List/g1": 100, "List/unpinned": 0},
              "order": ["S1", "SMART1", "G1"]
            }
        """.trimIndent()
        val smart = listOf(
            RSmartList(
                guid = "SmartList/SMART1",
                kind = "custom",
                title = "Flagged Work",
                colour = "#007AFF",
                emblem = "work1",
                sorting = "displayDate_desc",
                filter = """{"flagged":true}""",
            ),
            RSmartList(
                guid = "SmartList/TODAY",
                kind = "builtin",
                title = "Today",
                colour = null,
                emblem = null,
                sorting = null,
                filter = null,
            ),
        )
        val sidebar = ICloudSidebar(sidebarJson, smart)
        assertEquals(listOf("${ICLOUD_ID_PREFIX}List/g1", "${ICLOUD_ID_PREFIX}List/s1"), sidebar.pins)

        val merged = mergeICloudIntoLocalLists(
            localLists = emptyList(),
            remoteLists = listOf(
                RList("List/g1", "Groceries", "#34C759", 0u, "manual", null, "shopping1", false, null, false),
                RList("List/s1", "Standard", "#007AFF", 0u, "manual", null, "default", true, 2u, false),
            ),
            openItems = emptyList(),
            completedItems = emptyList(),
            strategy = ICloudMergeStrategy.ReplaceFromICloud,
            sidebar = sidebar,
        )
        assertEquals(
            listOf("${ICLOUD_ID_PREFIX}List/s1", "${ICLOUD_ID_PREFIX}SmartList/SMART1", "${ICLOUD_ID_PREFIX}List/g1"),
            merged.map { it.id },
        )
        assertEquals(UserListType.Groceries, merged.last().listType)
        assertEquals(Color(0xFF34C759.toInt()), merged.last().color)
        assertEquals(UserListType.SmartList, merged[1].listType)
        assertEquals(FlagFilterOption.Flagged, merged[1].smartFilters?.flag)
        assertEquals("due", merged[1].sort)
        assertFalse(merged[1].ascending)
        assertTrue(merged[0].isShared)
        assertEquals(2, merged[0].sharedCount)
        assertFalse(merged[0].sharedPublic)

        // Malformed sidebar JSON should not throw.
        assertEquals(null, ICloudSidebar("bad-json", emptyList()).pins)
    }

    @Test
    fun trashActionsEncodeAndDecodeRoundTrip() {
        val actions = listOf(
            PendingTrashAction(
                id = "${ICLOUD_ID_PREFIX}Reminder/1",
                kind = TrashActionKind.Recover,
                targetListId = "${ICLOUD_ID_PREFIX}List/A",
                title = "Restore me",
                error = "network down",
            ),
            PendingTrashAction(
                id = "${ICLOUD_ID_PREFIX}Reminder/2",
                kind = TrashActionKind.Purge,
                title = "Delete forever",
            ),
        )
        assertEquals(actions, decodeTrashActions(encodeTrashActions(actions)))
        assertEquals(emptyList<PendingTrashAction>(), decodeTrashActions("not-json"))
    }

    @Test
    fun reorderedAndMergePinsBehaveCorrectly() {
        assertFalse(reordered(listOf("a", "b", "c"), listOf("a", "b", "d")))
        assertTrue(reordered(listOf("a", "b", "c"), listOf("b", "a", "c")))
        assertFalse(insertedBeforeExisting(emptyList(), listOf("new")))
        assertFalse(insertedBeforeExisting(listOf("a", "b"), listOf("a", "b", "new")))
        assertTrue(insertedBeforeExisting(listOf("a", "b"), listOf("new", "a", "b")))
        assertTrue(insertedBeforeExisting(listOf("a", "b"), listOf("a", "new", "b")))
        assertEquals("🚀", extractEmojiIcon("emoji:🚀"))
        assertNull(extractEmojiIcon("list.bullet"))
        assertEquals("🚀", firstGraphemeCluster("🚀abc"))
        val mergedPins = mergeICloudPins(
            localPins = listOf("local-1", "${ICLOUD_ID_PREFIX}List/old"),
            remotePins = listOf("${ICLOUD_ID_PREFIX}List/new", "${ICLOUD_ID_PREFIX}List/missing"),
            validListIds = setOf("local-1", "${ICLOUD_ID_PREFIX}List/new"),
            strategy = ICloudMergeStrategy.MergeWithLocal,
        )
        assertEquals(listOf("local-1", "${ICLOUD_ID_PREFIX}List/new"), mergedPins)
    }

    @Test
    fun mergeICloudPinsPreservesUploadedLocalPinUnpinAndReorderAgainstStaleRemote() {
        val listA = "${ICLOUD_ID_PREFIX}List/A"
        val listB = "${ICLOUD_ID_PREFIX}List/B"
        val listC = "${ICLOUD_ID_PREFIX}List/C"
        val valid = setOf("local-1", listA, listB, listC)

        // Pinning listB on Android when immediate CloudKit pull still returns stale [listA].
        val afterPin = mergeICloudPins(
            localPins = listOf("local-1", listA, listB),
            remotePins = listOf(listA),
            validListIds = valid,
            strategy = ICloudMergeStrategy.MergeWithLocal,
            uploadedPinIds = setOf(listA, listB),
        )
        assertEquals(listOf("local-1", listA, listB), afterPin)

        // Unpinning listA on Android when immediate CloudKit pull still returns stale [listA].
        val afterUnpin = mergeICloudPins(
            localPins = emptyList(),
            remotePins = listOf(listA),
            validListIds = valid,
            strategy = ICloudMergeStrategy.MergeWithLocal,
            uploadedPinIds = setOf(listA),
        )
        assertEquals(emptyList<String>(), afterUnpin)

        // Reordering [listA, listB] -> [listB, listA] while remote concurrently pinned listC.
        val afterReorderWithRemotePin = mergeICloudPins(
            localPins = listOf(listB, listA),
            remotePins = listOf(listA, listB, listC),
            validListIds = valid,
            strategy = ICloudMergeStrategy.ReplaceFromICloud,
            uploadedPinIds = setOf(listA, listB),
        )
        assertEquals(listOf(listB, listA, listC), afterReorderWithRemotePin)
    }

    @Test
    fun parseUnsentIdsNormalizesPrefixesAndSkipsMalformed() {
        val parsed = parseUnsentIds(
            listOf(
                """{"id":"Reminder/1","kind":"edit"}""",
                """{"id":"${ICLOUD_ID_PREFIX}List/A","kind":"delete"}""",
                """{"id":""}""",
                "not-json",
            ),
        )
        assertEquals(setOf("${ICLOUD_ID_PREFIX}Reminder/1", "${ICLOUD_ID_PREFIX}List/A"), parsed)
    }

    @Test
    fun mergeRemoteWhileUploadPendingPullsCleanChangesAndProtectsFailedEntities() {
        val listId = "${ICLOUD_ID_PREFIX}List/A"
        val rFail = ListReminder(id = "${ICLOUD_ID_PREFIX}Reminder/fail", title = "Fail local", locationEnabled = true, locationName = "Nowhere")
        val rFailBase = ListReminder(id = "${ICLOUD_ID_PREFIX}Reminder/fail", title = "Fail old")
        val rCleanBase = ListReminder(id = "${ICLOUD_ID_PREFIX}Reminder/clean", title = "Clean old")
        val rDeleted = ListReminder(id = "${ICLOUD_ID_PREFIX}Reminder/del", title = "Delete me")
        val rLocalNew = ListReminder(id = "local-new-1", title = "Created locally")
        val subFailBase = ReminderSubtask(id = "${ICLOUD_ID_PREFIX}Reminder/sub-fail", title = "Sub old", completed = false)
        val subFailAfter = ReminderSubtask(id = "${ICLOUD_ID_PREFIX}Reminder/sub-fail", title = "Sub local", completed = true)
        val rParentBefore = ListReminder(id = "${ICLOUD_ID_PREFIX}Reminder/parent", title = "Parent old", subtasks = listOf(subFailBase))
        val rParentAfter = ListReminder(id = "${ICLOUD_ID_PREFIX}Reminder/parent", title = "Parent old", subtasks = listOf(subFailAfter))

        val beforeList = UserList(
            id = listId,
            name = "Work",
            color = Color(0xFF007AFF.toInt()),
            icon = STANDARD_LIST_ICON,
            reminders = listOf(rFailBase, rCleanBase, rDeleted, rParentBefore),
        )
        val afterList = beforeList.copy(
            reminders = listOf(rFail, rCleanBase, rLocalNew, rParentAfter),
        )
        val change = CloudChangeSet(
            token = "tok",
            revision = 1L,
            before = listOf(beforeList),
            after = listOf(afterList),
            oldPins = listOf(listId),
            pins = listOf(listId),
        )

        val remote = mergeRemoteWhileUploadPending(
            change = change,
            remoteLists = listOf(
                RList("List/A", "Work", "#007AFF", 0u, "manual", null, "default", false, null, false),
                RList("List/B", "Remote List", "#34C759", 0u, "manual", null, "default", false, null, false),
            ),
            openItems = listOf(
                RItem("Reminder/fail", "List/A", "Fail old", null, null, false, false, 0L, null, null, null, false, null),
                RItem("Reminder/clean", "List/A", "Clean from iPhone", null, null, false, false, 0L, null, null, null, false, null),
                RItem("Reminder/del", "List/A", "Delete me", null, null, false, false, 0L, null, null, null, false, null),
                RItem("Reminder/new-remote", "List/A", "Added on iPhone", null, null, false, false, 0L, null, null, null, false, null),
                RItem("Reminder/dup-created", "List/A", "Created locally", null, null, false, false, 0L, null, null, null, false, null),
                RItem("Reminder/parent", "List/A", "Parent from iPhone", null, null, false, false, 0L, null, null, null, false, null),
                RItem("Reminder/sub-fail", "List/A", "Sub old", null, null, false, false, 0L, null, "Reminder/parent", null, false, null),
                RItem("Reminder/sub-remote", "List/A", "Sub from iPhone", null, null, false, false, 0L, null, "Reminder/parent", null, false, null),
                RItem("Reminder/on-b", "List/B", "Item B", null, null, false, false, 0L, null, null, null, false, null),
            ),
            completedItems = emptyList(),
            strategy = ICloudMergeStrategy.MergeWithLocal,
            unconfirmedSteps = listOf(
                "${ICLOUD_ID_PREFIX}Reminder/fail" to CloudField.Location,
                "${ICLOUD_ID_PREFIX}Reminder/del" to CloudField.Delete,
                "${ICLOUD_ID_PREFIX}Reminder/sub-fail" to CloudField.Done,
            ),
            receiptMappedLocalToGuid = mapOf("local-new-1" to "Reminder/dup-created"),
            sidebar = ICloudSidebar("""{"pins":{"List/B":100},"order":["A","B"]}""", emptyList()),
        )

        val afterA = remote.newAfter.first { it.id == listId }
        val afterById = afterA.reminders.associateBy { it.id }
        // Remote additions and edits pulled cleanly.
        assertTrue("${ICLOUD_ID_PREFIX}Reminder/new-remote" in afterById)
        assertEquals("Clean from iPhone", afterById["${ICLOUD_ID_PREFIX}Reminder/clean"]?.title)
        assertTrue(remote.newAfter.any { it.id == "${ICLOUD_ID_PREFIX}List/B" })
        // Failed local edit kept; deleted item not resurrected; receipt-mapped create not duplicated.
        assertEquals("Fail local", afterById["${ICLOUD_ID_PREFIX}Reminder/fail"]?.title)
        assertEquals("Nowhere", afterById["${ICLOUD_ID_PREFIX}Reminder/fail"]?.locationName)
        assertFalse("${ICLOUD_ID_PREFIX}Reminder/del" in afterById)
        assertTrue("local-new-1" in afterById)
        assertFalse("${ICLOUD_ID_PREFIX}Reminder/dup-created" in afterById)
        // Parent pulled remote title and new remote subtask while keeping protected subtask edit.
        val afterParent = afterById["${ICLOUD_ID_PREFIX}Reminder/parent"]!!
        assertEquals("Parent from iPhone", afterParent.title)
        val afterSubs = afterParent.subtasks.associateBy { it.id }
        assertEquals("Sub local", afterSubs["${ICLOUD_ID_PREFIX}Reminder/sub-fail"]?.title)
        assertTrue(afterSubs["${ICLOUD_ID_PREFIX}Reminder/sub-fail"]?.completed == true)
        assertTrue("${ICLOUD_ID_PREFIX}Reminder/sub-remote" in afterSubs)

        // Baseline updated for pulled remote items, preserved for failed/pending items.
        val baseA = remote.newBase.first { it.id == listId }
        val baseById = baseA.reminders.associateBy { it.id }
        assertEquals("Clean from iPhone", baseById["${ICLOUD_ID_PREFIX}Reminder/clean"]?.title)
        assertTrue("${ICLOUD_ID_PREFIX}Reminder/new-remote" in baseById)
        assertEquals("Fail old", baseById["${ICLOUD_ID_PREFIX}Reminder/fail"]?.title)
        assertTrue("${ICLOUD_ID_PREFIX}Reminder/del" in baseById)
        assertFalse("local-new-1" in baseById)
        val baseSubs = baseById["${ICLOUD_ID_PREFIX}Reminder/parent"]!!.subtasks.associateBy { it.id }
        assertEquals("Sub old", baseSubs["${ICLOUD_ID_PREFIX}Reminder/sub-fail"]?.title)
        assertEquals("Parent from iPhone", baseById["${ICLOUD_ID_PREFIX}Reminder/parent"]?.title)
        // Remote pins merged when no pin step failed.
        assertEquals(listOf("${ICLOUD_ID_PREFIX}List/B"), remote.newPins)
        assertEquals(listOf("${ICLOUD_ID_PREFIX}List/B"), remote.newOldPins)
    }

    @Test
    fun mergeRemoteWhileUploadPendingProtectsListSortPinsAndSidebarOrder() {
        val listA = "${ICLOUD_ID_PREFIX}List/A"
        val listB = "${ICLOUD_ID_PREFIX}List/B"
        val before = listOf(
            UserList(id = listA, name = "A", color = Color(0xFF007AFF.toInt()), icon = STANDARD_LIST_ICON, sort = "manual"),
            UserList(id = listB, name = "B", color = Color(0xFF34C759.toInt()), icon = STANDARD_LIST_ICON, sort = "manual"),
        )
        val after = listOf(
            before[1],
            before[0].copy(sort = "due", ascending = false),
        )
        val change = CloudChangeSet("tok", 2L, before, after, listOf(listA), listOf(listB))
        val remote = mergeRemoteWhileUploadPending(
            change = change,
            remoteLists = listOf(
                RList("List/A", "A remote", "#007AFF", 0u, "manual", null, "default", false, null, false),
                RList("List/B", "B remote", "#34C759", 0u, "manual", null, "default", false, null, false),
            ),
            openItems = emptyList(),
            completedItems = emptyList(),
            strategy = ICloudMergeStrategy.MergeWithLocal,
            unconfirmedSteps = listOf(
                listA to CloudField.Order,
                listB to CloudField.Pin,
                "sidebar" to CloudField.Order,
            ),
            sidebar = ICloudSidebar("""{"pins":{"List/A":100},"order":["A","B"]}""", emptyList()),
        )
        assertEquals(listOf(listB, listA), remote.newAfter.map { it.id })
        assertEquals(listOf(listA, listB), remote.newBase.map { it.id })
        assertEquals("due", remote.newAfter.first { it.id == listA }.sort)
        assertEquals("manual", remote.newBase.first { it.id == listA }.sort)
        assertEquals("B remote", remote.newAfter.first { it.id == listB }.name)
        assertEquals(listOf(listB), remote.newPins)
        assertEquals(listOf(listA), remote.newOldPins)
    }

    @Test
    fun openOrderIdsIncludesSubtasksAndDetectsSubtaskReorder() {
        val before = listOf(
            ListReminder(
                id = "${ICLOUD_ID_PREFIX}Reminder/p",
                title = "Parent",
                subtasks = listOf(
                    ReminderSubtask(id = "${ICLOUD_ID_PREFIX}Reminder/s1", title = "S1"),
                    ReminderSubtask(id = "${ICLOUD_ID_PREFIX}Reminder/s2", title = "S2"),
                ),
            ),
        )
        val after = listOf(
            before.single().copy(subtasks = before.single().subtasks.reversed()),
        )
        assertEquals(
            listOf("${ICLOUD_ID_PREFIX}Reminder/p", "${ICLOUD_ID_PREFIX}Reminder/s1", "${ICLOUD_ID_PREFIX}Reminder/s2"),
            openOrderIds(before),
        )
        assertTrue(reordered(openOrderIds(before), openOrderIds(after)))
    }

    @Test
    fun allowedEditableListTypesEnforcesAppleRules() {
        assertEquals(
            listOf(UserListType.Standard, UserListType.Groceries, UserListType.SmartList),
            allowedEditableListTypes(null),
        )
        assertEquals(
            listOf(UserListType.SmartList),
            allowedEditableListTypes(UserListType.SmartList),
        )
        assertEquals(
            listOf(UserListType.Standard, UserListType.Groceries),
            allowedEditableListTypes(UserListType.Standard),
        )
        assertEquals(
            listOf(UserListType.Standard, UserListType.Groceries),
            allowedEditableListTypes(UserListType.Groceries),
        )
    }

    @Test
    fun defaultConversionTargetListRespectsAccountDefaultAndEligibility() {
        val localDefault = UserList(id = "reminders", name = "Reminders", color = STANDARD_LIST_COLOR, icon = STANDARD_LIST_ICON)
        val localOther = UserList(id = "local-2", name = "Errands", color = STANDARD_LIST_COLOR, icon = STANDARD_LIST_ICON)
        val cloudDefault = UserList(id = "${ICLOUD_ID_PREFIX}List/default", name = "Cloud Reminders", color = STANDARD_LIST_COLOR, icon = STANDARD_LIST_ICON)
        val cloudGroceries = UserList(id = "${ICLOUD_ID_PREFIX}List/groc", name = "Market", color = GROCERIES_LIST_COLOR, icon = GROCERIES_LIST_ICON, listType = UserListType.Groceries)
        val cloudShared = UserList(id = "${ICLOUD_ID_PREFIX}List/shared", name = "Family", color = STANDARD_LIST_COLOR, icon = STANDARD_LIST_ICON, isShared = true)
        val cloudSmart = UserList(id = "${ICLOUD_ID_PREFIX}SmartList/s1", name = "Flagged", color = SMART_LIST_COLOR, icon = SMART_LIST_ICON, listType = UserListType.SmartList)
        val group = UserList(id = "group-1", name = "Group", color = STANDARD_LIST_COLOR, icon = STANDARD_LIST_ICON, isGroup = true)
        val all = listOf(localDefault, localOther, cloudDefault, cloudGroceries, cloudShared, cloudSmart, group)

        assertEquals(localDefault, defaultConversionTargetList(localOther, all))
        assertNull(defaultConversionTargetList(localDefault, all))
        assertEquals(cloudDefault, defaultConversionTargetList(cloudGroceries, all))
        assertNull(defaultConversionTargetList(cloudDefault, all))
        assertNull(defaultConversionTargetList(cloudShared, all))
        assertNull(defaultConversionTargetList(cloudSmart, all))
        assertNull(defaultConversionTargetList(group, all))
    }

    @Test
    fun convertListToSmartListMovesRemindersFlattensSubtasksAndTags() {
        val defaultList = UserList(
            id = "${ICLOUD_ID_PREFIX}List/default",
            name = "Reminders",
            color = STANDARD_LIST_COLOR,
            icon = STANDARD_LIST_ICON,
            reminders = listOf(ListReminder(id = "${ICLOUD_ID_PREFIX}Reminder/existing", title = "Existing")),
            count = 1,
        )
        val sourceList = UserList(
            id = "${ICLOUD_ID_PREFIX}List/work",
            name = "Work Projects",
            color = Color(0xFFFF9500),
            icon = STANDARD_LIST_ICON,
            reminders = listOf(
                ListReminder(
                    id = "${ICLOUD_ID_PREFIX}Reminder/p1",
                    title = "Ship feature",
                    sectionId = "sec-1",
                    tags = listOf("urgent", "Work-Projects"),
                    subtasks = listOf(
                        ReminderSubtask(
                            id = "${ICLOUD_ID_PREFIX}Reminder/sub1",
                            title = "Write tests",
                            completed = false,
                        ),
                        ReminderSubtask(
                            id = "${ICLOUD_ID_PREFIX}Reminder/sub2",
                            title = "Done sub",
                            completed = true,
                        ),
                    ),
                ),
            ),
            count = 1,
        )
        val converted = convertListToSmartList(
            allLists = listOf(defaultList, sourceList),
            sourceListId = sourceList.id,
            name = "Work Projects",
            color = Color(0xFFFF9500),
            icon = STANDARD_LIST_ICON,
            newSmartListId = "list-smart-fixed",
        )!!

        assertEquals("list-smart-fixed", converted.newSmartListId)
        assertEquals("Work-Projects", converted.tagName)
        assertEquals(defaultList.id, converted.targetListId)

        val updatedDefault = converted.lists[0]
        assertEquals(4, updatedDefault.reminders.size)
        assertEquals(3, updatedDefault.count)
        val movedParent = updatedDefault.reminders.first { it.id == "${ICLOUD_ID_PREFIX}Reminder/p1" }
        assertNull(movedParent.sectionId)
        assertTrue(movedParent.subtasks.isEmpty())
        // Existing case-insensitive tag should not be duplicated.
        assertEquals(listOf("urgent", "Work-Projects"), movedParent.tags)
        val movedSub = updatedDefault.reminders.first { it.id == "${ICLOUD_ID_PREFIX}Reminder/sub1" }
        assertEquals(listOf("Work-Projects"), movedSub.tags)
        assertFalse(movedSub.completed)
        val movedDoneSub = updatedDefault.reminders.first { it.id == "${ICLOUD_ID_PREFIX}Reminder/sub2" }
        assertEquals(listOf("Work-Projects"), movedDoneSub.tags)
        assertTrue(movedDoneSub.completed)

        val replacedSmart = converted.lists[1]
        assertEquals("list-smart-fixed", replacedSmart.id)
        assertEquals(UserListType.SmartList, replacedSmart.listType)
        assertEquals(SMART_LIST_ICON, replacedSmart.icon)
        assertTrue(replacedSmart.reminders.isEmpty())
        assertEquals(TagsFilterOption.AllSelectedTags, replacedSmart.smartFilters?.tags)
        assertEquals(listOf("Work-Projects"), replacedSmart.smartFilters?.includedTags)

        // Custom or Emoji icon should be preserved when converting.
        val emojiConverted = convertListToSmartList(
            allLists = listOf(defaultList, sourceList),
            sourceListId = sourceList.id,
            name = "Work Projects",
            color = Color(0xFFFF9500),
            icon = "emoji:🚀",
            newSmartListId = "list-smart-emoji",
        )!!
        assertEquals("emoji:🚀", emojiConverted.lists[1].icon)
    }

    @Test
    fun mergeRemoteWhileUploadPendingKeepsUploadedPinsAndHealsDowngradedSmartList() {
        val listA = "${ICLOUD_ID_PREFIX}List/A"
        val listB = "${ICLOUD_ID_PREFIX}List/B"
        val smartId = "${ICLOUD_ID_PREFIX}SmartList/S1"
        val strayRem = ListReminder(id = "local-stray-1", title = "Stray")
        val smartFilters = SmartListFiltersState(tags = TagsFilterOption.AllSelectedTags, includedTags = listOf("work"))

        val before = listOf(
            UserList(id = listA, name = "Inbox", color = Color(0xFF007AFF.toInt()), icon = STANDARD_LIST_ICON),
            UserList(id = listB, name = "Work", color = Color(0xFF34C759.toInt()), icon = STANDARD_LIST_ICON),
            UserList(
                id = smartId,
                name = "Smart test",
                color = Color(0xFFFF9500.toInt()),
                icon = SMART_LIST_ICON,
                listType = UserListType.SmartList,
                smartFilters = smartFilters,
            ),
        )
        // Simulate older build downgrading SmartList to Standard and putting a reminder inside it,
        // while the user also pinned List/B on Android.
        val after = listOf(
            before[0],
            before[1],
            before[2].copy(listType = UserListType.Standard, smartFilters = null, reminders = listOf(strayRem), count = 1),
        )
        val change = CloudChangeSet("tok", 3L, before, after, oldPins = listOf(listA), pins = listOf(listB))

        val merged = mergeRemoteWhileUploadPending(
            change = change,
            remoteLists = listOf(
                RList("List/A", "Inbox", "#007AFF", 0u, "manual", null, "default", false, null, false),
                RList("List/B", "Work", "#34C759", 0u, "manual", null, "default", false, null, false),
            ),
            openItems = emptyList(),
            completedItems = emptyList(),
            strategy = ICloudMergeStrategy.MergeWithLocal,
            unconfirmedSteps = listOf(smartId to CloudField.Type),
            uploadedPinIds = setOf(listA, listB),
            sidebar = ICloudSidebar(
                """{"pins":{"List/A":100},"order":["A","B","S1"]}""",
                listOf(
                    RSmartList(
                        guid = "SmartList/S1",
                        kind = "custom",
                        title = "Smart test",
                        colour = "#FF9500",
                        emblem = null,
                        sorting = null,
                        filter = """{"operation":"and","hashtags":{"include":["work"],"operation":"and"}}""",
                    ),
                ),
            ),
        )

        // Pin upload for A (unpin) and B (pin) is preserved despite stale sidebar?.pins.
        assertEquals(listOf(listB), merged.newPins)
        assertEquals(listOf(listB), merged.newOldPins)
        // SmartList metadata is healed and stray reminder is rescued to the first standard iCloud list.
        val healedSmart = merged.newAfter.first { it.id == smartId }
        assertEquals(UserListType.SmartList, healedSmart.listType)
        assertEquals(TagsFilterOption.AllSelectedTags, healedSmart.smartFilters?.tags)
        assertEquals(listOf("work"), healedSmart.smartFilters?.includedTags)
        assertTrue(healedSmart.reminders.isEmpty())
        val inbox = merged.newAfter.first { it.id == listA }
        assertTrue(inbox.reminders.any { it.id == "local-stray-1" })
        // Permanent refusal classifier stops tight auto-retry storms only for permanent CloudKit refusals.
        assertTrue(isPermanentCloudRefusal("CloudKit refused the change: invalid attempt to update record from type 'SmartList' to 'List'"))
        assertTrue(isPermanentCloudRefusal("Only standard or grocery lists can change list type."))
        assertFalse(isPermanentCloudRefusal("CloudKit refused the change (503): service unavailable"))
        assertFalse(isPermanentCloudRefusal("Timed out waiting for iCloud"))

        // mergeICloudIntoLocalLists must never duplicate a SmartList/ guid present in both
        // remoteLists and sidebar.smart, and must rescue any stray reminder attached to it.
        val deduped = mergeICloudIntoLocalLists(
            localLists = emptyList(),
            remoteLists = listOf(
                RList("List/A", "Inbox", "#007AFF", 0u, "manual", null, "default", false, null, false),
                RList("SmartList/S1", "Smart test", "#FF9500", 1u, "manual", null, "default", false, null, false),
            ),
            openItems = listOf(
                RItem("Reminder/stray", "SmartList/S1", "Stray", null, null, false, false, 0L, null, null, null, false, null),
            ),
            completedItems = emptyList(),
            strategy = ICloudMergeStrategy.MergeWithLocal,
            sidebar = ICloudSidebar(
                """{"pins":{},"order":["A","S1"]}""",
                listOf(
                    RSmartList(
                        guid = "SmartList/S1",
                        kind = "custom",
                        title = "Smart test",
                        colour = "#FF9500",
                        emblem = null,
                        sorting = null,
                        filter = """{"operation":"and","hashtags":{"include":["work"],"operation":"and"}}""",
                    ),
                ),
            ),
        )
        assertEquals(1, deduped.count { it.id == "${ICLOUD_ID_PREFIX}SmartList/S1" })
        assertEquals(UserListType.SmartList, deduped.first { it.id == "${ICLOUD_ID_PREFIX}SmartList/S1" }.listType)
        assertTrue(deduped.first { it.id == "${ICLOUD_ID_PREFIX}List/A" }.reminders.any { it.id == "${ICLOUD_ID_PREFIX}Reminder/stray" })
    }

    @Test
    fun homePinSequenceAndMergeICloudSmartPrefsSyncBuiltInSmartLists() {
        val listA = "${ICLOUD_ID_PREFIX}List/A"
        val builtIn = mapOf(
            "all" to "SmartList/ALL",
            "urgent" to "SmartList/URG",
            "completed" to "SmartList/CMP",
            "assigned" to "SmartList/ASG",
        )
        val localPrefs = listOf(
            SmartListPreference("today", true),
            SmartListPreference("scheduled", true),
            SmartListPreference("completed", true),
            SmartListPreference("all", true),
            SmartListPreference("pinned:$listA", true),
            SmartListPreference("urgent", false),
            SmartListPreference("assigned", false),
        )
        assertEquals(
            listOf("${ICLOUD_ID_PREFIX}SmartList/CMP", "${ICLOUD_ID_PREFIX}SmartList/ALL", listA),
            homePinSequence(listOf(listA), localPrefs, builtIn, setOf(listA)),
        )
        val sidebar = ICloudSidebar(
            """{"pins":{"SmartList/ALL":100,"SmartList/URG":200,"List/A":300,"SmartList/CMP":0,"SmartList/ASG":0}}""",
            listOf(
                RSmartList("SmartList/ALL", "all", null, null, null, null, null),
                RSmartList("SmartList/URG", "urgent", null, null, null, null, null),
                RSmartList("SmartList/CMP", "completed", null, null, null, null, null),
                RSmartList("SmartList/ASG", "assigned", null, null, null, null, null),
            ),
        )
        // Fresh pull follows Apple's PinnedDate order while keeping unmanaged today/scheduled.
        val pulled = mergeICloudSmartPrefs(localPrefs, sidebar, setOf(listA))
        assertEquals(
            listOf("today", "scheduled", "all", "urgent", "pinned:$listA"),
            pulled.filter { it.isVisible }.map { it.id },
        )
        assertEquals(setOf("completed", "assigned"), pulled.filterNot { it.isVisible }.map { it.id }.toSet())

        // Newly uploaded Android reorder keeps its exact order despite stale sidebar pins.
        val keptUpload = mergeICloudSmartPrefs(
            localPrefs,
            sidebar,
            setOf(listA),
            uploadedPinIds = setOf("${ICLOUD_ID_PREFIX}SmartList/CMP", "${ICLOUD_ID_PREFIX}SmartList/ALL", "${ICLOUD_ID_PREFIX}SmartList/URG"),
        )
        assertEquals(
            listOf("today", "scheduled", "completed", "all", "pinned:$listA"),
            keptUpload.filter { it.isVisible }.map { it.id },
        )

        // ManualSortHint (ListType=4) controls unified order including implicit today/scheduled/flagged aliases.
        val aliases = mapOf(
            "today" to "UUID-TODAY",
            "scheduled" to "UUID-SCHED",
            "flagged" to "UUID-FLAG",
        )
        val hintSidebar = ICloudSidebar(
            """{
                "pins":{"SmartList/ALL":100,"SmartList/URG":200,"SmartList/CMP":300,"SmartList/ASG":0,"List/A":400},
                "pinnedHint":{"recordName":"ManualSortHint/H","order":["ALL","UUID-SCHED","UUID-FLAG","UUID-TODAY","CMP","URG","ASG","A"]}
            }""",
            listOf(
                RSmartList("SmartList/ALL", "all", null, null, null, null, null),
                RSmartList("SmartList/URG", "urgent", null, null, null, null, null),
                RSmartList("SmartList/CMP", "completed", null, null, null, null, null),
                RSmartList("SmartList/ASG", "assigned", null, null, null, null, null),
            ),
        )
        val withFlagged = localPrefs + SmartListPreference("flagged", true)
        // Without ManualSortHint, implicit aliases must not be hidden by SmartList.PinnedDate fallback.
        val pulledNoHint = mergeICloudSmartPrefs(withFlagged, sidebar, setOf(listA), hintAliases = aliases)
        assertEquals(
            listOf("today", "scheduled", "all", "urgent", "pinned:$listA", "flagged"),
            pulledNoHint.filter { it.isVisible }.map { it.id },
        )
        val pulledHint = mergeICloudSmartPrefs(withFlagged, hintSidebar, setOf(listA), hintAliases = aliases)
        assertEquals(
            listOf("all", "scheduled", "flagged", "today", "completed", "urgent", "pinned:$listA"),
            pulledHint.filter { it.isVisible }.map { it.id },
        )
        assertEquals(
            listOf("UUID-TODAY", "ALL", "UUID-SCHED", "UUID-FLAG", "CMP", "URG", "ASG", "A", "UNMAPPED-X"),
            computePinnedHintOrder(
                oldSmartPrefs = pulledHint,
                newSmartPrefs = listOf(
                    SmartListPreference("today", true),
                    SmartListPreference("all", true),
                    SmartListPreference("scheduled", true),
                    SmartListPreference("flagged", true),
                    SmartListPreference("completed", true),
                    SmartListPreference("urgent", true),
                    SmartListPreference("pinned:$listA", true),
                    SmartListPreference("assigned", false),
                ),
                oldPins = listOf(listA),
                newPins = listOf(listA),
                builtInSmartGuids = builtIn,
                hintAliases = aliases,
                existingHintOrder = hintSidebar.pinnedHintOrder + "UNMAPPED-X",
                validListIds = setOf(listA),
            ),
        )
    }
}
