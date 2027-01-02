package com.todo.app

import java.util.UUID

/**
 * Deterministic three-way snapshot merger for bidirectional cloud sync.
 *
 * Unlike manual file import ([ImportMergePlanner]), which intentionally duplicates conflicting
 * lists, cloud sync merges lists, sections, reminders, templates, and deletions in-place by ID
 * against the last synced baseline snapshot so two devices editing the same list converge without
 * spawning conflict copies.
 */
internal object CloudSyncMerge {

    fun merge(
        base: AppSnapshot?,
        local: AppSnapshot,
        remote: AppSnapshot,
        remoteIsNewer: Boolean,
    ): AppSnapshot {
        val mergedTemplates = mergeTemplates(
            base = base?.templates,
            local = local.templates,
            remote = remote.templates,
            remoteIsNewer = remoteIsNewer,
        )
        val templateIds = mergedTemplates.mapTo(HashSet()) { it.id }

        val rawLists = mergeLists(
            base = base?.lists,
            local = local.lists,
            remote = remote.lists,
            templateIds = templateIds,
            remoteIsNewer = remoteIsNewer,
        )
        val cleanLists = sanitizeLists(rawLists, templateIds)
        val activeReminderIds = cleanLists.flatMapTo(HashSet()) { list ->
            list.reminders.map { it.id }
        }
        val listIds = cleanLists.mapTo(HashSet()) { it.id }
        val nonGroupListIds = cleanLists.filter { !it.isGroup }.mapTo(HashSet()) { it.id }

        val mergedDeleted = mergeRecentlyDeleted(
            base = base?.recentlyDeleted,
            local = local.recentlyDeleted,
            remote = remote.recentlyDeleted,
            activeReminderIds = activeReminderIds,
            listIds = listIds,
            remoteIsNewer = remoteIsNewer,
        )

        val mergedPinned = mergeIdList(
            base = base?.pinnedListIds,
            local = local.pinnedListIds,
            remote = remote.pinnedListIds,
            remoteIsNewer = remoteIsNewer,
        ).filter { it in nonGroupListIds }.distinct()

        val mergedSmartPrefs = mergeSmartPrefs(
            base = base?.smartListPreferences,
            local = local.smartListPreferences,
            remote = remote.smartListPreferences,
            remoteIsNewer = remoteIsNewer,
        )

        val mergedTags = mergeIdList(
            base = base?.tagCatalog,
            local = local.tagCatalog,
            remote = remote.tagCatalog,
            remoteIsNewer = remoteIsNewer,
        ).filter { it.isNotBlank() }.distinct()

        val mergedTodayOrder = pickTodayOrder(
            base = base?.todaySectionOrder,
            local = local.todaySectionOrder,
            remote = remote.todaySectionOrder,
            remoteIsNewer = remoteIsNewer,
        )

        val mergedGroceryPrefs = mergeGroceryPrefs(
            base = base?.groceryPreferences,
            local = local.groceryPreferences,
            remote = remote.groceryPreferences,
            listIds = listIds,
            remoteIsNewer = remoteIsNewer,
        )

        return AppSnapshot(
            lists = cleanLists,
            pinnedListIds = mergedPinned,
            smartListPreferences = mergedSmartPrefs,
            templates = mergedTemplates,
            recentlyDeleted = mergedDeleted,
            tagCatalog = mergedTags,
            todaySectionOrder = mergedTodayOrder,
            groceryPreferences = mergedGroceryPrefs,
            preferences = mergePreferences(base?.preferences, local.preferences, remote.preferences, remoteIsNewer),
        )
    }

    internal fun mergePreferences(
        base: List<PrefsGroup>?,
        local: List<PrefsGroup>,
        remote: List<PrefsGroup>,
        remoteIsNewer: Boolean,
    ): List<PrefsGroup> {
        val merged = mergeEntities(
            base = base?.let(PreferencesBackup::flatten),
            local = PreferencesBackup.flatten(local),
            remote = PreferencesBackup.flatten(remote),
            remoteIsNewer = remoteIsNewer,
            id = { "${it.first}\u0000${it.second}" },
        )
        return PreferencesBackup.regroup(merged, (local + remote).map { it.name })
    }

