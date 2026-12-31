package com.todo.app

/**
 * Conservative merge planner.
 *
 * There is no common-ancestor or per-field revision data, so the planner never overwrites an
 * entity by timestamp or name. Identical content is skipped, a conflicting entity becomes a new
 * copy with every nested reference remapped, and a persistent mapping lets the same file be
 * imported again without creating an endless chain of copies.
 */
internal object ImportMergePlanner {

    data class Plan(
        val snapshot: AppSnapshot,
        val counts: ImportCounts,
        val entries: List<MergeMapEntry>,
        val warnings: List<ImportWarning>,
    )

    private sealed interface ListAction {
        data class Keep(val localId: String) : ListAction
        data class Add(val localId: String, val copy: Boolean) : ListAction
    }

    fun replace(backup: TodoBackup, now: Long = System.currentTimeMillis()): Plan {
        val pruned = RecentlyDeletedStore.pruneExpired(backup.data.recentlyDeleted, now)
        val expired = backup.data.recentlyDeleted.size - pruned.size
        val data = backup.data.copy(recentlyDeleted = pruned)
        return Plan(
            snapshot = data,
            counts = ImportCounts(
                newLists = data.lists.size,
                newReminders = data.reminderCount,
                newTemplates = data.templates.size,
                newDeleted = data.recentlyDeleted.size,
                expiredDeleted = expired,
            ),
            entries = emptyList(),
            warnings = if (expired > 0) listOf(ImportWarning.ExpiredDeleted) else emptyList(),
        )
    }

