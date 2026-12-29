package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every page under Ask in one shape, slice 8: Ask → Dinners as the page shape (both apps). */
class MealsPageTest {
    private val sat = CivilDate.toEpochDay(2026, 10, 10)
    private val chilli = Meal("m1", "Chilli", listOf("mince", "kidney beans", "rice"), ShoppingRules.OWNER, 1L)
    private val roast = Meal("m2", "Roast chicken", listOf("chicken", "potatoes", "rice"), ShoppingRules.OWNER, 2L)
    private fun view(meals: List<Meal> = listOf(chilli, roast), plan: Map<Long, String> = mapOf(sat to "m1", sat + 2 to "m2"), toBuy: Set<String> = emptySet()) =
        MealRules.view(meals, plan, sat, toBuy)

    @Test
    fun theThreeNumbersAreThePlannedDinnersWhatToBuyAndTheFavourites() {
        val p = MealsPageRules.page(view(toBuy = setOf(ShoppingRules.key("rice"))))
        assertEquals("Dinners", p.title)
        assertEquals(listOf("2 of 7", "4", "2"), p.tiles.map { it.number })
        assertEquals(listOf("dinners planned", "to add to shopping", "favourites"), p.tiles.map { it.label })
        assertEquals(listOf(false, true, false), p.tiles.map { it.lit })
        assertEquals(listOf(MealsPageRules.WEEK, MealsPageRules.SHOPPING, MealsPageRules.FAVOURITES), p.cards.map { it.key })
        assertEquals(listOf("A favourite dinner"), p.addChoices.map { it.label })
        assertEquals(MealRules.ADD_HINT, MealsPageRules.hint(MealsPageRules.ADD_FAVOURITE))
    }

    /**
     * Walk-through 2026-12-13 A12 (g12 3): one dinner in the week read as it and five identical "Not planned" rows under
     * a "7"; now tonight, the planned days, and the rest as one row that opens the whole week.
     */
    @Test
    fun theWeekIsTonightThePlannedDaysAndOneRowForTheRest() {
        val v = view()
        val week = MealsPageRules.page(v).cards.first()
        assertEquals(2, week.count)
        assertNull(week.more)
        // Week 9, A9: the "2 of 7 / dinners planned" tile counts the week; no "2" pill beside This week.
        assertFalse(week.showsCount)
        val r = week.rows
        assertEquals(listOf("Chilli", "Roast chicken", "5 days not planned"), r.map { it.name })
        assertEquals(listOf("3 ingredients", "3 ingredients", MealsPageRules.PICK_DAYS), r.map { it.line })
        assertEquals(listOf("Tonight", "Mon 12 Oct", ""), r.map { it.whenText })
        assertEquals(listOf(true, false, false), r.map { it.lit })
        assertEquals(MealsPageRules.KEY_DAYS, r.last().key)
        // See all, which that row opens, still has every day to pick for.
        val all = MealsPageRules.allRows(v, MealsPageRules.WEEK)
        assertEquals(7, all.size)
        assertEquals(listOf("Chilli", MealRules.NOT_PLANNED, "Roast chicken"), all.take(3).map { it.name })
        // Tonight's dinner is said once in its row; the summary under the header leaves it out.
        assertEquals("2 of 7 dinners planned", MealsPageRules.summary(v))
        // Nothing planned tonight: its own row to tap, no brass, and the others are "more".
        val later = MealsPageRules.page(view(plan = mapOf(sat + 1 to "m1"))).cards.first().rows
        assertEquals(listOf(MealRules.NOT_PLANNED, "Chilli", "5 more days not planned"), later.map { it.name })
        assertFalse(later.any { it.lit })
        // Nothing planned at all: two rows and no count pill.
        val none = MealsPageRules.page(view(plan = emptyMap())).cards.first()
        assertEquals(listOf(MealRules.NOT_PLANNED, "6 more days not planned"), none.rows.map { it.name })
        assertEquals(0, none.count)
    }

    @Test
    fun aSingleDayWithNoDinnerKeepsItsOwnRow() {
        val v = view(plan = (0L..6L).filter { it != 3L }.associate { sat + it to "m1" })
        val rows = MealsPageRules.weekRows(v)
        assertEquals(7, rows.size)
        assertEquals(MealRules.NOT_PLANNED, rows[3].name)
        assertEquals(MealsPageRules.dayKey(sat + 3), rows[3].key)
        assertEquals(LifePageRules.SEE_ALL, MealsPageRules.page(v).cards.first().more)
    }

