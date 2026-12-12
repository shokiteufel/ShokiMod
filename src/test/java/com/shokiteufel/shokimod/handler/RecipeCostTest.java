package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.RecipeCost.Cost;
import com.shokiteufel.shokimod.handler.RecipeCost.Ingredient;
import com.shokiteufel.shokimod.handler.RecipeCost.Recipe;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Recipe cost (28.11.2026, request of the user: "above the craft window the craft cost, with a button for Insta Buy or Buy Order, for all crafts"): the calculation and the
 * recognition of the recipe window. Reading the window itself and the prices from the Bazaar need the game.
 */
class RecipeCostTest {

    private static Ingredient ingredient(String id, String name, int count) {
        return new Ingredient(id, name, "§a", count);
    }

    /** Prices from a table: per identifier {Insta Buy, Buy Order} */
    private static RecipeCost.Prices table(Map<String, long[]> prices) {
        return (id, instant) -> {
            long[] pair = prices.get(id);
            return pair == null ? 0L : pair[instant ? 0 : 1];
        };
    }

    // ------------------------------------------------------------------ the slots

    @Test
    void theIngredientsSitInTheThreeByThreeGridOfTheSixRowWindow() {
        // Rows 1-3, columns 1-3 of a window with nine columns: slot = row * 9 + column
        assertArrayEquals(new int[] {10, 11, 12, 19, 20, 21, 28, 29, 30}, RecipeCost.GRID);
        assertEquals(23, RecipeCost.TABLE_SLOT, "the crafting table: row 2, column 5 (picture from the user)");
        assertEquals(25, RecipeCost.RESULT_SLOT, "the result: row 2, column 7");
        assertEquals(54, RecipeCost.WINDOW_SLOTS);
    }

    // ------------------------------------------------------------------ recognition

    @Test
    void aRecipeWindowHasSixRowsATableAResultAndAtLeastOneIngredient() {
        assertTrue(RecipeCost.isRecipeWindow(54, true, true, 5), "the window from the picture: five ingredients");
        assertTrue(RecipeCost.isRecipeWindow(54, true, true, 1));
        assertTrue(RecipeCost.isRecipeWindow(54, true, true, 9));
    }

    @Test
    void anythingElseIsNoRecipeWindow() {
        assertFalse(RecipeCost.isRecipeWindow(27, true, true, 5), "a smaller window (three rows)");
        assertFalse(RecipeCost.isRecipeWindow(54, false, true, 5), "there is no crafting table in slot 23 - for instance in the crafting window 'Craft Item', where the result is there");
        assertFalse(RecipeCost.isRecipeWindow(54, true, false, 5), "no result");
        assertFalse(RecipeCost.isRecipeWindow(54, true, true, 0), "no ingredient");
    }

    // ------------------------------------------------------------------ calculating

    @Test
    void theCostIsAmountTimesPriceSummedUp() {
        Recipe recipe = new Recipe("Blizzard in a Bottle Mixin", List.of(
                ingredient("ENCHANTED_ICE", "Enchanted Ice", 16),
                ingredient("ENCHANTED_OAK_LOG", "Enchanted Oak Wood", 4)), 1);
        Cost cost = RecipeCost.compute(recipe, true, table(Map.of(
                "ENCHANTED_ICE", new long[] {2_000, 1_900},
                "ENCHANTED_OAK_LOG", new long[] {1_500, 1_400})));
        assertEquals(2, cost.lines().size());
        assertEquals(2_000, cost.lines().get(0).unit());
        assertEquals(32_000, cost.lines().get(0).total());
        assertEquals(6_000, cost.lines().get(1).total());
        assertEquals(38_000, cost.total());
        assertTrue(cost.complete());
    }

    @Test
    void theModeDecidesWhichPriceCounts() {
        Recipe recipe = new Recipe("X", List.of(ingredient("A", "A", 10)), 1);
        RecipeCost.Prices prices = table(Map.of("A", new long[] {120, 100}));
        assertEquals(1_200, RecipeCost.compute(recipe, true, prices).total(), "Insta Buy: the average of the offers");
        assertEquals(1_000, RecipeCost.compute(recipe, false, prices).total(), "Buy Order: the highest bid");
    }

