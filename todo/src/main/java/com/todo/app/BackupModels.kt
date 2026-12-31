package com.todo.app

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Serializes every store mutation that participates in a backup restore. Import holds this lock
 * for the whole write phase so a concurrent UI edit cannot interleave with the restored payload.
 */
internal object TodoPersistenceLock

/** Bumped after an import so locally cached preference readers rebuild from disk. */
internal val LocalTodoDataRevision = staticCompositionLocalOf { 0 }

internal const val BACKUP_FORMAT = "todo-backup"
internal const val BACKUP_FORMAT_VERSION = 1

internal const val BACKUP_MAX_BYTES = 10 * 1024 * 1024
internal const val BACKUP_MAX_LISTS = 500
internal const val BACKUP_MAX_REMINDERS = 20_000
internal const val BACKUP_MAX_SUBTASKS = 200
internal const val BACKUP_MAX_TEMPLATES = 500
internal const val BACKUP_MAX_DELETED = 5_000
internal const val BACKUP_MAX_TAGS = 2_000
internal const val BACKUP_MAX_GROCERY_PREFERENCES = 20_000
internal const val BACKUP_MAX_PREF_GROUPS = 32
internal const val BACKUP_MAX_PREF_ENTRIES = 2_000
internal const val BACKUP_MAX_PREF_VALUE = 2_000_000
internal const val BACKUP_MAX_NESTING = 6
internal const val BACKUP_MAX_TEXT = 20_000
internal const val BACKUP_MAX_TITLE = 2_000
internal const val BACKUP_MAX_URL = 8_192

internal data class GroceryPreference(
    val listId: String,
    val normalizedItem: String,
    val category: GroceryCategory,
)

/** In-memory representation of every user-owned entity a backup contains. */
internal data class AppSnapshot(
    val lists: List<UserList> = emptyList(),
    val pinnedListIds: List<String> = emptyList(),
    val smartListPreferences: List<SmartListPreference> = emptyList(),
    val templates: List<ListTemplate> = emptyList(),
    val recentlyDeleted: List<DeletedReminder> = emptyList(),
    val tagCatalog: List<String> = emptyList(),
    val todaySectionOrder: List<String> = emptyList(),
    val groceryPreferences: List<GroceryPreference> = emptyList(),
    val preferences: List<PrefsGroup> = emptyList(),
) {
    val reminderCount: Int
        get() = lists.sumOf { list -> list.reminders.size }
}

internal data class TodoBackup(
    val sourceId: String,
    val exportedAt: String,
    val data: AppSnapshot,
    /** Number of duplicate reminder/subtask identifiers repaired while reading. */
    val repairedIds: Int = 0,
    val includesPreferences: Boolean = true,
    /** False when decoded from a legacy payload written before webLinks existed. */
    val includesWebLinks: Boolean = true,
    val mediaIncluded: Boolean = false,
)

internal enum class ImportMode { Replace, Merge }

internal data class ImportCounts(
    val newLists: Int = 0,
    val newReminders: Int = 0,
    val newTemplates: Int = 0,
    val newDeleted: Int = 0,
    val duplicatesSkipped: Int = 0,
    val conflictCopies: Int = 0,
    val settingConflicts: Int = 0,
    val expiredDeleted: Int = 0,
)

/**
 * A fully computed import. Preview shows [counts]; applying only persists [result] so the file
 * cannot change between confirmation and the write phase.
 */
internal enum class ImportWarning {
    SettingConflicts,
    ExpiredDeleted,
    EditedCopies,
    DuplicateIdsRepaired,
}

internal data class ImportPreview(
    val backup: TodoBackup,
    val mode: ImportMode,
    val result: AppSnapshot,
    val counts: ImportCounts,
    val newMappingEntries: List<MergeMapEntry> = emptyList(),
    val warnings: List<ImportWarning> = emptyList(),
)

internal data class ImportOutcome(
    val snapshot: AppSnapshot,
    val counts: ImportCounts,
    val warnings: List<ImportWarning> = emptyList(),
)

internal data class ExportSummary(
    val bytes: Int,
    val lists: Int,
    val reminders: Int,
)

/**
 * Persistent record used by merge to recognise an entity that already produced a local copy.
 * [digest] is the content digest at creation time; if the copy no longer matches it, the user
 * edited it and a later import must create a new copy instead of overwriting.
 */
internal data class MergeMapEntry(
    val id: String,
    val sourceId: String,
    val kind: String,
    val sourceEntityId: String,
    val digest: String,
    val localId: String,
    val localDigest: String,
    val createdAt: Long,
) {
    companion object {
        const val KIND_LIST = "list"
        const val KIND_TEMPLATE = "template"
        const val KIND_DELETED = "deleted"
    }
}

/** User-facing category of a backup failure; the technical detail stays in [BackupException.message]. */
internal enum class BackupError(val messageRes: Int) {
    InvalidFormat(R.string.backup_error_invalid_format),
    UnsupportedVersion(R.string.backup_error_unsupported_version),
    LimitExceeded(R.string.backup_error_limit_exceeded),
    TooLarge(R.string.backup_error_too_large),
    CannotOpenForWriting(R.string.backup_error_cannot_open_for_writing),
    CannotOpen(R.string.backup_error_cannot_open),
    EmptyFile(R.string.backup_error_empty_file),
    CloudSaveRestored(R.string.backup_error_cloud_save_restored),
    CloudSavePending(R.string.backup_error_cloud_save_pending),
    ImportRestored(R.string.backup_error_import_restored),
    ImportPending(R.string.backup_error_import_pending),
    SaveFailed(R.string.backup_error_save_failed),
}

/** [message] carries the technical detail for logs and tests; show [userMessage] in the UI. */
internal class BackupException(val kind: BackupError, detail: String? = null) : Exception(detail ?: kind.name) {
    val userMessage: String
        get() = runCatching { SharedText.string(kind.messageRes) }.getOrElse { message.orEmpty() }
}

/** Text to show the user for [this] failure, or null when there is nothing meaningful to show. */
internal fun Throwable.userFacingMessage(): String? =
    if (this is BackupException) userMessage else message?.takeIf { it.isNotBlank() }