    @Test
    fun shoppingIsOneRowWhileADinnerIsPlanned() {
        val shop = MealsPageRules.page(view()).cards.first { it.key == MealsPageRules.SHOPPING }.rows.single()
        assertEquals(MealsPageRules.KEY_SHOP, shop.key)
        assertEquals(MealsPageRules.SHOP_ROW, shop.name)
        assertTrue(shop.lit)
        val all = MealsPageRules.page(view(toBuy = listOf("mince", "kidney beans", "rice", "chicken", "potatoes").map(ShoppingRules::key).toSet()))
        val done = all.cards.first { it.key == MealsPageRules.SHOPPING }.rows.single()
        assertEquals(MealsPageRules.NOTHING_TO_ADD, done.name)
        assertEquals("All 5 ingredients are on the shopping list", done.line)
        assertFalse(done.lit)
        assertEquals("None", all.tiles[1].number)
        // Nothing planned: no Shopping card at all.
        assertTrue(MealsPageRules.page(view(plan = emptyMap())).cards.none { it.key == MealsPageRules.SHOPPING })
    }

    @Test
    fun theCountToAddIsSaidOnceByItsTile() {
        // Week 10, A11 (g24 6): "12 to add to shopping" in the tile, then "Add 12 ingredients to shopping" in the row and
        // again on the sheet's button. Now the tile alone has the number.
        val v = view()
        val page = MealsPageRules.page(v)
        val n = v.toAdd.size.toString()
        assertEquals(n, page.tiles[1].number)
        val shop = page.cards.first { it.key == MealsPageRules.SHOPPING }.rows.single()
        assertFalse(Regex("\\b$n\\b").containsMatchIn(shop.name + " " + shop.line), "the row says $n again: ${shop.name} · ${shop.line}")
        val button = MealsPageRules.shopButton(v)!!
        assertFalse(Regex("\\d").containsMatchIn(button))
        assertTrue(button != shop.name)
        assertTrue(MealsPageRules.COUNT_SAID_ONCE)
        // One to add: "it"; nothing to add: no button.
        val one = view(toBuy = listOf("mince", "kidney beans", "rice", "chicken").map(ShoppingRules::key).toSet())
        assertEquals(MealsPageRules.SHOP_BUTTON_ONE, MealsPageRules.shopButton(one))
        val done = view(toBuy = listOf("mince", "kidney beans", "rice", "chicken", "potatoes").map(ShoppingRules::key).toSet())
        assertNull(MealsPageRules.shopButton(done))
        // What is spoken keeps the count.
        assertEquals("Add 5 ingredients to shopping", v.shoppingLabel)
    }

    @Test
    fun shoppingsSheetNamesTheIngredientsInsteadOfRepeatingItsRow() {
        // Week 9, A9 (g20 6): the row says the count and what's on the list; the sheet names what the button adds.
        val v = view(toBuy = setOf(ShoppingRules.key("rice")))
        val row = MealsPageRules.page(v).cards.first { it.key == MealsPageRules.SHOPPING }.rows.single()
        val sheet = MealsPageRules.shopSheetLine(v, null)
        assertEquals("Mince, kidney beans, chicken, potatoes", sheet)
        assertTrue(sheet != row.line && sheet != row.name)
        // Nothing to add: the sheet says which ones are on the list, not "All 5 … are on the shopping list" again.
        val done = view(toBuy = listOf("mince", "kidney beans", "rice", "chicken", "potatoes").map(ShoppingRules::key).toSet())
        assertEquals("On the list: mince, kidney beans, rice, chicken, potatoes", MealsPageRules.shopSheetLine(done, null))
        // After an add, the add's own line.
        assertEquals("Added 4 to shopping", MealsPageRules.shopSheetLine(v, "Added 4 to shopping"))
        // A long week names twelve, then how many more.
        val many = Meal("m3", "Big", (1..15).map { "thing $it" }, ShoppingRules.OWNER, 3L)
        val long = MealRules.view(listOf(many), mapOf(sat to "m3"), sat, emptySet())
        assertTrue(MealsPageRules.shopSheetLine(long, null).endsWith("thing 12 and 3 more"))
    }

