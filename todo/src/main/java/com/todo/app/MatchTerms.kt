package com.todo.app

import org.json.JSONArray
import org.json.JSONObject

internal object MatchTerms {
    private const val RESOURCE_NAME = "match_terms.json"

    private val root: JSONObject by lazy {
        val stream = MatchTerms::class.java.classLoader?.getResourceAsStream(RESOURCE_NAME)
            ?: error("$RESOURCE_NAME is missing from the app resources")
        JSONObject(stream.bufferedReader(Charsets.UTF_8).use { it.readText() })
    }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else List(length()) { getString(it) }

    private fun stringList(key: String): List<String> = root.optJSONArray(key).strings()

    private fun listMap(key: String): Map<String, List<String>> {
        val obj = root.optJSONObject(key) ?: return emptyMap()
        return buildMap { for (k in obj.keys()) put(k, obj.optJSONArray(k).strings()) }
    }

    /** Chinese name endings that pick a grocery category, in matching order. */
    val groceryChineseSuffixRules: List<Pair<GroceryCategory, List<String>>> by lazy {
        val array = root.getJSONArray("groceryChineseSuffixes")
        List(array.length()) { array.getJSONObject(it) }.mapNotNull { rule ->
            val category = GroceryCategory.entries.firstOrNull { it.id == rule.getString("category") } ?: return@mapNotNull null
            category to rule.optJSONArray("suffixes").strings()
        }
    }

    val groceryFrozenCJK: List<String> by lazy { stringList("groceryFrozenCJK") }
    val groceryCannedCJK: List<String> by lazy { stringList("groceryCannedCJK") }
    val groceryStripCJK: List<String> by lazy { stringList("groceryStripCJK") }
    val groceryQuantityNumerals: String by lazy { root.getString("groceryQuantityNumerals") }
    val groceryQuantityWords: List<String> by lazy { stringList("groceryQuantityWords") }
    val groceryQuantityChars: String by lazy { root.getString("groceryQuantityChars") }

    /** Category titles older versions saved as section names, by category id. */
    val groceryCategoryLegacyTitles: Map<String, List<String>> by lazy { listMap("groceryCategoryLegacyTitles") }

    private val legacyDefaultNamesMap by lazy { listMap("legacyDefaultNames") }
    fun legacyDefaultNames(key: String): List<String> = legacyDefaultNamesMap[key].orEmpty()

    private val locationPresetAliasesMap by lazy { listMap("locationPresetAliases") }
    fun locationPresetAliases(key: String): List<String> = locationPresetAliasesMap[key].orEmpty()

}
