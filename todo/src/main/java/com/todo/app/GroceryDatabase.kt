package com.todo.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

internal data class GroceryLexiconRecord(
    val normalizedName: String,
    val originalName: String,
    val category: GroceryCategory,
    val originalLabel: String,
    val source: String,
    val matchType: String,
    val confidence: Double,
    val language: String,
)

internal interface GroceryLexiconRepository {
    fun lookupExact(normalizedName: String): GroceryLexiconRecord?
    fun allPhraseEntries(): List<GroceryLexiconRecord>
    fun getUserPreference(listId: String, normalizedItem: String): GroceryCategory?
    fun saveUserPreference(listId: String, normalizedItem: String, category: GroceryCategory)
    fun clearUserPreference(listId: String, normalizedItem: String)

    /** Full snapshot used by the manual JSON backup. Includes preferences for deleted lists. */
    fun allUserPreferences(): List<GroceryPreference>

    /** Atomically replaces every user preference; used by import restore/replace. */
    fun replaceAllUserPreferences(items: List<GroceryPreference>)
}

/**
 * Pure JVM in-memory implementation used for deterministic unit tests and fast lookups.
 */
internal class InMemoryGroceryLexiconRepository(
    seedEntries: List<GrocerySeedEntry> = CleanRoomGroceryLexicon.entries,
) : GroceryLexiconRepository {
    private val records: List<GroceryLexiconRecord> = seedEntries.map {
        GroceryLexiconRecord(
            normalizedName = it.normalizedName,
            originalName = it.originalName,
            category = it.category,
            originalLabel = it.originalLabel,
            source = "clean_room_${it.language}",
            matchType = it.matchType,
            confidence = it.confidence,
            language = it.language,
        )
    }
    private val exactMap: Map<String, GroceryLexiconRecord> = records.associateBy { it.normalizedName }
    private val phraseList: List<GroceryLexiconRecord> = records.sortedByDescending { it.normalizedName.length }
    private val userPrefs = mutableMapOf<Pair<String, String>, GroceryCategory>()

    override fun lookupExact(normalizedName: String): GroceryLexiconRecord? = exactMap[normalizedName]

    override fun allPhraseEntries(): List<GroceryLexiconRecord> = phraseList

    override fun getUserPreference(listId: String, normalizedItem: String): GroceryCategory? =
        userPrefs[listId to normalizedItem]

    override fun saveUserPreference(listId: String, normalizedItem: String, category: GroceryCategory) {
        if (normalizedItem.isBlank()) return
        userPrefs[listId to normalizedItem] = category
    }

    override fun clearUserPreference(listId: String, normalizedItem: String) {
        userPrefs.remove(listId to normalizedItem)
    }

    override fun allUserPreferences(): List<GroceryPreference> =
        userPrefs.map { (key, category) ->
            GroceryPreference(listId = key.first, normalizedItem = key.second, category = category)
        }

    override fun replaceAllUserPreferences(items: List<GroceryPreference>) {
        userPrefs.clear()
        items.forEach { if (it.listId.isNotBlank() && it.normalizedItem.isNotBlank()) {
            userPrefs[it.listId to it.normalizedItem] = it.category
        } }
    }
}