    @Test
    void anIngredientWithoutAPriceIsLeftOutAndMakesTheTotalIncomplete() {
        Recipe recipe = new Recipe("X", List.of(ingredient("A", "A", 2), ingredient("RARE", "Rare", 1)), 1);
        Cost cost = RecipeCost.compute(recipe, true, table(Map.of("A", new long[] {50, 40})));
        assertEquals(100, cost.total(), "only what has a price counts");
        assertFalse(cost.complete(), "a question mark has to be shown");
        assertFalse(cost.lines().get(1).priced());
        assertEquals(0, cost.lines().get(1).total());
    }

    @Test
    void anIngredientWithoutAnIdHasNoPrice() {
        Recipe recipe = new Recipe("X", List.of(ingredient(null, "Mystery", 3)), 1);
        Cost cost = RecipeCost.compute(recipe, true, (id, instant) -> {
            throw new AssertionError("no price is asked for without an identifier");
        });
        assertEquals(0, cost.total());
        assertFalse(cost.complete());
    }

    @Test
    void aNegativePriceCountsAsNone() {
        Recipe recipe = new Recipe("X", List.of(ingredient("A", "A", 1)), 1);
        Cost cost = RecipeCost.compute(recipe, true, (id, instant) -> -1L);
        assertFalse(cost.lines().get(0).priced());
        assertEquals(0, cost.total());
    }

    @Test
    void aCountBelowOneIsTakenAsOne() {
        Recipe recipe = new Recipe("X", List.of(new Ingredient("A", "A", "§a", 0)), 1);
        assertEquals(70, RecipeCost.compute(recipe, true, table(Map.of("A", new long[] {70, 60}))).total());
    }

    @Test
    void aRecipeThatMakesSeveralHasAPricePerItemRoundedUp() {
        Recipe recipe = new Recipe("X", List.of(ingredient("A", "A", 10)), 4);
        Cost cost = RecipeCost.compute(recipe, true, table(Map.of("A", new long[] {101, 100})));
        assertEquals(1_010, cost.total());
        assertEquals(4, cost.yield());
        assertEquals(253, cost.perItem(), "1010 / 4 = 252.5: better one coin too many");
        Cost single = RecipeCost.compute(new Recipe("X", List.of(ingredient("A", "A", 10)), 1), true, table(Map.of("A", new long[] {101, 100})));
        assertEquals(1_010, single.perItem());
    }

    @Test
    void aYieldBelowOneIsTakenAsOne() {
        Recipe recipe = new Recipe("X", List.of(ingredient("A", "A", 1)), 0);
        assertEquals(1, RecipeCost.compute(recipe, true, table(Map.of("A", new long[] {5, 4}))).yield());
    }

    // ------------------------------------------------------------------ adding up identical ingredients (recipe "Agarimoo Artifact")

    @Test
    void severalStacksOfTheSameIngredientAreOneLine() {
        // The recipe from the picture: eight stacks of Agarimoo Tongue with 64 each and a ring
        List<Ingredient> stacks = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) stacks.add(ingredient("AGARIMOO_TONGUE", "Agarimoo Tongue", 64));
        stacks.add(ingredient("AGARIMOO_RING", "Agarimoo Ring", 1));
        for (int i = 0; i < 4; i++) stacks.add(ingredient("AGARIMOO_TONGUE", "Agarimoo Tongue", 64));

        Cost cost = RecipeCost.compute(new Recipe("Agarimoo Artifact", stacks, 1), false,
                table(Map.of("AGARIMOO_TONGUE", new long[] {6_000, 5_670}, "AGARIMOO_RING", new long[] {1_100_000, 1_000_000})));

