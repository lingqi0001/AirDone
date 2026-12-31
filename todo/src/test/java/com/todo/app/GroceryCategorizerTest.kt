package com.todo.app

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroceryCategorizerTest {

    private fun newCoordinator(): Pair<InMemoryGroceryLexiconRepository, GroceryListCoordinator> {
        val repo = InMemoryGroceryLexiconRepository()
        return repo to GroceryListCoordinator(repo)
    }

    private fun groceriesList(
        id: String = "g-list-1",
        sections: List<ListSection> = emptyList(),
        reminders: List<ListReminder> = emptyList(),
    ) = UserList(
        id = id,
        name = "Groceries",
        color = Color(0xFF34C759),
        icon = "carrot.fill",
        sections = sections,
        reminders = reminders,
        listType = UserListType.Groceries,
    )

    @Test
    fun commonFoodsCategorizeCorrectly() {
        val (_, coord) = newCoordinator()
        val categorizer = GroceryCategorizer(InMemoryGroceryLexiconRepository())

        assertEquals(GroceryCategory.DairyEggsCheese, categorizer.categorize("Milk").category)
        assertEquals(GroceryCategory.Produce, categorizer.categorize("Apple").category)
        assertEquals(GroceryCategory.Seafood, categorizer.categorize("Salmon").category)
        assertEquals(GroceryCategory.Meat, categorizer.categorize("Chicken Breast").category)

        // Scenario A end-to-end: auto-creates missing section
        val out = coord.addReminder(groceriesList(), ListReminder(title = "Milk"), explicitSectionId = null, isZh = false)
        assertEquals(1, out.updatedList.sections.size)
        assertEquals("Dairy, Eggs & Cheese", out.updatedList.sections.first().title)
        assertEquals(out.updatedList.sections.first().id, out.savedReminder.sectionId)
    }

    @Test
    fun snacksBakeryBakingAndCerealsDistinction() {
        val categorizer = GroceryCategorizer(InMemoryGroceryLexiconRepository())

        assertEquals(GroceryCategory.SnacksCandy, categorizer.categorize("Potato Chips").category)
        assertEquals(GroceryCategory.Bakery, categorizer.categorize("Croissant").category)
        assertEquals(GroceryCategory.BakingItems, categorizer.categorize("All Purpose Flour").category)
        assertEquals(GroceryCategory.BreadsCereals, categorizer.categorize("Whole Wheat Bread").category)
        assertEquals(GroceryCategory.BreadsCereals, categorizer.categorize("Oatmeal").category)
    }

    @Test
    fun coffeeTeaBeveragesAndLiquorDistinction() {
        val categorizer = GroceryCategorizer(InMemoryGroceryLexiconRepository())

        assertEquals(GroceryCategory.CoffeeTea, categorizer.categorize("Coffee").category)
        assertEquals(GroceryCategory.CoffeeTea, categorizer.categorize("Green Tea").category)
        assertEquals(GroceryCategory.CoffeeTea, categorizer.categorize("Matcha").category)
        assertEquals(GroceryCategory.Beverages, categorizer.categorize("Apple Juice").category)
        assertEquals(GroceryCategory.Beverages, categorizer.categorize("Sparkling Water").category)
        assertEquals(GroceryCategory.WineBeerSpirits, categorizer.categorize("Red Wine").category)
        assertEquals(GroceryCategory.WineBeerSpirits, categorizer.categorize("Beer").category)
    }

    @Test
    fun frozenAndCannedStatesTakePriority() {
        val categorizer = GroceryCategorizer(InMemoryGroceryLexiconRepository())

        assertEquals(GroceryCategory.FrozenFoods, categorizer.categorize("Frozen Pizza").category)
        assertEquals(GroceryCategory.FrozenFoods, categorizer.categorize("Frozen Chicken").category)
        assertEquals(GroceryCategory.CannedFoodsSoups, categorizer.categorize("Canned Tomatoes").category)
        assertEquals(GroceryCategory.CannedFoodsSoups, categorizer.categorize("1 jar marinara").category)
    }

    @Test
    fun quantitiesUnitsAndPluralsNormalizeCorrectly() {
        val categorizer = GroceryCategorizer(InMemoryGroceryLexiconRepository())

        assertEquals(GroceryCategory.DairyEggsCheese, categorizer.categorize("2 bottles of milk").category)
        assertEquals(GroceryCategory.DairyEggsCheese, categorizer.categorize("Whole Milk").category)
        assertEquals(GroceryCategory.Produce, categorizer.categorize("3 apples").category)
        assertEquals(GroceryCategory.Meat, categorizer.categorize("500g chicken breasts").category)
        assertEquals(GroceryCategory.DairyEggsCheese, categorizer.categorize("1 dozen eggs").category)
    }

    @Test
    fun unknownItemsFallbackToOther() {
        val categorizer = GroceryCategorizer(InMemoryGroceryLexiconRepository())

        val res = categorizer.categorize("Quantum Flux Capacitor")
        assertEquals(GroceryCategory.Other, res.category)
        assertEquals(CategorizationSource.FallbackOther, res.source)
    }

    @Test
    fun noNaiveSubstringCollisionsOnMultiMeaningPhrases() {
        val categorizer = GroceryCategorizer(InMemoryGroceryLexiconRepository())

        // "apple" must not misclassify "apple juice" or "apple pie" or "pineapple"
        assertEquals(GroceryCategory.Produce, categorizer.categorize("Apple").category)
        assertEquals(GroceryCategory.Produce, categorizer.categorize("Pineapple").category)
        assertEquals(GroceryCategory.Beverages, categorizer.categorize("Apple Juice").category)
        assertEquals(GroceryCategory.Bakery, categorizer.categorize("Apple Pie").category)
        assertEquals(GroceryCategory.Meat, categorizer.categorize("Hot Dog").category)
        assertEquals(GroceryCategory.PetCare, categorizer.categorize("Dog Food").category)
        assertEquals(GroceryCategory.CannedFoodsSoups, categorizer.categorize("Coconut Milk").category)
        assertEquals(GroceryCategory.SaucesCondiments, categorizer.categorize("Peanut Butter").category)
    }

    @Test
    fun chineseDirectMixedAndLocalTranslation() {
        val categorizer = GroceryCategorizer(InMemoryGroceryLexiconRepository())

        // Direct Chinese lexicon match
        val milkRes = categorizer.categorize("牛奶")
        assertEquals(GroceryCategory.DairyEggsCheese, milkRes.category)
        assertEquals(CategorizationSource.ExactLexicon, milkRes.source)

        // Chinese-English mixed
        assertEquals(GroceryCategory.FrozenFoods, categorizer.categorize("冷冻 chicken").category)
        assertEquals(GroceryCategory.Produce, categorizer.categorize("新鲜 apple").category)

        // Local Chinese -> English translation
        assertEquals(GroceryCategory.DairyEggsCheese, categorizer.categorize("2盒 酸奶").category)
        assertEquals(GroceryCategory.Produce, categorizer.categorize("西红柿").category)
        assertEquals(GroceryCategory.PetCare, categorizer.categorize("猫粮").category)
        assertEquals(GroceryCategory.HouseholdItems, categorizer.categorize("洗洁精").category)

        // Ensure CJK measure regex does not strip characters inside nouns like 面包/羊角包/薯片/巧克力
        assertEquals(GroceryCategory.BreadsCereals, categorizer.categorize("面包").category)
        assertEquals(GroceryCategory.Bakery, categorizer.categorize("羊角包").category)
        assertEquals(GroceryCategory.SnacksCandy, categorizer.categorize("薯片").category)
        assertEquals(GroceryCategory.SnacksCandy, categorizer.categorize("巧克力").category)

        // Symmetric Pork Belly / 五花肉 and Chinese compound nouns
        assertEquals(GroceryCategory.Meat, categorizer.categorize("Pork Belly").category)
        assertEquals(GroceryCategory.Meat, categorizer.categorize("五花肉").category)
        assertEquals(GroceryCategory.Meat, categorizer.categorize("猪五花").category)
        assertEquals(GroceryCategory.Meat, categorizer.categorize("黑猪五花肉").category)
        assertEquals(GroceryCategory.Beverages, categorizer.categorize("鲜榨橙汁").category)
        assertEquals(GroceryCategory.SaucesCondiments, categorizer.categorize("老干妈").category)

        // Verify 1,000+ 1-to-1 aligned bilingual lexicon coverage across all 22 categories
        assertTrue(CleanRoomGroceryLexiconData.pairs.size >= 1000)
        val enEntries = CleanRoomGroceryLexicon.entries.filter { it.language == "en" }
        val zhEntries = CleanRoomGroceryLexicon.entries.filter { it.language == "zh" }
        assertEquals(enEntries.size, zhEntries.size)
        val coveredCategories = CleanRoomGroceryLexiconData.pairs.map { it.category }.toSet()
        assertEquals(GroceryCategory.entries.filter { it != GroceryCategory.Other }.toSet(), coveredCategories)
    }

    @Test
    fun scenarioBInSectionAddKeepsSectionAndOffersOptionalSuggestion() {
        val (_, coord) = newCoordinator()
        val snacksSec = ListSection(id = "sec-snacks", title = "Snacks & Candy")
        val list = groceriesList(sections = listOf(snacksSec))

        // Adding Milk inside Snacks & Candy keeps it in Snacks & Candy, and suggests Dairy, Eggs & Cheese
        val out = coord.addReminder(list, ListReminder(id = "r1", title = "Milk"), explicitSectionId = snacksSec.id, isZh = false)
        assertEquals(snacksSec.id, out.savedReminder.sectionId)
        assertNotNull(out.moveSuggestion)
        assertEquals(GroceryCategory.DairyEggsCheese, out.moveSuggestion!!.targetCategory)

        // Ignoring suggestion leaves it in Snacks & Candy; accepting moves it
        val accepted = coord.acceptMoveSuggestion(out.updatedList, out.moveSuggestion!!, isZh = false)
        val dairySec = accepted.sections.firstOrNull { it.title == "Dairy, Eggs & Cheese" }
        assertNotNull(dairySec)
        assertEquals(dairySec!!.id, accepted.reminders.first().sectionId)
    }

    @Test
    fun scenarioCManualMoveSavesPreferenceForFutureItems() {
        val (_, coord) = newCoordinator()
        val produceSec = ListSection(id = "sec-produce", title = "Produce")
        val snacksSec = ListSection(id = "sec-snacks", title = "Snacks & Candy")
        val r1 = ListReminder(id = "r1", title = "Apple", sectionId = produceSec.id)
        val initialList = groceriesList(sections = listOf(produceSec, snacksSec), reminders = listOf(r1))

        // User manually drags/moves Apple to Snacks & Candy
        val movedList = initialList.copy(reminders = listOf(r1.copy(sectionId = snacksSec.id)))
        val reconciled = coord.reconcileManualMoves(initialList, movedList)
        assertTrue(reconciled.reminders.first().isManualCategory)

        // Next time Apple is added from bottom New Reminder in the same list, it goes to Snacks & Candy
        val nextOut = coord.addReminder(reconciled, ListReminder(id = "r2", title = "2 apples"), explicitSectionId = null, isZh = false)
        assertEquals(snacksSec.id, nextOut.savedReminder.sectionId)
    }

    @Test
    fun rapidConsecutiveAddsDoNotCreateDuplicateSections() {
        val (_, coord) = newCoordinator()
        var current = groceriesList()

        val items = listOf("Milk", "Eggs", "Butter", "Cheddar Cheese", "Yogurt")
        for (item in items) {
            current = coord.addReminder(current, ListReminder(title = item), explicitSectionId = null, isZh = false).updatedList
        }

        assertEquals(1, current.sections.size)
        assertEquals("Dairy, Eggs & Cheese", current.sections.first().title)
        assertEquals(5, current.reminders.size)
        assertTrue(current.reminders.all { it.sectionId == current.sections.first().id })
    }

    @Test
    fun editingTitleRecategorizesUnlessManuallyLocked() {
        val (_, coord) = newCoordinator()
        val out1 = coord.addReminder(groceriesList(), ListReminder(id = "r1", title = "Apple"), explicitSectionId = null, isZh = false)
        val produceSecId = out1.savedReminder.sectionId
        assertNotNull(produceSecId)

        // Edit title from Apple -> Salmon (not manual) -> moves to Seafood
        val afterEdit = coord.updateReminder(
            out1.updatedList,
            out1.savedReminder,
            out1.savedReminder.copy(title = "Salmon"),
            isZh = false,
        )
        val seafoodSec = afterEdit.sections.firstOrNull { it.title == "Seafood" }
        assertNotNull(seafoodSec)
        assertEquals(seafoodSec!!.id, afterEdit.reminders.first().sectionId)

        // If user manually moved it, subsequent title edit does NOT override manual placement
        val manualLocked = afterEdit.reminders.first().copy(isManualCategory = true)
        val listWithManual = afterEdit.copy(reminders = listOf(manualLocked))
        val afterLockedEdit = coord.updateReminder(
            listWithManual,
            manualLocked,
            manualLocked.copy(title = "Milk"),
            isZh = false,
        )
        assertEquals(seafoodSec.id, afterLockedEdit.reminders.first().sectionId)
    }

    @Test
    fun switchingBetweenStandardAndGroceriesPreservesBehavior() {
        val (_, coord) = newCoordinator()
        val standardList = groceriesList().copy(listType = UserListType.Standard)

        // Standard list does not auto-categorize
        val stdOut = coord.addReminder(standardList, ListReminder(title = "Milk"), explicitSectionId = null, isZh = false)
        assertTrue(stdOut.updatedList.sections.isEmpty())
        assertNull(stdOut.savedReminder.sectionId)

        // Switching to Groceries enables auto-categorization
        val switchedToGroceries = stdOut.updatedList.copy(listType = UserListType.Groceries)
        val grocOut = coord.addReminder(switchedToGroceries, ListReminder(title = "Apple"), explicitSectionId = null, isZh = false)
        assertEquals(1, grocOut.updatedList.sections.size)
        assertEquals("Produce", grocOut.updatedList.sections.first().title)
    }
}