    /**
     * Generic by-id three-way merge for collections that have no per-field rules. An item deleted on one
     * side is dropped only when the other side did not change it since [base]; otherwise the edit wins.
     * [normalize] removes data that never travels through sync (media) before items are compared, and
     * [keepLocalMedia] puts it back on the chosen item.
     */
    internal fun <T> mergeEntities(
        base: List<T>?,
        local: List<T>,
        remote: List<T>,
        remoteIsNewer: Boolean,
        id: (T) -> String,
        normalize: (T) -> T = { it },
        keepLocalMedia: (picked: T, mine: T) -> T = { picked, _ -> picked },
    ): List<T> {
        val baseById = base?.associateBy(id)
        val localById = local.associateBy(id)
        val remoteById = remote.associateBy(id)
        val orderedIds = LinkedHashSet<String>().apply {
            local.forEach { add(id(it)) }
            remote.forEach { add(id(it)) }
        }
        val result = ArrayList<T>(orderedIds.size)
        for (key in orderedIds) {
            val mine = localById[key]
            val theirs = remoteById[key]
            val before = baseById?.get(key)
            val keepBefore = before?.let(normalize)
            val picked: T? = when {
                mine != null && theirs != null -> {
                    val m = normalize(mine)
                    val t = normalize(theirs)
                    when {
                        m == t -> mine
                        keepBefore != null && m == keepBefore -> keepLocalMedia(theirs, mine)
                        keepBefore != null && t == keepBefore -> mine
                        remoteIsNewer -> keepLocalMedia(theirs, mine)
                        else -> mine
                    }
                }
                mine != null -> if (keepBefore != null && normalize(mine) == keepBefore) null else mine
                theirs != null -> if (keepBefore != null && normalize(theirs) == keepBefore) null else theirs
                else -> null
            }
            if (picked != null) result += picked
        }
        return result
    }

    private fun mergeLists(
        base: List<UserList>?,
        local: List<UserList>,
        remote: List<UserList>,
        templateIds: Set<String>,
        remoteIsNewer: Boolean,
    ): List<UserList> {
        val merged = mergeOrdered(
            base = base,
            local = local,
            remote = remote,
            idOf = { it.id },
            digestOf = BackupCodec::listDigest,
            sortKeyOf = { if (it.isGroup) 0L to it.id else 1L to it.id },
            remoteIsNewer = remoteIsNewer,
        ) { b, l, r ->
            mergeSingleList(b, l, r, remoteIsNewer)
        }
        return merged.map { list ->
            val sanitizedTemplateId = list.templateId?.takeIf { it in templateIds }
            val validCount = if (list.isGroup) 0 else list.reminders.count { !it.completed }
            list.copy(
                templateId = sanitizedTemplateId,
                count = validCount,
            )
        }
    }