private class GroceryDbHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION,
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_LEXICON (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                normalized_name TEXT NOT NULL,
                original_name TEXT NOT NULL,
                category_id TEXT NOT NULL,
                original_label TEXT NOT NULL,
                source TEXT NOT NULL,
                match_type TEXT NOT NULL,
                confidence REAL NOT NULL,
                language TEXT NOT NULL,
                UNIQUE(normalized_name, language, category_id)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_lexicon_norm ON $TABLE_LEXICON(normalized_name)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_USER_PREFS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                list_id TEXT NOT NULL,
                normalized_item TEXT NOT NULL,
                category_id TEXT NOT NULL,
                updated_at INTEGER NOT NULL,
                UNIQUE(list_id, normalized_item)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_user_prefs_lookup ON $TABLE_USER_PREFS(list_id, normalized_item)")

        seedLexicon(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < DATABASE_VERSION) {
            db.execSQL("DROP TABLE IF EXISTS $TABLE_LEXICON")
            onCreate(db)
        }
    }

    private fun seedLexicon(db: SQLiteDatabase) {
        db.beginTransaction()
        try {
            val stmt = db.compileStatement(
                """
                INSERT OR IGNORE INTO $TABLE_LEXICON
                (normalized_name, original_name, category_id, original_label, source, match_type, confidence, language)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
            )
            for (entry in CleanRoomGroceryLexicon.entries) {
                stmt.clearBindings()
                stmt.bindString(1, entry.normalizedName)
                stmt.bindString(2, entry.originalName)
                stmt.bindString(3, entry.category.id)
                stmt.bindString(4, entry.originalLabel)
                stmt.bindString(5, "clean_room_${entry.language}")
                stmt.bindString(6, entry.matchType)
                stmt.bindDouble(7, entry.confidence)
                stmt.bindString(8, entry.language)
                stmt.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        const val DATABASE_NAME = "groceries_categorizer.db"
        const val DATABASE_VERSION = 3
        const val TABLE_LEXICON = "grocery_lexicon"
        const val TABLE_USER_PREFS = "user_category_preferences"
    }
}

/**
 * SQLite-backed repository for the public clean-room grocery lexicon and per-list
 * user manual classification preferences.
 */
internal class SqliteGroceryLexiconRepository(context: Context) : GroceryLexiconRepository {
    private val dbHelper = GroceryDbHelper(context)

    @Volatile
    private var cachedPhrases: List<GroceryLexiconRecord>? = null

    override fun lookupExact(normalizedName: String): GroceryLexiconRecord? {
        if (normalizedName.isBlank()) return null
        val db = dbHelper.readableDatabase
        db.rawQuery(
            """
            SELECT normalized_name, original_name, category_id, original_label, source, match_type, confidence, language
            FROM ${GroceryDbHelper.TABLE_LEXICON}
            WHERE normalized_name = ?
            ORDER BY confidence DESC
            LIMIT 1
            """.trimIndent(),
            arrayOf(normalizedName),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return GroceryLexiconRecord(
                normalizedName = cursor.getString(0),
                originalName = cursor.getString(1),
                category = GroceryCategory.fromId(cursor.getString(2)),
                originalLabel = cursor.getString(3),
                source = cursor.getString(4),
                matchType = cursor.getString(5),
                confidence = cursor.getDouble(6),
                language = cursor.getString(7),
            )
        }
    }

    override fun allPhraseEntries(): List<GroceryLexiconRecord> {
        cachedPhrases?.let { return it }
        val db = dbHelper.readableDatabase
        val list = buildList {
            db.rawQuery(
                """
                SELECT normalized_name, original_name, category_id, original_label, source, match_type, confidence, language
                FROM ${GroceryDbHelper.TABLE_LEXICON}
                ORDER BY LENGTH(normalized_name) DESC
                """.trimIndent(),
                null,
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    add(
                        GroceryLexiconRecord(
                            normalizedName = cursor.getString(0),
                            originalName = cursor.getString(1),
                            category = GroceryCategory.fromId(cursor.getString(2)),
                            originalLabel = cursor.getString(3),
                            source = cursor.getString(4),
                            matchType = cursor.getString(5),
                            confidence = cursor.getDouble(6),
                            language = cursor.getString(7),
                        ),
                    )
                }
            }
        }
        cachedPhrases = list
        return list
    }

    override fun getUserPreference(listId: String, normalizedItem: String): GroceryCategory? {
        if (listId.isBlank() || normalizedItem.isBlank()) return null
        val db = dbHelper.readableDatabase
        db.rawQuery(
            """
            SELECT category_id FROM ${GroceryDbHelper.TABLE_USER_PREFS}
            WHERE list_id = ? AND normalized_item = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(listId, normalizedItem),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return GroceryCategory.fromId(cursor.getString(0))
        }
    }

    override fun saveUserPreference(listId: String, normalizedItem: String, category: GroceryCategory) {
        if (listId.isBlank() || normalizedItem.isBlank()) return
        synchronized(TodoPersistenceLock) {
            val db = dbHelper.writableDatabase
            val values = ContentValues().apply {
                put("list_id", listId)
                put("normalized_item", normalizedItem)
                put("category_id", category.id)
                put("updated_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict(
                GroceryDbHelper.TABLE_USER_PREFS,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE,
            )
        }
    }

    override fun clearUserPreference(listId: String, normalizedItem: String) {
        if (listId.isBlank() || normalizedItem.isBlank()) return
        synchronized(TodoPersistenceLock) {
            val db = dbHelper.writableDatabase
            db.delete(
                GroceryDbHelper.TABLE_USER_PREFS,
                "list_id = ? AND normalized_item = ?",
                arrayOf(listId, normalizedItem),
            )
        }
    }

    override fun allUserPreferences(): List<GroceryPreference> {
        val db = dbHelper.readableDatabase
        return buildList {
            db.rawQuery(
                "SELECT list_id, normalized_item, category_id FROM ${GroceryDbHelper.TABLE_USER_PREFS}",
                null,
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    add(
                        GroceryPreference(
                            listId = cursor.getString(0),
                            normalizedItem = cursor.getString(1),
                            category = GroceryCategory.fromId(cursor.getString(2)),
                        ),
                    )
                }
            }
        }
    }

    override fun replaceAllUserPreferences(items: List<GroceryPreference>) {
        synchronized(TodoPersistenceLock) {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                db.delete(GroceryDbHelper.TABLE_USER_PREFS, null, null)
                val stmt = db.compileStatement(
                    """
                    INSERT OR REPLACE INTO ${GroceryDbHelper.TABLE_USER_PREFS}
                    (list_id, normalized_item, category_id, updated_at)
                    VALUES (?, ?, ?, ?)
                    """.trimIndent(),
                )
                for (item in items) {
                    if (item.listId.isBlank() || item.normalizedItem.isBlank()) continue
                    stmt.clearBindings()
                    stmt.bindString(1, item.listId)
                    stmt.bindString(2, item.normalizedItem)
                    stmt.bindString(3, item.category.id)
                    stmt.bindLong(4, System.currentTimeMillis())
                    stmt.executeInsert()
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    companion object {
        @Volatile
        private var instance: SqliteGroceryLexiconRepository? = null

        fun getInstance(context: Context): SqliteGroceryLexiconRepository =
            instance ?: synchronized(this) {
                instance ?: SqliteGroceryLexiconRepository(context).also { instance = it }
            }
    }
}
