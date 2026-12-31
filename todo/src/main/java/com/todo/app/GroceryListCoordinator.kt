package com.todo.app

internal data class GroceryMoveSuggestion(
    val reminderId: String,
    val reminderTitle: String,
    val targetCategory: GroceryCategory,
)

internal data class GrocerySubmissionOutcome(
    val updatedList: UserList,
    val savedReminder: ListReminder,
    val moveSuggestion: GroceryMoveSuggestion? = null,
)

/**
 * Coordinates Groceries list mutations across Scenario A (bottom auto-categorize),
 * Scenario B (in-section add with optional move suggestion), Scenario C (manual move
 * preference learning), and reminder title edits, keeping sections and reminders
 * consistent without duplicate sections.
 */
internal class GroceryListCoordinator(
    private val repository: GroceryLexiconRepository,
) {
    private val categorizer = GroceryCategorizer(repository)

    /**
     * Handles adding a new reminder to a list.
     * - If [UserList.listType] != [UserListType.Groceries], appends normally.
     * - Scenario A ([explicitSectionId] == null): categorizes and inserts into matching section (creating it if needed).
     * - Scenario B ([explicitSectionId] != null): keeps in [explicitSectionId] and emits a [GroceryMoveSuggestion]
     *   if a distinct, confident category is detected.
     */
    fun addReminder(
        list: UserList,
        reminder: ListReminder,
        explicitSectionId: String?,
        isZh: Boolean,
    ): GrocerySubmissionOutcome {
        if (list.listType != UserListType.Groceries) {
            val targetRem = if (reminder.sectionId == explicitSectionId) reminder else reminder.copy(sectionId = explicitSectionId)
            val updated = list.reminders + targetRem
            return GrocerySubmissionOutcome(
                updatedList = list.copy(reminders = updated, count = updated.count { !it.completed }),
                savedReminder = targetRem,
            )
        }

        // Scenario B: user explicitly added inside a specific section
        if (explicitSectionId != null) {
            val keptReminder = reminder.copy(sectionId = explicitSectionId, isManualCategory = true)
            val updatedReminders = list.reminders + keptReminder
            val updatedList = list.copy(
                reminders = updatedReminders,
                count = updatedReminders.count { !it.completed },
            )
            val currentSection = list.sections.firstOrNull { it.id == explicitSectionId }
            val currentCategory = GroceryCategory.fromSectionTitle(currentSection?.title)
            val suggested = categorizer.suggestCategory(reminder.title, listId = list.id)
            val suggestion = if (
                suggested.category != GroceryCategory.Other &&
                suggested.category != currentCategory
            ) {
                GroceryMoveSuggestion(
                    reminderId = keptReminder.id,
                    reminderTitle = keptReminder.title,
                    targetCategory = suggested.category,
                )
            } else null

            return GrocerySubmissionOutcome(
                updatedList = updatedList,
                savedReminder = keptReminder,
                moveSuggestion = suggestion,
            )
        }

        // Scenario A: bottom New Reminder (no explicit section) -> categorize on submit
        val result = categorizer.categorize(reminder.title, listId = list.id)
        val (sectionsAfterEnsure, targetSection) = ensureSectionForCategory(list.sections, result.category, isZh)
        val categorizedReminder = reminder.copy(sectionId = targetSection.id, isManualCategory = false)
        val updatedReminders = list.reminders + categorizedReminder
        return GrocerySubmissionOutcome(
            updatedList = list.copy(
                sections = sectionsAfterEnsure,
                reminders = updatedReminders,
                count = updatedReminders.count { !it.completed },
            ),
            savedReminder = categorizedReminder,
        )
    }

    /**
     * Accepts a Scenario B move suggestion, moving the reminder to the suggested category's section
     * (creating it if absent) without locking a permanent manual preference against it.
     */
    fun acceptMoveSuggestion(
        list: UserList,
        suggestion: GroceryMoveSuggestion,
        isZh: Boolean,
    ): UserList {
        val (sectionsAfterEnsure, targetSection) = ensureSectionForCategory(list.sections, suggestion.targetCategory, isZh)
        val updatedReminders = list.reminders.map {
            if (it.id == suggestion.reminderId) {
                it.copy(sectionId = targetSection.id, isManualCategory = false)
            } else it
        }
        return list.copy(
            sections = sectionsAfterEnsure,
            reminders = updatedReminders,
            count = updatedReminders.count { !it.completed },
        )
    }

    /**
     * Handles updating an existing reminder (e.g. inline title edit or sheet edit) in a Groceries list:
     * - If the user manually changed `sectionId`, records preference (Scenario C) and marks `isManualCategory = true`.
     * - If the title changed and `!isManualCategory`, re-categorizes to the new category's section.
     */
    fun updateReminder(
        list: UserList,
        oldReminder: ListReminder,
        newReminder: ListReminder,
        isZh: Boolean,
    ): UserList {
        if (list.listType != UserListType.Groceries) {
            val updated = list.reminders.map { if (it.id == newReminder.id) newReminder else it }
            return list.copy(reminders = updated, count = updated.count { !it.completed })
        }

        val sectionChanged = oldReminder.sectionId != newReminder.sectionId
        val titleChanged = oldReminder.title.trim() != newReminder.title.trim()

        if (sectionChanged) {
            recordManualSectionMove(list, newReminder.title, newReminder.sectionId)
            val manualRem = newReminder.copy(isManualCategory = true)
            val updated = list.reminders.map { if (it.id == manualRem.id) manualRem else it }
            return list.copy(reminders = updated, count = updated.count { !it.completed })
        }

        if (titleChanged && !oldReminder.isManualCategory) {
            val result = categorizer.categorize(newReminder.title, listId = list.id)
            val (sectionsAfterEnsure, targetSection) = ensureSectionForCategory(list.sections, result.category, isZh)
            val reCategorized = newReminder.copy(sectionId = targetSection.id)
            val updated = list.reminders.map { if (it.id == reCategorized.id) reCategorized else it }
            return list.copy(
                sections = sectionsAfterEnsure,
                reminders = updated,
                count = updated.count { !it.completed },
            )
        }

        val updated = list.reminders.map { if (it.id == newReminder.id) newReminder else it }
        return list.copy(reminders = updated, count = updated.count { !it.completed })
    }

    /**
     * Detects any manual section moves (drag-and-drop, context menu, bulk move) between [oldList]
     * and [newList] on a Groceries list, saves user preferences (Scenario C), and marks affected
     * reminders with `isManualCategory = true` so they never jump back.
     */
    fun reconcileManualMoves(oldList: UserList, newList: UserList): UserList {
        if (newList.listType != UserListType.Groceries) return newList
        val oldById = oldList.reminders.associateBy { it.id }
        var changed = false
        val reconciledReminders = newList.reminders.map { newRem ->
            val oldRem = oldById[newRem.id]
            if (oldRem != null && oldRem.sectionId != newRem.sectionId && oldRem.title.trim() == newRem.title.trim()) {
                recordManualSectionMove(newList, newRem.title, newRem.sectionId)
                if (!newRem.isManualCategory) {
                    changed = true
                    newRem.copy(isManualCategory = true)
                } else newRem
            } else {
                newRem
            }
        }
        return if (changed) newList.copy(reminders = reconciledReminders) else newList
    }

    private fun recordManualSectionMove(list: UserList, title: String, targetSectionId: String?) {
        val normalized = categorizer.normalizeForLookup(title)
        if (normalized.isBlank()) return
        val targetSection = list.sections.firstOrNull { it.id == targetSectionId }
        val category = GroceryCategory.fromSectionTitle(targetSection?.title) ?: GroceryCategory.Other
        repository.saveUserPreference(list.id, normalized, category)
    }

    fun ensureSectionForCategory(
        existingSections: List<ListSection>,
        category: GroceryCategory,
        isZh: Boolean,
    ): Pair<List<ListSection>, ListSection> {
        val existing = existingSections.firstOrNull {
            GroceryCategory.fromSectionTitle(it.title) == category
        }
        if (existing != null) return existingSections to existing

        val created = ListSection(title = category.displayName(isZh))
        return (existingSections + created) to created
    }
}