    private fun mergeSingleList(
        base: UserList?,
        local: UserList,
        remote: UserList,
        remoteIsNewer: Boolean,
    ): UserList {
        val b = base
        val mergedSections = mergeOrdered(
            base = b?.sections,
            local = local.sections,
            remote = remote.sections,
            idOf = { it.id },
            digestOf = { "${it.title}\u0000${it.collapsed}" },
            sortKeyOf = { 0L to it.id },
            remoteIsNewer = remoteIsNewer,
        ) { secBase, secLocal, secRemote ->
            if (secBase != null && secLocal.title == secBase.title && secLocal.collapsed == secBase.collapsed) {
                secRemote
            } else if (secBase != null && secRemote.title == secBase.title && secRemote.collapsed == secBase.collapsed) {
                secLocal
            } else {
                ListSection(
                    id = secLocal.id,
                    title = pickFieldB(secBase != null, secBase?.title, secLocal.title, secRemote.title, remoteIsNewer),
                    collapsed = pickFieldB(secBase != null, secBase?.collapsed, secLocal.collapsed, secRemote.collapsed, remoteIsNewer),
                )
            }
        }
        val sectionIds = mergedSections.mapTo(HashSet()) { it.id }

        val mergedReminders = mergeOrdered(
            base = b?.reminders,
            local = local.reminders,
            remote = remote.reminders,
            idOf = { it.id },
            digestOf = BackupCodec::reminderDigest,
            sortKeyOf = { it.createdAt to it.id },
            remoteIsNewer = remoteIsNewer,
        ) { remBase, remLocal, remRemote ->
            mergeSingleReminder(remBase, remLocal, remRemote, remoteIsNewer)
        }.map { reminder ->
            if (reminder.sectionId != null && reminder.sectionId !in sectionIds) {
                reminder.copy(sectionId = null)
            } else {
                reminder
            }
        }

        val isGroup = pickFieldB(b != null, b?.isGroup, local.isGroup, remote.isGroup, remoteIsNewer)
        return UserList(
            id = local.id,
            name = pickFieldB(b != null, b?.name, local.name, remote.name, remoteIsNewer),
            color = pickFieldB(b != null, b?.color, local.color, remote.color, remoteIsNewer),
            icon = pickFieldB(b != null, b?.icon, local.icon, remote.icon, remoteIsNewer),
            count = if (isGroup) 0 else mergedReminders.count { !it.completed },
            reminders = mergedReminders,
            sections = mergedSections,
            columns = pickFieldB(b != null, b?.columns, local.columns, remote.columns, remoteIsNewer),
            showCompleted = pickFieldB(b != null, b?.showCompleted, local.showCompleted, remote.showCompleted, remoteIsNewer),
            othersCollapsed = pickFieldB(b != null, b?.othersCollapsed, local.othersCollapsed, remote.othersCollapsed, remoteIsNewer),
            sort = pickFieldB(b != null, b?.sort, local.sort, remote.sort, remoteIsNewer),
            ascending = pickFieldB(b != null, b?.ascending, local.ascending, remote.ascending, remoteIsNewer),
            isGroup = isGroup,
            parentGroupId = pickFieldB(b != null, b?.parentGroupId, local.parentGroupId, remote.parentGroupId, remoteIsNewer),
            templateId = pickFieldB(b != null, b?.templateId, local.templateId, remote.templateId, remoteIsNewer),
            listType = pickFieldB(b != null, b?.listType, local.listType, remote.listType, remoteIsNewer),
            smartFilters = pickFieldB(b != null, b?.smartFilters, local.smartFilters, remote.smartFilters, remoteIsNewer),
        )
    }

