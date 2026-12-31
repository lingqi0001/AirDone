package com.todo.app

import java.text.Normalizer

internal enum class PreservationState {
    None,
    Frozen,
    Canned,
}

internal enum class CategorizationSource {
    ExplicitSection,
    UserPreference,
    PreservationState,
    ExactLexicon,
    PhraseMatch,
    ChineseTranslation,
    RuleInference,
    FallbackOther,
}

internal data class CategorizationResult(
    val category: GroceryCategory,
    val source: CategorizationSource,
    val normalizedItem: String,
    val confidence: Double,
)

/**
 * Offline Groceries categorizer following the 7-tier priority pipeline:
 * 1. Explicit section
 * 2. User manual preference
 * 3. Frozen / Canned preservation state
 * 4. Exact lexicon match (English & Chinese direct)
 * 5. Normalized phrase match (word-boundary, longest-first)
 * 6. Local Chinese->English translation & reliable rule inference
 * 7. Other
 */
internal class GroceryCategorizer(
    private val repository: GroceryLexiconRepository,
) {
    fun normalizeForLookup(raw: String): String {
        if (raw.isBlank()) return ""
        var t = Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase().trim()
        t = PRICE_REGEX.replace(t, " ")
        t = LEAD_PUNCT_REGEX.replace(t, "")
        t = t.map { if (it in FRACTION_CHARS) ' ' else it }.joinToString("")
        t = NUMBER_REGEX.replace(t, " ")
        // Strip CJK quantity+measure prefixes/suffixes like "2瓶", "3盒", "500克", "一袋"
        t = CJK_MEASURE_REGEX.replace(t, " ")
        // Separate CJK and Latin boundaries so mixed strings like "冷冻chicken" tokenize cleanly
        t = CJK_LATIN_BOUNDARY.replace(t, "$1 $2")
        t = LATIN_CJK_BOUNDARY.replace(t, "$1 $2")

        val tokens = t.split(WHITESPACE_REGEX)
            .filter { it.isNotBlank() }
            .filterNot { it in STRIP_UNITS_AND_NOISE }

        val cleaned = tokens.joinToString(" ")
            .replace(PUNCT_EDGE_REGEX, "")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
        return singularizePhrase(cleaned)
    }

    fun detectPreservationState(raw: String): PreservationState {
        if (raw.isBlank()) return PreservationState.None
        if (FROZEN_CJK_TERMS.any { raw.contains(it) }) return PreservationState.Frozen
        if (CANNED_CJK_TERMS.any { raw.contains(it) }) return PreservationState.Canned

        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase()
        if (NON_FOOD_CAN_PHRASES.any { normalized.contains(it) }) return PreservationState.None
        val tokens = WORD_TOKEN_REGEX.findAll(normalized).map { it.value }.toSet()
        if (tokens.any { it in FROZEN_WORDS }) return PreservationState.Frozen
        if (tokens.any { it in CANNED_WORDS }) return PreservationState.Canned
        return PreservationState.None
    }

    fun categorize(
        rawTitle: String,
        listId: String? = null,
        explicitSectionCategory: GroceryCategory? = null,
    ): CategorizationResult {
        val normalized = normalizeForLookup(rawTitle)

        // 1. User explicitly specified section
        if (explicitSectionCategory != null) {
            return CategorizationResult(
                category = explicitSectionCategory,
                source = CategorizationSource.ExplicitSection,
                normalizedItem = normalized,
                confidence = 1.0,
            )
        }

        // 2. User historical manual preference for this list
        if (!listId.isNullOrBlank() && normalized.isNotBlank()) {
            repository.getUserPreference(listId, normalized)?.let { pref ->
                return CategorizationResult(
                    category = pref,
                    source = CategorizationSource.UserPreference,
                    normalizedItem = normalized,
                    confidence = 1.0,
                )
            }
        }

        return categorizeIgnoringUserOverride(rawTitle, normalized)
    }

    /**
     * Computes the classifier's natural suggestion (used for Scenario B in-section move suggestions
     * without circularly returning the explicit section itself).
     */
    fun suggestCategory(rawTitle: String, listId: String? = null): CategorizationResult {
        val normalized = normalizeForLookup(rawTitle)
        if (!listId.isNullOrBlank() && normalized.isNotBlank()) {
            repository.getUserPreference(listId, normalized)?.let { pref ->
                return CategorizationResult(
                    category = pref,
                    source = CategorizationSource.UserPreference,
                    normalizedItem = normalized,
                    confidence = 1.0,
                )
            }
        }
        return categorizeIgnoringUserOverride(rawTitle, normalized)
    }

    private fun categorizeIgnoringUserOverride(rawTitle: String, normalized: String): CategorizationResult {
        // 3. Explicit Frozen / Canned state
        when (detectPreservationState(rawTitle)) {
            PreservationState.Frozen -> return CategorizationResult(
                category = GroceryCategory.FrozenFoods,
                source = CategorizationSource.PreservationState,
                normalizedItem = normalized,
                confidence = 0.98,
            )
            PreservationState.Canned -> return CategorizationResult(
                category = GroceryCategory.CannedFoodsSoups,
                source = CategorizationSource.PreservationState,
                normalizedItem = normalized,
                confidence = 0.98,
            )
            PreservationState.None -> Unit
        }

        if (normalized.isBlank()) {
            return CategorizationResult(GroceryCategory.Other, CategorizationSource.FallbackOther, normalized, 0.0)
        }

        // 4. Exact lexicon match
        repository.lookupExact(normalized)?.let { rec ->
            return CategorizationResult(
                category = rec.category,
                source = CategorizationSource.ExactLexicon,
                normalizedItem = normalized,
                confidence = rec.confidence,
            )
        }

        // 5. Normalized word-boundary phrase match (longest phrase first, no substring false positives)
        matchPhraseByWordBoundary(normalized)?.let { rec ->
            return CategorizationResult(
                category = rec.category,
                source = CategorizationSource.PhraseMatch,
                normalizedItem = normalized,
                confidence = rec.confidence * 0.95,
            )
        }

        // 6a. Local Chinese -> English translation + re-classify
        translateChineseToEnglish(normalized)?.let { translatedEn ->
            val normalizedEn = singularizePhrase(translatedEn)
            repository.lookupExact(normalizedEn)?.let { rec ->
                return CategorizationResult(
                    category = rec.category,
                    source = CategorizationSource.ChineseTranslation,
                    normalizedItem = normalized,
                    confidence = rec.confidence * 0.92,
                )
            }
            matchPhraseByWordBoundary(normalizedEn)?.let { rec ->
                return CategorizationResult(
                    category = rec.category,
                    source = CategorizationSource.ChineseTranslation,
                    normalizedItem = normalized,
                    confidence = rec.confidence * 0.9,
                )
            }
        }

        // 6b. Reliable rule inference (head-noun / unambiguous suffix tokens)
        inferByReliableRule(normalized)?.let { cat ->
            return CategorizationResult(
                category = cat,
                source = CategorizationSource.RuleInference,
                normalizedItem = normalized,
                confidence = 0.85,
            )
        }

        // 7. Fallback Other
        return CategorizationResult(
            category = GroceryCategory.Other,
            source = CategorizationSource.FallbackOther,
            normalizedItem = normalized,
            confidence = 0.0,
        )
    }

    private fun matchPhraseByWordBoundary(normalized: String): GroceryLexiconRecord? {
        val phrases = repository.allPhraseEntries()
        val paddedInput = " $normalized "
        for (entry in phrases) {
            val key = entry.normalizedName
            if (key.isBlank()) continue
            val isCjk = key.any { it.code in 0x4E00..0x9FFF }
            if (isCjk) {
                // Direct CJK lexicon entry match when surrounded by non-CJK or full token
                if (normalized == key || normalized.split(' ').any { it == key }) {
                    return entry
                }
            } else {
                // Strict word-boundary match so "apple" NEVER matches "pineapple"
                if (paddedInput.contains(" $key ")) {
                    return entry
                }
            }
        }
        return null
    }

    private fun translateChineseToEnglish(normalized: String): String? {
        CleanRoomGroceryLexicon.zhToEnDictionary[normalized]?.let { return it }
        // Check token-level or longest CJK key contained in mixed input
        val sortedKeys = CleanRoomGroceryLexicon.zhToEnDictionary.keys.sortedByDescending { it.length }
        for (zhKey in sortedKeys) {
            if (normalized.contains(zhKey)) {
                return CleanRoomGroceryLexicon.zhToEnDictionary[zhKey]
            }
        }
        return null
    }

    private fun inferByReliableRule(normalized: String): GroceryCategory? {
        if (normalized.any { it.code in 0x4E00..0x9FFF }) {
            inferChineseRule(normalized)?.let { return it }
        }
        val tokens = normalized.split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        val last = tokens.last()
        return when {
            last == "juice" || last == "soda" || last == "lemonade" -> GroceryCategory.Beverages
            last == "tea" || last == "coffee" || last == "latte" || last == "espresso" -> GroceryCategory.CoffeeTea
            last == "wine" || last == "beer" || last == "ale" || last == "whiskey" -> GroceryCategory.WineBeerSpirits
            last == "cheese" || last == "yogurt" || last == "milk" -> GroceryCategory.DairyEggsCheese
            last == "oil" || last == "vinegar" || last == "dressing" -> GroceryCategory.OilsDressings
            last == "sauce" || last == "salsa" || last == "ketchup" -> GroceryCategory.SaucesCondiments
            last == "soup" || last == "broth" -> GroceryCategory.CannedFoodsSoups
            last == "bread" || last == "bagel" || last == "cereal" -> GroceryCategory.BreadsCereals
            last == "cake" || last == "pie" || last == "muffin" || last == "croissant" -> GroceryCategory.Bakery
            last == "chip" || last == "cookie" || last == "candy" -> GroceryCategory.SnacksCandy
            last == "detergent" || last == "cleaner" -> GroceryCategory.HouseholdItems
            last == "shampoo" || last == "toothpaste" || last == "lotion" -> GroceryCategory.PersonalCareHealth
            else -> null
        }
    }

    private fun inferChineseRule(normalized: String): GroceryCategory? =
        MatchTerms.groceryChineseSuffixRules.firstOrNull { (_, suffixes) ->
            suffixes.any { normalized.endsWith(it) }
        }?.first

    private fun singularizePhrase(phrase: String): String {
        if (phrase.isBlank()) return ""
        return phrase.split(' ').joinToString(" ") { singularizeToken(it) }
    }

    private fun singularizeToken(token: String): String {
        if (token.length <= 3 || token in INVARIANT_PLURALS) return token
        if (token.any { it.code in 0x4E00..0x9FFF }) return token
        return when {
            token.endsWith("ies") && token.length > 4 -> token.dropLast(3) + "y"
            token.endsWith("oes") && token.length > 4 -> token.dropLast(2)
            token.endsWith("ves") && token.length > 4 -> token.dropLast(3) + "f"
            token.endsWith("ches") || token.endsWith("shes") || token.endsWith("xes") || token.endsWith("sses") ->
                token.dropLast(2)
            token.endsWith("s") && !token.endsWith("ss") && !token.endsWith("us") -> token.dropLast(1)
            else -> token
        }
    }

    companion object {
        private val PRICE_REGEX = Regex("\\$\\s*\\d+(?:[.,]\\d+)?")
        private val LEAD_PUNCT_REGEX = Regex("^[\\s•\\*\\-–—;:.,#>]+")
        private val NUMBER_REGEX = Regex("\\d+(?:[.,/]\\d+)?")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val PUNCT_EDGE_REGEX = Regex("^[,.;:()\\[\\]]+|[,.;:()\\[\\]]+$")
        private val WORD_TOKEN_REGEX = Regex("[a-z\\u00C0-\\u024F]+")
        private val CJK_MEASURE_REGEX = Regex("[" + MatchTerms.groceryQuantityNumerals + "\\d]+(?:" + (MatchTerms.groceryQuantityWords + "[" + MatchTerms.groceryQuantityChars + "]").joinToString("|") + ")")
        private val NON_FOOD_CAN_PHRASES = listOf("trash can", "garbage can", "watering can", "tin foil")
        private val CJK_LATIN_BOUNDARY = Regex("([\\u4E00-\\u9FFF])([a-zA-Z])")
        private val LATIN_CJK_BOUNDARY = Regex("([a-zA-Z])([\\u4E00-\\u9FFF])")
        private const val FRACTION_CHARS = "½⅓⅔¼¾⅕⅖⅗⅘⅙⅚⅛⅜⅝⅞⅐⅑⅒"

        private val STRIP_UNITS_AND_NOISE_LATIN = setOf(
            "of", "a", "an", "the", "fresh", "organic", "raw",
            "cup", "cups", "tbsp", "tbs", "tablespoon", "tablespoons", "tsp", "teaspoon", "teaspoons",
            "oz", "ounce", "ounces", "lb", "lbs", "pound", "pounds", "g", "gr", "gram", "grams",
            "kg", "mg", "ml", "l", "liter", "liters", "litre", "litres", "pint", "pints",
            "quart", "quarts", "gallon", "gallons", "clove", "cloves", "sprig", "sprigs", "bunch",
            "slice", "slices", "stick", "sticks", "head", "stalk", "stalks", "piece", "pieces",
            "can", "cans", "jar", "jars", "package", "packages", "pkg", "pack", "packs",
            "bag", "bags", "box", "boxes", "bottle", "bottles", "container", "carton", "cartons",
            "dozen", "small", "medium", "large", "x",
        )

        private val INVARIANT_PLURALS = setOf(
            "oats", "hummus", "couscous", "asparagus", "molasses", "cheerios", "tots",
            "lettuce", "rice", "cheese", "juice", "sauce", "bass", "swiss", "glass",
        )

        private val FROZEN_WORDS = setOf(
            "frozen", "freeze", "congelado", "congelada", "congelados", "congeladas",
            "surgele", "surgelé", "surgelée", "tiefkühl", "tiefgekühlt", "tiefkuehl",
            "diepvries", "bevroren", "fryst", "pakaste",
        )

        private val STRIP_UNITS_AND_NOISE = STRIP_UNITS_AND_NOISE_LATIN + MatchTerms.groceryStripCJK

        private val CANNED_WORDS = setOf(
            "canned", "tinned", "tin", "tins", "can", "cans", "jar", "jars", "jarred",
            "enlatado", "enlatada", "conserva", "conservas", "conserve", "konserven",
        )

        private val FROZEN_CJK_TERMS = MatchTerms.groceryFrozenCJK
        private val CANNED_CJK_TERMS = MatchTerms.groceryCannedCJK
    }
}
