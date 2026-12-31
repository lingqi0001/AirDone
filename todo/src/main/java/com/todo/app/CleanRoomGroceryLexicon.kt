package com.todo.app

/**
 * Clean-room, originally authored grocery lexicon and Chinese-to-English translation dictionary
 * for offline Groceries categorization. Contains no AGPL-3.0 or Gemma-derived dataset files.
 */
internal data class GrocerySeedEntry(
    val normalizedName: String,
    val originalName: String,
    val category: GroceryCategory,
    val originalLabel: String,
    val language: String,
    val matchType: String = "exact",
    val confidence: Double = 1.0,
)

internal object CleanRoomGroceryLexicon {

    val zhToEnDictionary: Map<String, String> = buildMap {
        for (pair in CleanRoomGroceryLexiconData.pairs) {
            put(pair.zh, pair.en)
        }
        // Regional synonyms (e.g. 番茄/西红柿, 猪五花/五花肉) live in grocery_lexicon.json.
        putAll(CleanRoomGroceryLexiconData.chineseAliases)
    }

    val entries: List<GrocerySeedEntry> = buildList(CleanRoomGroceryLexiconData.pairs.size * 2) {
        for (pair in CleanRoomGroceryLexiconData.pairs) {
            val enMatchType = if (' ' in pair.en) "phrase" else "exact"
            add(
                GrocerySeedEntry(
                    normalizedName = pair.en,
                    originalName = pair.en,
                    category = pair.category,
                    originalLabel = pair.originalLabel,
                    language = "en",
                    matchType = enMatchType,
                    confidence = 1.0,
                ),
            )
            add(
                GrocerySeedEntry(
                    normalizedName = pair.zh,
                    originalName = pair.zh,
                    category = pair.category,
                    originalLabel = pair.originalLabel,
                    language = "zh",
                    matchType = "exact",
                    confidence = 1.0,
                ),
            )
        }
    }
}