    private fun mergeSingleReminder(
        base: ListReminder?,
        local: ListReminder,
        remote: ListReminder,
        remoteIsNewer: Boolean,
    ): ListReminder {
        val localDigest = BackupCodec.reminderDigest(local)
        val remoteDigest = BackupCodec.reminderDigest(remote)
        if (localDigest == remoteDigest) {
            return local
        }
        val baseDigest = base?.let(BackupCodec::reminderDigest)
        if (base != null && localDigest == baseDigest) {
            return remote.copy(imageUris = local.imageUris)
        }
        if (base != null && remoteDigest == baseDigest) {
            return local
        }
        val b = base
        val preferRemote = if (b == null) {
            val lCompletedAt = local.completedAt ?: 0L
            val rCompletedAt = remote.completedAt ?: 0L
            when {
                rCompletedAt != lCompletedAt -> rCompletedAt > lCompletedAt
                remote.createdAt != local.createdAt -> remote.createdAt > local.createdAt
                else -> remoteIsNewer
            }
        } else {
            remoteIsNewer
        }

        fun stripSub(sub: ReminderSubtask) = sub.copy(details = sub.details?.let(BackupCodec::stripReminderMedia))
        val strippedLocalSubtasks = local.subtasks.map(::stripSub)
        val strippedRemoteSubtasks = remote.subtasks.map(::stripSub)
        val mergedSubtasks = if (strippedLocalSubtasks == strippedRemoteSubtasks) {
            local.subtasks
        } else {
            // Merge per subtask id so concurrent additions/edits of different subtasks both survive.
            mergeOrdered(
                base = b?.subtasks,
                local = local.subtasks,
                remote = remote.subtasks,
                idOf = { it.id },
                digestOf = { stripSub(it).toString() },
                sortKeyOf = { 0L to it.id },
                remoteIsNewer = preferRemote,
            ) { sBase, sLocal, sRemote ->
                val lDigest = stripSub(sLocal)
                val rDigest = stripSub(sRemote)
                val bDigest = sBase?.let(::stripSub)
                fun remoteWithLocalMedia(): ReminderSubtask {
                    val localDetails = sLocal.details
                    val remoteDetails = sRemote.details
                    return if (localDetails != null && remoteDetails != null) {
                        sRemote.copy(details = remoteDetails.copy(imageUris = localDetails.imageUris))
                    } else {
                        sRemote
                    }
                }
                when {
                    lDigest == rDigest -> sLocal
                    bDigest != null && lDigest == bDigest -> remoteWithLocalMedia()
                    bDigest != null && rDigest == bDigest -> sLocal
                    preferRemote -> remoteWithLocalMedia()
                    else -> sLocal
                }
            }
        }

        // Latitude and longitude describe one point, so they merge as a pair.
        val coordinates = pickFieldB(
            b != null,
            b?.let { it.locationLatitude to it.locationLongitude },
            local.locationLatitude to local.locationLongitude,
            remote.locationLatitude to remote.locationLongitude,
            preferRemote,
        )
        return ListReminder(
            id = local.id,
            title = pickFieldB(b != null, b?.title, local.title, remote.title, preferRemote),
            notes = pickFieldB(b != null, b?.notes, local.notes, remote.notes, preferRemote),
            completed = pickFieldB(b != null, b?.completed, local.completed, remote.completed, preferRemote),
            completedAt = pickFieldB(b != null, b?.completedAt, local.completedAt, remote.completedAt, preferRemote),
            sectionId = pickFieldB(b != null, b?.sectionId, local.sectionId, remote.sectionId, preferRemote),
            createdAt = minOf(local.createdAt, remote.createdAt),
            dueAt = pickFieldB(b != null, b?.dueAt, local.dueAt, remote.dueAt, preferRemote),
            repeatAnchorDay = pickFieldB(b != null, b?.repeatAnchorDay, local.repeatAnchorDay, remote.repeatAnchorDay, preferRemote),
            priority = pickFieldB(b != null, b?.priority, local.priority, remote.priority, preferRemote),
            url = pickFieldB(b != null, b?.url, local.url, remote.url, preferRemote),
            webLinks = run {
                val mergedUrl = pickFieldB(b != null, b?.url, local.url, remote.url, preferRemote)
                val mergedLinks = pickFieldB(b != null, b?.webLinks, local.webLinks, remote.webLinks, preferRemote)
                val normUrl = normalizeWebUrl(mergedUrl)
                val firstNorm = mergedLinks.firstOrNull()?.url?.let(::normalizeWebUrl)
                if (mergedLinks.isNotEmpty() && normUrl != null && firstNorm != normUrl) {
                    resolveWebLinks(normUrl, listOf(ReminderWebLink(url = normUrl)) + mergedLinks)
                } else {
                    mergedLinks
                }
            },
            dateEnabled = pickFieldB(b != null, b?.dateEnabled, local.dateEnabled, remote.dateEnabled, preferRemote),
            timeEnabled = pickFieldB(b != null, b?.timeEnabled, local.timeEnabled, remote.timeEnabled, preferRemote),
            timeZoneId = pickFieldB(b != null, b?.timeZoneId, local.timeZoneId, remote.timeZoneId, preferRemote),
            urgent = pickFieldB(b != null, b?.urgent, local.urgent, remote.urgent, preferRemote),
            flagged = pickFieldB(b != null, b?.flagged, local.flagged, remote.flagged, preferRemote),
            repeatRule = pickFieldB(b != null, b?.repeatRule, local.repeatRule, remote.repeatRule, preferRemote),
            earlyReminderMinutes = pickFieldB(b != null, b?.earlyReminderMinutes, local.earlyReminderMinutes, remote.earlyReminderMinutes, preferRemote),
            tags = pickFieldB(b != null, b?.tags, local.tags, remote.tags, preferRemote),
            subtasks = mergedSubtasks,
            locationEnabled = pickFieldB(b != null, b?.locationEnabled, local.locationEnabled, remote.locationEnabled, preferRemote),
            locationPreset = pickFieldB(b != null, b?.locationPreset, local.locationPreset, remote.locationPreset, preferRemote),
            locationName = pickFieldB(b != null, b?.locationName, local.locationName, remote.locationName, preferRemote),
            locationTrigger = pickFieldB(b != null, b?.locationTrigger, local.locationTrigger, remote.locationTrigger, preferRemote),
            locationLatitude = coordinates.first,
            locationLongitude = coordinates.second,
            whenMessagingEnabled = pickFieldB(b != null, b?.whenMessagingEnabled, local.whenMessagingEnabled, remote.whenMessagingEnabled, preferRemote),
            messagingContactName = pickFieldB(b != null, b?.messagingContactName, local.messagingContactName, remote.messagingContactName, preferRemote),
            imageUris = local.imageUris,
            isManualCategory = pickFieldB(b != null, b?.isManualCategory, local.isManualCategory, remote.isManualCategory, preferRemote),
        )
    }