    fun merge(
        current: AppSnapshot,
        backup: TodoBackup,
        existingMap: List<MergeMapEntry>,
        now: Long = System.currentTimeMillis(),
    ): Plan {
        var duplicates = 0
        var conflicts = 0
        var newReminders = 0
        var newTemplates = 0
        var settingConflicts = 0
        var editedCopyDetected = false
        val warnings = linkedSetOf<ImportWarning>()
        val newEntries = mutableListOf<MergeMapEntry>()
        val sourceId = backup.sourceId

        val resultLists = current.lists.toMutableList()
        val resultTemplates = current.templates.toMutableList()
        val resultDeleted = current.recentlyDeleted.toMutableList()
        val importedData = backup.data

        // ---- Templates first: lists may reference a remapped template copy. ----
        val templateIdMap = mutableMapOf<String, String>()
        importedData.templates.forEach { template ->
            val existing = current.templates.firstOrNull { it.id == template.id }
            val digest = BackupCodec.templateDigest(template)
            when {
                existing == null -> {
                    resultTemplates.add(template)
                    templateIdMap[template.id] = template.id
                    newTemplates++
                }
                BackupCodec.templateDigest(existing) == digest -> {
                    templateIdMap[template.id] = existing.id
                    duplicates++
                }
                else -> {
                    val reusable = reusableId(existingMap, sourceId, MergeMapEntry.KIND_TEMPLATE, template.id, digest) { localId ->
                        current.templates.firstOrNull { it.id == localId }?.let(BackupCodec::templateDigest)
                    }
                    if (reusable != null) {
                        templateIdMap[template.id] = reusable
                        duplicates++
                    } else {
                        if (existingMap.any { it.sourceId == sourceId && it.kind == MergeMapEntry.KIND_TEMPLATE && it.sourceEntityId == template.id }) {
                            editedCopyDetected = true
                        }
                        val copy = copyTemplate(template)
                        resultTemplates.add(copy)
                        templateIdMap[template.id] = copy.id
                        newTemplates++
                        conflicts++
                        newEntries += entry(sourceId, MergeMapEntry.KIND_TEMPLATE, template.id, digest, copy.id, now, BackupCodec.templateDigest(copy))
                    }
                }
            }
        }

        // ---- Lists: decide identity/copy targets before building any object. ----
        val actions = LinkedHashMap<String, ListAction>()
        importedData.lists.forEach { list ->
            val existing = current.lists.firstOrNull { it.id == list.id }
            val digest = BackupCodec.listDigest(list)
            when {
                existing == null -> actions[list.id] = ListAction.Add(list.id, copy = false)
                BackupCodec.listDigest(existing) == digest -> {
                    actions[list.id] = ListAction.Keep(existing.id)
                    duplicates++
                }
                else -> {
                    val reusable = reusableId(existingMap, sourceId, MergeMapEntry.KIND_LIST, list.id, digest) { localId ->
                        current.lists.firstOrNull { it.id == localId }?.let(BackupCodec::listDigest)
                    }
                    if (reusable != null) {
                        actions[list.id] = ListAction.Keep(reusable)
                        duplicates++
                    } else {
                        if (existingMap.any { it.sourceId == sourceId && it.kind == MergeMapEntry.KIND_LIST && it.sourceEntityId == list.id }) {
                            editedCopyDetected = true
                        }
                        actions[list.id] = ListAction.Add(newContentId(), copy = true)
                    }
                }
            }
        }
        // A copied group must carry its imported children with it, even when a child happens to
        // match the current list content. Otherwise the new group would appear empty.
        val copiedGroupIds = actions
            .filterValues { it is ListAction.Add && it.copy }
            .keys
            .filter { id -> importedData.lists.firstOrNull { it.id == id }?.isGroup == true }
            .toSet()
        importedData.lists.forEach { list ->
            if (list.parentGroupId in copiedGroupIds && actions[list.id] is ListAction.Keep) {
                actions[list.id] = ListAction.Add(newContentId(), copy = true)
            }
        }

        val listIdMap = actions.mapValues { (_, action) ->
            when (action) {
                is ListAction.Keep -> action.localId
                is ListAction.Add -> action.localId
            }
        }

        var newLists = 0
        val usedReminderIds = resultLists.flatMapTo(HashSet()) { list ->
            list.reminders.map { it.id }
        }
        val orderedForAdd = importedData.lists.filter { it.parentGroupId == null } +
            importedData.lists.filter { it.parentGroupId != null }
        orderedForAdd.forEach { list ->
            val action = actions.getValue(list.id)
            if (action !is ListAction.Add) return@forEach
            val targetId = action.localId
            val target = if (action.copy) {
                conflicts++
                copyList(list, targetId, listIdMap, templateIdMap)
            } else {
                list.copy(
                    reminders = deduplicateReminderIds(list.reminders, usedReminderIds),
                    parentGroupId = list.parentGroupId?.let { listIdMap[it] ?: it },
                    templateId = list.templateId?.let { templateIdMap[it] ?: it },
                    smartFilters = list.smartFilters?.copy(
                        selectedListIds = list.smartFilters.selectedListIds.map { listIdMap[it] ?: it },
                    ),
                )
            }
            target.reminders.forEach { usedReminderIds.add(it.id) }
            insertAfterGroup(resultLists, target)
            newLists++
            newReminders += target.reminders.size
            if (action.copy) {
                newEntries += entry(sourceId, MergeMapEntry.KIND_LIST, list.id, BackupCodec.listDigest(list), targetId, now, BackupCodec.listDigest(target))
            }
        }

        // ---- Recently Deleted: an active task always wins; keep the deletion as a copy. ----
        var newDeleted = 0
        val expired = importedData.recentlyDeleted.count {
            now - it.deletedAt >= RecentlyDeletedStore.RETENTION_MILLIS
        }
        if (expired > 0) warnings += ImportWarning.ExpiredDeleted
        importedData.recentlyDeleted.filter { now - it.deletedAt < RecentlyDeletedStore.RETENTION_MILLIS }
            .forEach { item ->
                val originalListId = item.originalListId?.let { listIdMap[it] ?: it }
                val active = resultLists.asSequence()
                    .flatMap { list -> list.reminders.asSequence().map { list to it } }
                    .firstOrNull { (_, reminder) -> reminder.id == item.reminder.id }
                val existingDeleted = resultDeleted.firstOrNull { it.reminder.id == item.reminder.id }
                val digest = BackupCodec.deletedDigest(item)
                when {
                    active != null -> {
                        if (BackupCodec.reminderDigest(active.second) == BackupCodec.reminderDigest(item.reminder)) {
                            duplicates++
                        } else {
                            val reusable = reusableId(existingMap, sourceId, MergeMapEntry.KIND_DELETED, item.reminder.id, digest) { localId ->
                                current.recentlyDeleted.firstOrNull { it.reminder.id == localId }?.let(BackupCodec::deletedDigest)
                            }
                            if (reusable != null) {
                                duplicates++
                            } else {
                                if (existingMap.any { it.sourceId == sourceId && it.kind == MergeMapEntry.KIND_DELETED && it.sourceEntityId == item.reminder.id }) {
                                    editedCopyDetected = true
                                }
                                val copy = copyDeleted(item, originalListId)
                                resultDeleted.add(copy)
                                newDeleted++
                                conflicts++
                                newEntries += entry(sourceId, MergeMapEntry.KIND_DELETED, item.reminder.id, digest, copy.reminder.id, now, BackupCodec.deletedDigest(copy))
                            }
                        }
                    }
                    existingDeleted == null -> {
                        resultDeleted.add(item.copy(originalListId = originalListId))
                        newDeleted++
                    }
                    BackupCodec.deletedDigest(existingDeleted) == digest -> duplicates++
                    else -> {
                        val reusable = reusableId(existingMap, sourceId, MergeMapEntry.KIND_DELETED, item.reminder.id, digest) { localId ->
                            current.recentlyDeleted.firstOrNull { it.reminder.id == localId }?.let(BackupCodec::deletedDigest)
                        }
                        if (reusable != null) {
                            duplicates++
                        } else {
                            if (existingMap.any { it.sourceId == sourceId && it.kind == MergeMapEntry.KIND_DELETED && it.sourceEntityId == item.reminder.id }) {
                                editedCopyDetected = true
                            }
                            val copy = copyDeleted(item, originalListId)
                            resultDeleted.add(copy)
                            newDeleted++
                            conflicts++
                            newEntries += entry(sourceId, MergeMapEntry.KIND_DELETED, item.reminder.id, digest, copy.reminder.id, now, BackupCodec.deletedDigest(copy))
                        }
                    }
                }
            }

        // ---- Pinned order: keep current order, append valid mapped additions. ----
        val pinned = current.pinnedListIds.toMutableList()
        importedData.pinnedListIds.forEach { id ->
            val mapped = listIdMap[id] ?: id
            if (mapped !in pinned && resultLists.any { it.id == mapped && !it.isGroup }) pinned.add(mapped)
        }

        // ---- Smart List visibility: current global settings win. ----
        val smartPrefs = current.smartListPreferences.toMutableList()
        importedData.smartListPreferences.forEach { pref ->
            if (pref.id.startsWith("pinned:")) {
                val mapped = listIdMap[pref.id.removePrefix("pinned:")] ?: return@forEach
                val newId = "pinned:$mapped"
                if (resultLists.none { it.id == mapped && !it.isGroup }) return@forEach
                if (smartPrefs.none { it.id == newId }) {
                    smartPrefs.add(SmartListPreference(newId, pref.isVisible))
                }
            } else {
                val currentPref = smartPrefs.firstOrNull { it.id == pref.id }
                if (currentPref != null && currentPref.isVisible != pref.isVisible) {
                    settingConflicts++
                    warnings += ImportWarning.SettingConflicts
                }
            }
        }
        pinned.forEach { id ->
            if (smartPrefs.none { it.id == "pinned:$id" }) {
                smartPrefs.add(SmartListPreference("pinned:$id", true))
            }
        }

        // ---- Today order: current global setting wins. ----
        val resolvedTodayOrder = if (current.todaySectionOrder.size == 3) {
            current.todaySectionOrder
        } else {
            importedData.todaySectionOrder
        }
        if (current.todaySectionOrder.size == 3 &&
            current.todaySectionOrder != importedData.todaySectionOrder
        ) {
            settingConflicts++
            warnings += ImportWarning.SettingConflicts
        }

        // ---- Tags: union, current order first. ----
        val tags = (current.tagCatalog + importedData.tagCatalog).distinct()

        // ---- Grocery preferences: same key keeps the current value. ----
        val grocery = LinkedHashMap<Pair<String, String>, GroceryPreference>()
        current.groceryPreferences.forEach { grocery[it.listId to it.normalizedItem] = it }
        importedData.groceryPreferences.forEach { pref ->
            val listId = listIdMap[pref.listId] ?: pref.listId
            val key = listId to pref.normalizedItem
            val existing = grocery[key]
            if (existing == null) {
                grocery[key] = pref.copy(listId = listId)
            } else if (existing.category != pref.category) {
                settingConflicts++
                warnings += ImportWarning.SettingConflicts
            }
        }

        if (editedCopyDetected) warnings += ImportWarning.EditedCopies

        return Plan(
            snapshot = AppSnapshot(
                lists = resultLists,
                pinnedListIds = pinned,
                smartListPreferences = smartPrefs,
                templates = resultTemplates,
                recentlyDeleted = resultDeleted,
                tagCatalog = tags,
                todaySectionOrder = resolvedTodayOrder,
                groceryPreferences = grocery.values.toList(),
                preferences = PreferencesBackup.mergeKeepCurrent(current.preferences, importedData.preferences),
            ),
            counts = ImportCounts(
                newLists = newLists,
                newReminders = newReminders,
                newTemplates = newTemplates,
                newDeleted = newDeleted,
                duplicatesSkipped = duplicates,
                conflictCopies = conflicts,
                settingConflicts = settingConflicts,
                expiredDeleted = expired,
            ),
            entries = newEntries,
            warnings = warnings.toList(),
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Copy helpers
    // ---------------------------------------------------------------------------------------------

    private fun copyList(
        list: UserList,
        newId: String,
        listIdMap: Map<String, String>,
        templateIdMap: Map<String, String>,
    ): UserList {
        val sectionMap = list.sections.associate { it.id to newContentId() }
        val sections = list.sections.map { it.copy(id = sectionMap.getValue(it.id)) }
        val reminders = list.reminders.map { copyReminder(it, sectionMap) }
        return list.copy(
            id = newId,
            reminders = reminders,
            count = reminders.count { !it.completed },
            sections = sections,
            parentGroupId = list.parentGroupId?.let { listIdMap[it] ?: it },
            templateId = list.templateId?.let { templateIdMap[it] ?: it },
            smartFilters = list.smartFilters?.copy(
                selectedListIds = list.smartFilters.selectedListIds.map { listIdMap[it] ?: it },
            ),
        )
    }

    private fun copyTemplate(template: ListTemplate): ListTemplate {
        val sectionMap = template.sections.associate { it.id to newContentId() }
        return template.copy(
            id = newContentId(),
            reminders = template.reminders.map { copyReminder(it, sectionMap) },
            sections = template.sections.map { it.copy(id = sectionMap.getValue(it.id)) },
        )
    }

    private fun copyReminder(reminder: ListReminder, sectionMap: Map<String, String>): ListReminder =
        reminder.copy(
            id = newContentId(),
            sectionId = reminder.sectionId?.let { sectionMap[it] },
            subtasks = reminder.subtasks.map { child ->
                child.copy(
                    id = newContentId(),
                    details = child.details?.let { detail ->
                        detail.copy(
                            id = newContentId(),
                            sectionId = detail.sectionId?.let { sectionMap[it] },
                            subtasks = emptyList(),
                        )
                    },
                )
            },
        )

    private fun deduplicateReminderIds(
        reminders: List<ListReminder>,
        usedReminderIds: MutableSet<String>,
    ): List<ListReminder> = reminders.map { reminder ->
        if (usedReminderIds.add(reminder.id)) {
            reminder
        } else {
            val newId = newContentId()
            usedReminderIds.add(newId)
            reminder.copy(id = newId)
        }
    }

    private fun copyDeleted(item: DeletedReminder, originalListId: String?): DeletedReminder =
        item.copy(
            reminder = copyReminder(item.reminder, emptyMap()),
            originalListId = originalListId,
        )

    private fun insertAfterGroup(lists: MutableList<UserList>, list: UserList) {
        val parentId = list.parentGroupId
        if (parentId == null) {
            lists.add(list)
            return
        }
        val lastChild = lists.indexOfLast { it.parentGroupId == parentId }
        if (lastChild >= 0) {
            lists.add(lastChild + 1, list)
            return
        }
        val groupIndex = lists.indexOfFirst { it.id == parentId }
        if (groupIndex >= 0) lists.add(groupIndex + 1, list) else lists.add(list)
    }

    private fun reusableId(
        entries: List<MergeMapEntry>,
        sourceId: String,
        kind: String,
        sourceEntityId: String,
        digest: String,
        digestOfLocal: (String) -> String?,
    ): String? = entries
        .filter { it.sourceId == sourceId && it.kind == kind && it.sourceEntityId == sourceEntityId && it.digest == digest }
        .lastOrNull { it.localDigest.isNotBlank() && digestOfLocal(it.localId) == it.localDigest }
        ?.localId

    private fun entry(
        sourceId: String,
        kind: String,
        sourceEntityId: String,
        digest: String,
        localId: String,
        now: Long,
        localDigest: String,
    ): MergeMapEntry = MergeMapEntry(
        id = newContentId(),
        sourceId = sourceId,
        kind = kind,
        sourceEntityId = sourceEntityId,
        digest = digest,
        localId = localId,
        localDigest = localDigest,
        createdAt = now,
    )
}
