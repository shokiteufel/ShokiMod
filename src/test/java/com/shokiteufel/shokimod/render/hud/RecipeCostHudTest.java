package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.RecipeCost;
import com.shokiteufel.shokimod.render.hud.RecipeCostHud.Entry;
import com.shokiteufel.shokimod.render.hud.RecipeCostHud.Placement;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The box of Recipe cost: what is in it, where it is placed and where the button sits */
class RecipeCostHudTest {

    @Test
    void aPriceFromAnotherSourceSaysSo() {
        RecipeCost.Cost cost = new RecipeCost.Cost(List.of(
                new RecipeCost.Line(ingredient("Enchanted Ink Puddle", "§9", 8), 31_131_840, 249_054_720, com.shokiteufel.shokimod.util.BuyOrderPrice.Via.CRAFT),
                new RecipeCost.Line(ingredient("Rare Thing", "§9", 1), 5_000, 5_000, com.shokiteufel.shokimod.util.BuyOrderPrice.Via.OFFER)),
                249_059_720, true, 1);

        assertTrue(RecipeCostHud.entries(cost, false).get(0).value().endsWith(" §7(craft)"));
        assertTrue(RecipeCostHud.entries(cost, false).get(1).value().endsWith(" §7(instant)"));
    }

    private static RecipeCost.Ingredient ingredient(String name, String colour, int count) {
        return new RecipeCost.Ingredient("ID", name, colour, count);
    }

    // ------------------------------------------------------------------ Lines

    @Test
    void everyIngredientGetsALineWithItsAmountNameAndPriceThenTheTotal() {
        RecipeCost.Cost cost = new RecipeCost.Cost(List.of(
                new RecipeCost.Line(ingredient("Enchanted Ice", "§a", 16), 2_000, 32_000),
                new RecipeCost.Line(ingredient("Enchanted Oak Wood", "§a", 4), 1_500, 6_000)), 38_000, true, 1);
        List<Entry> entries = RecipeCostHud.entries(cost, false);
        assertEquals(3, entries.size());
        assertEquals("§716x §r§aEnchanted Ice", entries.get(0).label());
        assertEquals("32k", entries.get(0).value());
        assertEquals(HudColours.GOLD, entries.get(0).valueColour());
        assertEquals("§74x §r§aEnchanted Oak Wood", entries.get(1).label());
        assertEquals("6k", entries.get(1).value());
        assertEquals("Total:", entries.get(2).label());
        assertEquals("38k", entries.get(2).value());
        assertEquals(HudColours.GOLD, entries.get(2).valueColour());
    }

    @Test
    void anIngredientWithoutAPriceShowsAQuestionMarkInRedAndTheTotalSaysItIsIncomplete() {
        RecipeCost.Cost cost = new RecipeCost.Cost(List.of(
                new RecipeCost.Line(ingredient("Enchanted Ice", "§a", 16), 2_000, 32_000),
                new RecipeCost.Line(ingredient("Rare Thing", "§9", 1), 0, 0)), 32_000, false, 1);
        List<Entry> entries = RecipeCostHud.entries(cost, false);
        assertEquals("?", entries.get(1).value());
        assertEquals(HudColours.RED, entries.get(1).valueColour());
        assertEquals("32k+?", entries.get(2).value(), "a number that is too small is not printed as the whole one");
        assertEquals(HudColours.YELLOW, entries.get(2).valueColour());
    }

    @Test
    void aRecipeThatMakesSeveralAddsThePricePerItem() {
        RecipeCost.Cost cost = new RecipeCost.Cost(List.of(new RecipeCost.Line(ingredient("A", "§f", 10), 101, 1_010)), 1_010, true, 4);
        List<Entry> entries = RecipeCostHud.entries(cost, false);
        assertEquals(3, entries.size());
        assertEquals("Per item (x4):", entries.get(2).label());
        assertEquals("253", entries.get(2).value());
    }

    @Test
    void aSingleResultHasNoPerItemLine() {
        RecipeCost.Cost cost = new RecipeCost.Cost(List.of(new RecipeCost.Line(ingredient("A", "§f", 1), 10, 10)), 10, true, 1);
        assertEquals(2, RecipeCostHud.entries(cost, false).size());
    }