    private fun mergeTemplates(
        base: List<ListTemplate>?,
        local: List<ListTemplate>,
        remote: List<ListTemplate>,
        remoteIsNewer: Boolean,
    ): List<ListTemplate> = mergeOrdered(
        base = base,
        local = local,
        remote = remote,
        idOf = { it.id },
        digestOf = BackupCodec::templateDigest,
        sortKeyOf = { 0L to it.id },
        remoteIsNewer = remoteIsNewer,
    ) { b, l, r ->
        val lDigest = BackupCodec.templateDigest(l)
        val rDigest = BackupCodec.templateDigest(r)
        val bDigest = b?.let(BackupCodec::templateDigest)
        when {
            lDigest == rDigest -> l
            b != null && lDigest == bDigest -> r.copy(
                reminders = r.reminders.map { rr ->
                    val lr = l.reminders.firstOrNull { it.id == rr.id }
                    if (lr != null) rr.copy(imageUris = lr.imageUris) else rr
                },
            )
            b != null && rDigest == bDigest -> l
            remoteIsNewer -> r
            else -> l
        }
    }

    private fun mergeRecentlyDeleted(
        base: List<DeletedReminder>?,
        local: List<DeletedReminder>,
        remote: List<DeletedReminder>,
        activeReminderIds: Set<String>,
        listIds: Set<String>,
        remoteIsNewer: Boolean,
    ): List<DeletedReminder> {
        val merged = mergeOrdered(
            base = base,
            local = local,
            remote = remote,
            idOf = { it.reminder.id },
            digestOf = BackupCodec::deletedDigest,
            sortKeyOf = { it.deletedAt to it.reminder.id },
            remoteIsNewer = remoteIsNewer,
        ) { b, l, r ->
            val lDigest = BackupCodec.deletedDigest(l)
            val rDigest = BackupCodec.deletedDigest(r)
            val bDigest = b?.let(BackupCodec::deletedDigest)
            when {
                lDigest == rDigest -> l
                b != null && lDigest == bDigest -> r.copy(reminder = r.reminder.copy(imageUris = l.reminder.imageUris))
                b != null && rDigest == bDigest -> l
                r.deletedAt != l.deletedAt -> if (r.deletedAt > l.deletedAt) r else l
                remoteIsNewer -> r
                else -> l
            }
        }
        return merged
            .filter { it.reminder.id !in activeReminderIds }
            .map { item ->
                val validListId = item.originalListId?.takeIf { it in listIds }
                if (validListId != item.originalListId) item.copy(originalListId = validListId) else item
            }
    }