        assertEquals(2, cost.lines().size(), "two lines instead of nine");
        assertEquals("Agarimoo Tongue", cost.lines().get(0).ingredient().name());
        assertEquals(512, cost.lines().get(0).ingredient().count(), "eight times 64");
        assertEquals(5_670, cost.lines().get(0).unit());
        assertEquals(512L * 5_670, cost.lines().get(0).total());
        assertEquals("Agarimoo Ring", cost.lines().get(1).ingredient().name(), "the ring stays where it first was: after the first tongue");
        assertEquals(1, cost.lines().get(1).ingredient().count());
        assertEquals(512L * 5_670 + 1_000_000, cost.total(), "adding them up does not change the total");
    }

    @Test
    void mergingDoesNotChangeTheTotal() {
        List<Ingredient> split = List.of(ingredient("A", "A", 64), ingredient("A", "A", 64), ingredient("B", "B", 3), ingredient("A", "A", 20));
        List<Ingredient> whole = List.of(ingredient("A", "A", 148), ingredient("B", "B", 3));
        RecipeCost.Prices prices = table(Map.of("A", new long[] {7, 6}, "B", new long[] {900, 800}));
        assertEquals(RecipeCost.compute(new Recipe("X", whole, 1), true, prices).total(), RecipeCost.compute(new Recipe("X", split, 1), true, prices).total());
    }

    @Test
    void thePriceIsAskedOncePerIngredientNotOncePerStack() {
        List<Ingredient> stacks = List.of(ingredient("A", "A", 64), ingredient("A", "A", 64), ingredient("A", "A", 64));
        int[] asked = {0};
        RecipeCost.compute(new Recipe("X", stacks, 1), true, (id, instant) -> {
            asked[0]++;
            return 10L;
        });
        assertEquals(1, asked[0]);
    }

    @Test
    void theOrderIsThatOfTheFirstAppearanceAndTheFirstStackGivesNameAndColour() {
        List<Ingredient> merged = RecipeCost.merged(List.of(
                new Ingredient("A", "First A", "§a", 2),
                new Ingredient("B", "B", "§9", 1),
                new Ingredient("A", "Second A", "§c", 5)));
        assertEquals(2, merged.size());
        assertEquals("First A", merged.get(0).name());
        assertEquals("§a", merged.get(0).colour());
        assertEquals(7, merged.get(0).count());
        assertEquals("B", merged.get(1).name());
    }

    @Test
    void differentIngredientsStaySeparate() {
        List<Ingredient> merged = RecipeCost.merged(List.of(ingredient("A", "Same Name", 1), ingredient("B", "Same Name", 1)));
        assertEquals(2, merged.size(), "same name but a different identifier: two goods");
    }

    @Test
    void withoutAnIdTheNameDecides() {
        List<Ingredient> merged = RecipeCost.merged(List.of(ingredient(null, "Mystery", 2), ingredient(null, "Mystery", 3), ingredient(null, "Other", 1)));
        assertEquals(2, merged.size());
        assertEquals(5, merged.get(0).count());
    }

    @Test
    void aStackWithoutAnIdIsNeverMergedWithOneThatHasAnId() {
        List<Ingredient> merged = RecipeCost.merged(List.of(ingredient("A", "Thing", 1), ingredient(null, "Thing", 1)));
        assertEquals(2, merged.size());
    }

    @Test
    void aCountBelowOneCountsAsOneWhenMerging() {
        List<Ingredient> merged = RecipeCost.merged(List.of(new Ingredient("A", "A", "§a", 0), new Ingredient("A", "A", "§a", -4)));
        assertEquals(1, merged.size());
        assertEquals(2, merged.get(0).count());
    }

    @Test
    void mergingLeavesTheInputAloneAndHandlesNone() {
        List<Ingredient> input = List.of(ingredient("A", "A", 1), ingredient("A", "A", 1));
        RecipeCost.merged(input);
        assertEquals(2, input.size());
        assertEquals(1, input.get(0).count());
        assertTrue(RecipeCost.merged(List.of()).isEmpty());
    }

    @Test
    void withoutAnOpenWindowThereIsNoCost() {
        assertNull(RecipeCost.cost());
        assertFalse(RecipeCost.active());
    }
}