    @Test
    void whilePricesAreLoadingAHintComesLast() {
        RecipeCost.Cost cost = new RecipeCost.Cost(List.of(new RecipeCost.Line(ingredient("A", "§f", 1), 0, 0)), 0, false, 1);
        List<Entry> entries = RecipeCostHud.entries(cost, true);
        Entry last = entries.get(entries.size() - 1);
        assertEquals("Loading prices...", last.label());
        assertEquals("", last.value(), "without a value: an ordinary text line");
        assertEquals(entries.size() - 1, RecipeCostHud.entries(cost, false).size());
    }

    @Test
    void theTitleHasTheUnderlinedModeAsItsButton() {
        assertEquals("Craft cost  §nInsta Buy§r", RecipeCostHud.titleText(ModConfig.RecipeCostMode.INSTANT_BUY));
        assertEquals("Craft cost  §nBuy Order§r", RecipeCostHud.titleText(ModConfig.RecipeCostMode.BUY_ORDER));
    }

    @Test
    void theSampleInTheHudEditorShowsAnUnpricedLineToo() {
        RecipeCost.Cost sample = RecipeCostHud.sample();
        assertEquals(3, sample.lines().size());
        assertFalse(sample.complete());
        assertTrue(sample.lines().stream().anyMatch(line -> !line.priced()));
    }

    // ------------------------------------------------------------------ Button

    @Test
    void theButtonIsOnlyTheModeWordInTheTitle() {
        // "Craft cost  " is 60 wide, "Insta Buy" 45: the button goes from 60 to 105
        assertFalse(RecipeCostHud.onButton(0, 60, 45), "on the title");
        assertFalse(RecipeCostHud.onButton(59.9, 60, 45), "just before it");
        assertTrue(RecipeCostHud.onButton(60, 60, 45), "the start of the button");
        assertTrue(RecipeCostHud.onButton(104.9, 60, 45), "the end of the button");
        assertFalse(RecipeCostHud.onButton(105, 60, 45), "just behind it");
        assertFalse(RecipeCostHud.onButton(-3, 60, 45), "left of the box");
    }

    // ------------------------------------------------------------------ Click on the name of an ingredient (search)

    @Test
    void theRowsAfterTheTitleBelongToTheIngredientsInOrder() {
        // Line 0 is the heading, 1 to n the ingredients, then the total
        assertEquals(-1, RecipeCostHud.ingredientRow(0, 3), "the heading is not an ingredient");
        assertEquals(0, RecipeCostHud.ingredientRow(1, 3));
        assertEquals(2, RecipeCostHud.ingredientRow(3, 3), "the last ingredient");
        assertEquals(-1, RecipeCostHud.ingredientRow(4, 3), "the line of the total is not an ingredient");
        assertEquals(-1, RecipeCostHud.ingredientRow(-1, 3));
        assertEquals(-1, RecipeCostHud.ingredientRow(1, 0), "nothing without ingredients");
    }

    @Test
    void onlyTheNameOnTheLeftIsClickableNotThePrice() {
        // The text on the left is 90 wide: amount and name
        assertTrue(RecipeCostHud.onName(0, 90));
        assertTrue(RecipeCostHud.onName(89.9, 90));
        assertFalse(RecipeCostHud.onName(90, 90), "behind it begins the empty space up to the price");
        assertFalse(RecipeCostHud.onName(150, 90), "the price on the right");
        assertFalse(RecipeCostHud.onName(-0.1, 90), "left of the text");
    }

    @Test
    void theLabelHasTheAmountInGreyAndTheNameInItsColour() {
        assertEquals("§7512x §r§9Agarimoo Tongue", RecipeCostHud.labelOf(new RecipeCost.Ingredient("AGARIMOO_TONGUE", "Agarimoo Tongue", "§9", 512)));
    }

    @Test
    void theLinesAndTheirClicksUseTheSameText() {
        RecipeCost.Ingredient ingredient = ingredient("Enchanted Ice", "§a", 16);
        RecipeCost.Cost cost = new RecipeCost.Cost(List.of(new RecipeCost.Line(ingredient, 2_000, 32_000)), 32_000, true, 1);
        assertEquals(RecipeCostHud.labelOf(ingredient), RecipeCostHud.entries(cost, false).get(0).label(), "the click measures exactly the text that is in the line");
    }