    private fun mergeSmartPrefs(
        base: List<SmartListPreference>?,
        local: List<SmartListPreference>,
        remote: List<SmartListPreference>,
        remoteIsNewer: Boolean,
    ): List<SmartListPreference> = mergeOrdered(
        base = base,
        local = local,
        remote = remote,
        idOf = { it.id },
        digestOf = { "${it.id}:${it.isVisible}" },
        sortKeyOf = { 0L to it.id },
        remoteIsNewer = remoteIsNewer,
    ) { b, l, r ->
        SmartListPreference(
            id = l.id,
            isVisible = pickFieldB(b != null, b?.isVisible, l.isVisible, r.isVisible, remoteIsNewer),
        )
    }

    private fun mergeGroceryPrefs(
        base: List<GroceryPreference>?,
        local: List<GroceryPreference>,
        remote: List<GroceryPreference>,
        listIds: Set<String>,
        remoteIsNewer: Boolean,
    ): List<GroceryPreference> = mergeOrdered(
        base = base,
        local = local,
        remote = remote,
        idOf = { "${it.listId}\u0000${it.normalizedItem}" },
        digestOf = { "${it.listId}\u0000${it.normalizedItem}\u0000${it.category.id}" },
        sortKeyOf = { 0L to "${it.listId}\u0000${it.normalizedItem}" },
        remoteIsNewer = remoteIsNewer,
    ) { b, l, r ->
        GroceryPreference(
            listId = l.listId,
            normalizedItem = l.normalizedItem,
            category = pickFieldB(b != null, b?.category, l.category, r.category, remoteIsNewer),
        )
    }.filter { it.listId in listIds }

    private fun mergeIdList(
        base: List<String>?,
        local: List<String>,
        remote: List<String>,
        remoteIsNewer: Boolean,
    ): List<String> = mergeOrdered(
        base = base,
        local = local,
        remote = remote,
        idOf = { it },
        digestOf = { it },
        sortKeyOf = { 0L to it },
        remoteIsNewer = remoteIsNewer,
    ) { _, l, _ -> l }

    private fun pickTodayOrder(
        base: List<String>?,
        local: List<String>,
        remote: List<String>,
        remoteIsNewer: Boolean,
    ): List<String> {
        val defaultOrder = TodayTimeBucket.entries.map { it.name }
        val cleanLocal = local.takeIf { it.size == 3 && it.distinct().size == 3 } ?: defaultOrder
        val cleanRemote = remote.takeIf { it.size == 3 && it.distinct().size == 3 } ?: defaultOrder
        val cleanBase = base?.takeIf { it.size == 3 && it.distinct().size == 3 }
        return pickField(cleanBase, cleanLocal, cleanRemote, remoteIsNewer)
    }

