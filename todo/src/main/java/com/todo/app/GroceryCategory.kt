package com.todo.app

/**
 * Apple Reminders Groceries 22 standard categories plus [Other].
 */
internal enum class GroceryCategory(
    val id: String,
    val titleRes: Int,
) {
    BabyCare("baby_care", R.string.copy_grocery_category_baby_care),
    Bakery("bakery", R.string.copy_grocery_category_bakery),
    BakingItems("baking_items", R.string.copy_grocery_category_baking_items),
    Beverages("beverages", R.string.copy_grocery_category_beverages),
    BreadsCereals("breads_cereals", R.string.copy_grocery_category_breads_cereals),
    CannedFoodsSoups("canned_foods_soups", R.string.copy_grocery_category_canned_foods_soups),
    CoffeeTea("coffee_tea", R.string.copy_grocery_category_coffee_tea),
    DairyEggsCheese("dairy_eggs_cheese", R.string.copy_grocery_category_dairy_eggs_cheese),
    Deli("deli", R.string.copy_grocery_category_deli),
    FrozenFoods("frozen_foods", R.string.copy_grocery_category_frozen_foods),
    HouseholdItems("household_items", R.string.copy_grocery_category_household_items),
    Meat("meat", R.string.copy_grocery_category_meat),
    OilsDressings("oils_dressings", R.string.copy_grocery_category_oils_dressings),
    PastaRiceBeans("pasta_rice_beans", R.string.copy_grocery_category_pasta_rice_beans),
    PersonalCareHealth("personal_care_health", R.string.copy_grocery_category_personal_care_health),
    PetCare("pet_care", R.string.copy_grocery_category_pet_care),
    Produce("produce", R.string.copy_grocery_category_produce),
    SaucesCondiments("sauces_condiments", R.string.copy_grocery_category_sauces_condiments),
    Seafood("seafood", R.string.copy_grocery_category_seafood),
    SnacksCandy("snacks_candy", R.string.copy_grocery_category_snacks_candy),
    SpicesSeasonings("spices_seasonings", R.string.copy_grocery_category_spices_seasonings),
    WineBeerSpirits("wine_beer_spirits", R.string.copy_grocery_category_wine_beer_spirits),
    Other("other", R.string.copy_grocery_category_other),
    ;

    fun displayName(isZh: Boolean): String = runCatching { SharedText.stringForLanguage(titleRes, isZh) }.getOrElse {
        // JVM unit tests have no Android resources: fall back to the saved titles in match_terms.json.
        MatchTerms.groceryCategoryLegacyTitles[id]?.getOrNull(if (isZh) 1 else 0) ?: id
    }

    companion object {
        fun fromId(id: String?): GroceryCategory =
            entries.firstOrNull { it.id == id } ?: Other

        fun fromSectionTitle(title: String?): GroceryCategory? {
            val normalized = title?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
            return entries.firstOrNull {
                it.id == normalized ||
                    MatchTerms.groceryCategoryLegacyTitles[it.id].orEmpty().any { title -> title.lowercase() == normalized } ||
                    runCatching { SharedText.string(it.titleRes) }.getOrNull()?.lowercase() == normalized
            }
        }
    }
}