    // ------------------------------------------------------------------ Position

    @Test
    void aBoxThatFitsAboveSitsInTheMiddleAboveTheWindow() {
        // Window 176 wide at x=100, top edge y=80; the box 120 x 60 fits into the 74 pixels above it (80 - 4 spacing - 2 border)
        Placement placed = RecipeCostHud.place(100, 80, 176, 400, 120, 60, 1.0f);
        assertEquals(1.0f, placed.scale());
        assertEquals(128, placed.x(), "100 + (176 - 120) / 2: in the middle");
        assertEquals(16, placed.y(), "80 - 4 - 60: close above the window");
    }

    @Test
    void aBoxThatIsTooTallIsShrunkToTheRoomAbove() {
        // 100 high, 74 space: 0.74 - that is more than the minimum share 0.6
        Placement placed = RecipeCostHud.place(100, 80, 176, 400, 120, 100, 1.0f);
        assertEquals(0.74f, placed.scale(), 1e-5f);
        assertEquals(2, placed.y(), "the top edge of the box is at the border, the bottom edge 4 pixels above the window");
        // 120 * 0.74 = 88.8: rounded 89 wide, in the middle above the window
        assertEquals(100 + (176 - 89) / 2, placed.x());
    }

    @Test
    void aBoxThatWouldBecomeTooSmallAboveMovesToTheLeftOfTheWindow() {
        // 148 high, 74 space: only 0.5 - below the minimum share. Left of the window: 100 - 42 - 2 = 56 space for 120 width
        Placement placed = RecipeCostHud.place(100, 80, 176, 400, 120, 148, 1.0f);
        assertEquals(56f / 120f, placed.scale(), 1e-5f);
        assertEquals(2, placed.x(), "up to the border: 100 - 56 - 42 = 2");
        assertEquals(80, placed.y(), "with the top edge of the window");
    }

    @Test
    void withNoRoomAboveAtAllTheBoxGoesLeft() {
        Placement placed = RecipeCostHud.place(200, 5, 176, 600, 100, 40, 1.0f);
        assertEquals(1.0f, placed.scale(), "there is enough space on the left");
        assertEquals(200 - 100 - 42, placed.x());
        assertEquals(5, placed.y());
    }

    @Test
    void theBoxNeverLeavesTheScreenSideways() {
        // A wide box above a window at the left edge: the middle would be at -62
        assertEquals(2, RecipeCostHud.place(0, 80, 176, 400, 300, 40, 1.0f).x(), "the border stays on the left");
        // and at the right edge
        Placement right = RecipeCostHud.place(380, 80, 176, 400, 300, 40, 1.0f);
        assertEquals(400 - 300 - 2, right.x(), "the border stays on the right");
    }

    @Test
    void aBoxIsNeverMadeBiggerThanChosenNorShrunkBelowTheMinimumOfTheSideRoom() {
        // Whoever has chosen small anyway (0.4 is below the minimum share 0.6): if it fits in height, it stays 0.4
        assertEquals(0.4f, RecipeCostHud.place(100, 80, 176, 400, 50, 30, 0.4f).scale(), 1e-6f);
        // On the left it never goes below 0.35, even if the space is smaller still
        assertEquals(0.35f, RecipeCostHud.place(45, 5, 176, 400, 1000, 500, 1.0f).scale(), 1e-6f);
    }

    @Test
    void anEmptyBoxIsPlacedWithoutDividingByZero() {
        Placement placed = RecipeCostHud.place(100, 80, 176, 400, 0, 0, 1.0f);
        assertEquals(1.0f, placed.scale());
    }

    // ------------------------------------------------------------------ When

    @Test
    void theBoxIsNotShownWhileTheSwitchIsOff() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.enabled);
            assertFalse(RecipeCostHud.shownNow());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxIsNotShownWithTheSwitchOnButNoRecipeWindowOpen() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.bazaarAuction.recipeCost.enabled = true;
            ModConfig.INSTANCE = c;
            assertFalse(RecipeCostHud.shownNow());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