    /**
     * Ensures invariants required by [BackupCodec.decode] hold after merging:
     * no dangling group links, no duplicate active reminder or subtask IDs across lists.
     */
    private fun sanitizeLists(
        lists: List<UserList>,
        templateIds: Set<String>,
    ): List<UserList> {
        val groupIds = lists.filter { it.isGroup }.mapTo(HashSet()) { it.id }
        val validListIds = lists.mapTo(HashSet()) { it.id }
        val seenReminderIds = HashSet<String>()
        val seenSubtaskIds = HashSet<String>()
        return lists.map { list ->
            val parentGroupId = if (!list.isGroup) list.parentGroupId?.takeIf { it in groupIds } else null
            val templateId = list.templateId?.takeIf { it in templateIds }
            val smartFilters = list.smartFilters?.copy(
                selectedListIds = list.smartFilters.selectedListIds.filter { it in validListIds },
            )
            val reminders = list.reminders.map { reminder ->
                val reminderId = if (seenReminderIds.add(reminder.id)) {
                    reminder.id
                } else {
                    UUID.nameUUIDFromBytes("dedup:${list.id}:${reminder.id}".toByteArray()).toString()
                        .also { seenReminderIds.add(it) }
                }
                val subtasks = reminder.subtasks.map { subtask ->
                    val subtaskId = if (seenSubtaskIds.add(subtask.id)) {
                        subtask.id
                    } else {
                        UUID.nameUUIDFromBytes("dedup-sub:$reminderId:${subtask.id}".toByteArray()).toString()
                            .also { seenSubtaskIds.add(it) }
                    }
                    subtask.copy(id = subtaskId)
                }
                reminder.copy(id = reminderId, subtasks = subtasks)
            }
            list.copy(
                parentGroupId = parentGroupId,
                templateId = templateId,
                smartFilters = smartFilters,
                reminders = reminders,
                count = if (list.isGroup) 0 else reminders.count { !it.completed },
            )
        }
    }