    @Test
    fun anEmptyPageSaysItOnceWithNoTilesOrCards() {
        // Walk-through 2026-11-22 A15: the blank page said it four ways (its summary, three "None" tiles, This week's
        // and Favourites' lines naming "+ Add"); now only the header's one line and its button.
        val v = view(meals = emptyList(), plan = emptyMap())
        val p = MealsPageRules.page(v)
        assertTrue(MealsPageRules.blank(v))
        assertFalse(MealsPageRules.showsTiles(v))
        assertEquals(0, p.tiles.size)
        assertEquals(0, p.cards.size)
        assertEquals(MealsPageRules.EMPTY_SUMMARY, MealsPageRules.summary(v))
        assertTrue(MealsPageRules.EMPTY_SUMMARY.startsWith("No favourite dinners yet."))
        assertFalse("+ Add" in MealsPageRules.EMPTY_SUMMARY)
        assertEquals("Add a favourite dinner", MealsPageRules.ADD_FIRST)
        assertEquals(MealsPageRules.ADD_FAVOURITE, p.addChoices.single().key)
        // One favourite brings the tiles and cards back.
        val one = MealsPageRules.page(view(meals = listOf(chilli), plan = mapOf(sat to "m1")))
        assertFalse(MealsPageRules.blank(view(meals = listOf(chilli), plan = mapOf(sat to "m1"))))
        assertEquals(3, one.tiles.size)
        assertTrue(one.tiles.all(LifePageRules::readsWhole))
        assertEquals(listOf("dinner planned", "favourite"), listOf(one.tiles[0].label, one.tiles[2].label))
    }

    @Test
    fun aRowFindsItsDayOrFavouriteAsTheyAreNow() {
        val v = view()
        assertEquals("Roast chicken", MealsPageRules.day(v, MealsPageRules.dayKey(sat + 2))?.title)
        assertNull(MealsPageRules.day(v, MealsPageRules.dayKey(sat + 9)))
        assertEquals("Chilli", MealsPageRules.meal(v, MealsPageRules.mealKey("m1"))?.title)
        assertNull(MealsPageRules.meal(view(meals = listOf(roast)), MealsPageRules.mealKey("m1")))
        assertNull(MealsPageRules.day(v, MealsPageRules.mealKey("m1")))
        assertEquals(setOf(sat), MealsPageRules.plannedDays(v, "m1"))
        assertTrue(MealsPageRules.isPlanned(v, "m2", sat + 2))
        assertFalse(MealsPageRules.isPlanned(v, "m2", sat))
        val favs = MealsPageRules.page(v).cards.last()
        assertEquals(listOf(MealsPageRules.mealKey("m1"), MealsPageRules.mealKey("m2")), favs.rows.map { it.key })
        assertEquals("mince, kidney beans, rice", favs.rows.first().line)
    }

    @Test
    fun sixFavouritesShowFiveAndSeeAll() {
        val six = (1..6).map { Meal("x$it", "Dish $it", listOf("thing"), ShoppingRules.OWNER, it.toLong()) }
        val favs = MealsPageRules.page(view(meals = six, plan = emptyMap())).cards.last()
        assertEquals(6, favs.count)
        assertEquals(5, favs.rows.size)
        assertEquals(LifePageRules.SEE_ALL, favs.more)
        // Week 9, A9 (g20 4): "6 / favourites" over the card says the count; no "6" pill beside Favourites too.
        assertFalse(favs.showsCount)
    }

    /** Found and fixing, week 7, A15: "2 of 7 dinners planned" over the tile "2 of 7 / dinners planned". */
    @Test
    fun noLineUnderTheHeaderSaysTheTileAgain() {
        assertNull(MealsPageRules.headerLine(view()))
        // Nothing planned yet: the tile says "None planned this week" and each day's row "Tap to pick a dinner".
        assertNull(MealsPageRules.headerLine(view(plan = emptyMap())))
    }

    /** Week 9, A8 (g20 2): "No / dinners planned" read as a yes-or-no answer over its label. */
    @Test
    fun noDinnerPlannedReadsAsOneSentence() {
        val t = MealsPageRules.page(view(plan = emptyMap())).tiles.first()
        assertEquals("None planned this week", "${t.number} ${t.label}")
        assertTrue(LifePageRules.readsWhole(t))
    }
}
