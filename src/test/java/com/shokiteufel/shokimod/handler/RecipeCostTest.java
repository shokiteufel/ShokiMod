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
 * Recipe cost (28.11.2026, Wunsch des Users: "ueber dem Craft-Fenster die Craft-Kosten, mit einem Knopf fuer Insta Buy oder Buy Order, fuer alle Crafts"): die Rechnung und das
 * Erkennen des Rezept-Fensters. Das Lesen des Fensters selbst und die Preise vom Basar brauchen das Spiel.
 */
class RecipeCostTest {

    private static Ingredient ingredient(String id, String name, int count) {
        return new Ingredient(id, name, "§a", count);
    }

    /** Preise aus einer Tabelle: je Kennung {Insta Buy, Buy Order} */
    private static RecipeCost.Prices table(Map<String, long[]> prices) {
        return (id, instant) -> {
            long[] pair = prices.get(id);
            return pair == null ? 0L : pair[instant ? 0 : 1];
        };
    }

    // ------------------------------------------------------------------ die Plaetze

    @Test
    void theIngredientsSitInTheThreeByThreeGridOfTheSixRowWindow() {
        // Zeile 1-3, Spalte 1-3 eines Fensters mit neun Spalten: Platz = Zeile * 9 + Spalte
        assertArrayEquals(new int[] {10, 11, 12, 19, 20, 21, 28, 29, 30}, RecipeCost.GRID);
        assertEquals(23, RecipeCost.TABLE_SLOT, "der Handwerkstisch: Zeile 2, Spalte 5 (Bild des Users)");
        assertEquals(25, RecipeCost.RESULT_SLOT, "das Ergebnis: Zeile 2, Spalte 7");
        assertEquals(54, RecipeCost.WINDOW_SLOTS);
    }

    // ------------------------------------------------------------------ Erkennen

    @Test
    void aRecipeWindowHasSixRowsATableAResultAndAtLeastOneIngredient() {
        assertTrue(RecipeCost.isRecipeWindow(54, true, true, 5), "das Fenster aus dem Bild: fuenf Zutaten");
        assertTrue(RecipeCost.isRecipeWindow(54, true, true, 1));
        assertTrue(RecipeCost.isRecipeWindow(54, true, true, 9));
    }

    @Test
    void anythingElseIsNoRecipeWindow() {
        assertFalse(RecipeCost.isRecipeWindow(27, true, true, 5), "ein kleineres Fenster (drei Reihen)");
        assertFalse(RecipeCost.isRecipeWindow(54, false, true, 5), "auf Platz 23 liegt kein Handwerkstisch - etwa im Handwerks-Fenster 'Craft Item', wo dort das Ergebnis liegt");
        assertFalse(RecipeCost.isRecipeWindow(54, true, false, 5), "kein Ergebnis");
        assertFalse(RecipeCost.isRecipeWindow(54, true, true, 0), "keine Zutat");
    }

    // ------------------------------------------------------------------ Rechnen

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
        assertEquals(1_200, RecipeCost.compute(recipe, true, prices).total(), "Insta Buy: das Mittel der Angebote");
        assertEquals(1_000, RecipeCost.compute(recipe, false, prices).total(), "Buy Order: das hoechste Gebot");
    }

    @Test
    void anIngredientWithoutAPriceIsLeftOutAndMakesTheTotalIncomplete() {
        Recipe recipe = new Recipe("X", List.of(ingredient("A", "A", 2), ingredient("RARE", "Rare", 1)), 1);
        Cost cost = RecipeCost.compute(recipe, true, table(Map.of("A", new long[] {50, 40})));
        assertEquals(100, cost.total(), "nur was einen Preis hat, zaehlt");
        assertFalse(cost.complete(), "ein Fragezeichen muss dranstehen");
        assertFalse(cost.lines().get(1).priced());
        assertEquals(0, cost.lines().get(1).total());
    }

    @Test
    void anIngredientWithoutAnIdHasNoPrice() {
        Recipe recipe = new Recipe("X", List.of(ingredient(null, "Mystery", 3)), 1);
        Cost cost = RecipeCost.compute(recipe, true, (id, instant) -> {
            throw new AssertionError("ohne Kennung wird nicht nach einem Preis gefragt");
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
        assertEquals(253, cost.perItem(), "1010 / 4 = 252,5: lieber einen Coin zu viel");
        Cost single = RecipeCost.compute(new Recipe("X", List.of(ingredient("A", "A", 10)), 1), true, table(Map.of("A", new long[] {101, 100})));
        assertEquals(1_010, single.perItem());
    }

    @Test
    void aYieldBelowOneIsTakenAsOne() {
        Recipe recipe = new Recipe("X", List.of(ingredient("A", "A", 1)), 0);
        assertEquals(1, RecipeCost.compute(recipe, true, table(Map.of("A", new long[] {5, 4}))).yield());
    }

    @Test
    void withoutAnOpenWindowThereIsNoCost() {
        assertNull(RecipeCost.cost());
        assertFalse(RecipeCost.active());
    }
}