    private fun <T> mergeOrdered(
        base: List<T>?,
        local: List<T>,
        remote: List<T>,
        idOf: (T) -> String,
        digestOf: (T) -> String,
        sortKeyOf: (T) -> Pair<Long, String>,
        remoteIsNewer: Boolean,
        mergeConflict: (b: T?, l: T, r: T) -> T,
    ): List<T> {
        val baseMap = base?.associateBy(idOf).orEmpty()
        val localMap = local.associateBy(idOf)
        val remoteMap = remote.associateBy(idOf)

        val resolved = LinkedHashMap<String, T>()
        val allIds = LinkedHashSet<String>().apply {
            addAll(localMap.keys)
            addAll(remoteMap.keys)
            addAll(baseMap.keys)
        }
        for (id in allIds) {
            val b = baseMap[id]
            val l = localMap[id]
            val r = remoteMap[id]
            val chosen: T? = when {
                l != null && r != null -> when {
                    digestOf(l) == digestOf(r) -> l
                    b == null -> mergeConflict(null, l, r)
                    digestOf(l) == digestOf(b) -> mergeConflict(b, l, r)
                    digestOf(r) == digestOf(b) -> l
                    else -> mergeConflict(b, l, r)
                }
                l != null && r == null -> when {
                    b == null -> l
                    digestOf(l) != digestOf(b) -> l
                    else -> null
                }
                l == null && r != null -> when {
                    b == null -> r
                    digestOf(r) != digestOf(b) -> r
                    else -> null
                }
                else -> null
            }
            if (chosen != null) {
                resolved[id] = chosen
            }
        }
        if (resolved.isEmpty()) return emptyList()

        val keptIds = resolved.keys
        val localOnlyNewIds = keptIds.filter { id -> id !in baseMap && id in localMap && id !in remoteMap }.toSet()
        val remoteOnlyNewIds = keptIds.filter { id -> id !in baseMap && id in remoteMap && id !in localMap }.toSet()

        if (localOnlyNewIds.isEmpty() && remoteOnlyNewIds.isNotEmpty()) {
            val localCommon = local.map(idOf).filter { it in baseMap && it in keptIds }
            val baseCommon = base?.map(idOf)?.filter { it in localMap && it in keptIds }.orEmpty()
            val localReorderedExisting = base != null && localCommon != baseCommon
            if (!localReorderedExisting) {
                val ordered = ArrayList<T>(resolved.size)
                val emitted = HashSet<String>()
                remote.forEach { item ->
                    val id = idOf(item)
                    resolved[id]?.let {
                        if (emitted.add(id)) ordered.add(it)
                    }
                }
                local.forEach { item ->
                    val id = idOf(item)
                    resolved[id]?.let {
                        if (emitted.add(id)) ordered.add(it)
                    }
                }
                return ordered
            }
        }

        if (remoteOnlyNewIds.isEmpty() && localOnlyNewIds.isNotEmpty()) {
            val remoteCommon = remote.map(idOf).filter { it in baseMap && it in keptIds }
            val baseCommon = base?.map(idOf)?.filter { it in remoteMap && it in keptIds }.orEmpty()
            val remoteReorderedExisting = base != null && remoteCommon != baseCommon
            if (!remoteReorderedExisting) {
                val ordered = ArrayList<T>(resolved.size)
                val emitted = HashSet<String>()
                local.forEach { item ->
                    val id = idOf(item)
                    resolved[id]?.let {
                        if (emitted.add(id)) ordered.add(it)
                    }
                }
                remote.forEach { item ->
                    val id = idOf(item)
                    resolved[id]?.let {
                        if (emitted.add(id)) ordered.add(it)
                    }
                }
                return ordered
            }
        }

        // General convergent order: shared/existing items follow the modified spine (or newer spine
        // on mutual reorder), while concurrent brand-new items append in deterministic sort order.
        val spineSource = if (base != null) {
            val sharedExistingIds = keptIds.filter { it in baseMap && it in localMap && it in remoteMap }.toSet()
            val baseShared = base.map(idOf).filter { it in sharedExistingIds }
            val localShared = local.map(idOf).filter { it in sharedExistingIds }
            val remoteShared = remote.map(idOf).filter { it in sharedExistingIds }
            val localReordered = localShared != baseShared
            val remoteReordered = remoteShared != baseShared
            when {
                remoteReordered && !localReordered -> remote
                localReordered && !remoteReordered -> local
                remoteIsNewer -> remote
                else -> local
            }
        } else {
            if (remoteIsNewer) remote else local
        }

        val ordered = ArrayList<T>(resolved.size)
        val emitted = HashSet<String>()

        if (base != null) {
            spineSource.forEach { item ->
                val id = idOf(item)
                if (id in baseMap) {
                    resolved[id]?.let {
                        if (emitted.add(id)) ordered.add(it)
                    }
                }
            }
        } else {
            // Without a baseline, items present on both devices come first in spine order so both
            // devices converge to the exact same sequence when concurrent additions are sorted.
            spineSource.forEach { item ->
                val id = idOf(item)
                if (id in localMap && id in remoteMap) {
                    resolved[id]?.let {
                        if (emitted.add(id)) ordered.add(it)
                    }
                }
            }
        }

        val remainingNew = resolved.entries
            .filter { (id, _) -> id !in emitted }
            .map { it.value }
            .sortedWith(compareBy<T>({ sortKeyOf(it).first }, { sortKeyOf(it).second }, { idOf(it) }))
        ordered.addAll(remainingNew)
        return ordered
    }

    /**
     * Three-way pick that distinguishes "no baseline row at all" ([hasBase] false) from a baseline
     * whose value is genuinely null, so nullable fields (due date, repeat rule...) merge correctly.
     */
    private fun <V> pickFieldB(
        hasBase: Boolean,
        base: V?,
        local: V,
        remote: V,
        remoteIsNewer: Boolean,
    ): V = when {
        local == remote -> local
        !hasBase -> if (remoteIsNewer) remote else local
        local == base -> remote
        remote == base -> local
        else -> if (remoteIsNewer) remote else local
    }

    private fun <V> pickField(
        base: V?,
        local: V,
        remote: V,
        remoteIsNewer: Boolean,
    ): V = when {
        local == remote -> local
        base == null -> if (remoteIsNewer) remote else local
        local == base -> remote
        remote == base -> local
        else -> if (remoteIsNewer) remote else local
    }
}
