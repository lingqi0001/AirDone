package com.todo.app

import org.json.JSONObject

internal data class BilingualGroceryPair(
    val en: String,
    val zh: String,
    val category: GroceryCategory,
    val originalLabel: String,
)

/**
 * 1040 1-to-1 aligned English/Chinese grocery pairs (clean-room authored).
 *
 * The word list lives in `src/main/resources/grocery_lexicon.json`. iOS ships the identical file
 * as `TodoReminders/Models/GroceryLexicon.json`: edit the JSON (and copy it to the other app) to
 * add or change words; no code change is needed.
 */
internal object CleanRoomGroceryLexiconData {
    private const val RESOURCE_NAME = "grocery_lexicon.json"

    private val root: JSONObject by lazy {
        val stream = CleanRoomGroceryLexiconData::class.java.classLoader?.getResourceAsStream(RESOURCE_NAME)
            ?: error("$RESOURCE_NAME is missing from the app resources")
        JSONObject(stream.bufferedReader(Charsets.UTF_8).use { it.readText() })
    }

    val pairs: List<BilingualGroceryPair> by lazy {
        val array = root.getJSONArray("pairs")
        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            BilingualGroceryPair(
                en = item.getString("en"),
                zh = item.getString("zh"),
                category = GroceryCategory.fromId(item.getString("category")),
                originalLabel = item.getString("label"),
            )
        }
    }

    /** Extra Chinese words that translate to an English entry but are not their own pair. */
    val chineseAliases: Map<String, String> by lazy {
        val aliases = root.getJSONObject("chineseAliases")
        buildMap {
            for (key in aliases.keys()) put(key, aliases.getString(key))
        }
    }
}
