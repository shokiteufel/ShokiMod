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

/** Der Kasten von Recipe cost: was in ihm steht, wo er steht und wo der Knopf sitzt */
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

    // ------------------------------------------------------------------ Zeilen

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
        assertEquals("32k+?", entries.get(2).value(), "eine zu kleine Zahl wird nicht als die ganze ausgegeben");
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
        assertEquals("", last.value(), "ohne Wert: eine gewoehnliche Textzeile");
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

    // ------------------------------------------------------------------ Knopf

    @Test
    void theButtonIsOnlyTheModeWordInTheTitle() {
        // "Craft cost  " ist 60 breit, "Insta Buy" 45: der Knopf geht von 60 bis 105
        assertFalse(RecipeCostHud.onButton(0, 60, 45), "auf dem Titel");
        assertFalse(RecipeCostHud.onButton(59.9, 60, 45), "gerade davor");
        assertTrue(RecipeCostHud.onButton(60, 60, 45), "der Anfang des Knopfs");
        assertTrue(RecipeCostHud.onButton(104.9, 60, 45), "das Ende des Knopfs");
        assertFalse(RecipeCostHud.onButton(105, 60, 45), "gerade dahinter");
        assertFalse(RecipeCostHud.onButton(-3, 60, 45), "links vom Kasten");
    }

    // ------------------------------------------------------------------ Klick auf den Namen einer Zutat (suchen)

    @Test
    void theRowsAfterTheTitleBelongToTheIngredientsInOrder() {
        // Zeile 0 ist die Überschrift, 1 bis n die Zutaten, danach die Summe
        assertEquals(-1, RecipeCostHud.ingredientRow(0, 3), "die Ueberschrift ist keine Zutat");
        assertEquals(0, RecipeCostHud.ingredientRow(1, 3));
        assertEquals(2, RecipeCostHud.ingredientRow(3, 3), "die letzte Zutat");
        assertEquals(-1, RecipeCostHud.ingredientRow(4, 3), "die Zeile der Summe ist keine Zutat");
        assertEquals(-1, RecipeCostHud.ingredientRow(-1, 3));
        assertEquals(-1, RecipeCostHud.ingredientRow(1, 0), "ohne Zutaten nichts");
    }

    @Test
    void onlyTheNameOnTheLeftIsClickableNotThePrice() {
        // Der Text links ist 90 breit: Menge und Name
        assertTrue(RecipeCostHud.onName(0, 90));
        assertTrue(RecipeCostHud.onName(89.9, 90));
        assertFalse(RecipeCostHud.onName(90, 90), "dahinter beginnt der Leerraum bis zum Preis");
        assertFalse(RecipeCostHud.onName(150, 90), "der Preis rechts");
        assertFalse(RecipeCostHud.onName(-0.1, 90), "links vom Text");
    }

    @Test
    void theLabelHasTheAmountInGreyAndTheNameInItsColour() {
        assertEquals("§7512x §r§9Agarimoo Tongue", RecipeCostHud.labelOf(new RecipeCost.Ingredient("AGARIMOO_TONGUE", "Agarimoo Tongue", "§9", 512)));
    }

    @Test
    void theLinesAndTheirClicksUseTheSameText() {
        RecipeCost.Ingredient ingredient = ingredient("Enchanted Ice", "§a", 16);
        RecipeCost.Cost cost = new RecipeCost.Cost(List.of(new RecipeCost.Line(ingredient, 2_000, 32_000)), 32_000, true, 1);
        assertEquals(RecipeCostHud.labelOf(ingredient), RecipeCostHud.entries(cost, false).get(0).label(), "der Klick misst genau den Text, der in der Zeile steht");
    }

    // ------------------------------------------------------------------ Lage

    @Test
    void aBoxThatFitsAboveSitsInTheMiddleAboveTheWindow() {
        // Fenster 176 breit bei x=100, Oberkante y=80; der Kasten 120 x 60 passt in die 74 Punkte darüber (80 - 4 Abstand - 2 Rand)
        Placement placed = RecipeCostHud.place(100, 80, 176, 400, 120, 60, 1.0f);
        assertEquals(1.0f, placed.scale());
        assertEquals(128, placed.x(), "100 + (176 - 120) / 2: in der Mitte");
        assertEquals(16, placed.y(), "80 - 4 - 60: dicht ueber dem Fenster");
    }

    @Test
    void aBoxThatIsTooTallIsShrunkToTheRoomAbove() {
        // 100 hoch, 74 Platz: 0,74 - das ist mehr als der Mindestanteil 0,6
        Placement placed = RecipeCostHud.place(100, 80, 176, 400, 120, 100, 1.0f);
        assertEquals(0.74f, placed.scale(), 1e-5f);
        assertEquals(2, placed.y(), "die Oberkante des Kastens liegt am Rand, die Unterkante 4 Punkte ueber dem Fenster");
        // 120 * 0,74 = 88,8: gerundet 89 breit, in der Mitte über dem Fenster
        assertEquals(100 + (176 - 89) / 2, placed.x());
    }

    @Test
    void aBoxThatWouldBecomeTooSmallAboveMovesToTheLeftOfTheWindow() {
        // 148 hoch, 74 Platz: nur 0,5 - unter dem Mindestanteil. Links vom Fenster: 100 - 42 - 2 = 56 Platz bei 120 Breite
        Placement placed = RecipeCostHud.place(100, 80, 176, 400, 120, 148, 1.0f);
        assertEquals(56f / 120f, placed.scale(), 1e-5f);
        assertEquals(2, placed.x(), "bis an den Rand: 100 - 56 - 42 = 2");
        assertEquals(80, placed.y(), "mit der Oberkante des Fensters");
    }

    @Test
    void withNoRoomAboveAtAllTheBoxGoesLeft() {
        Placement placed = RecipeCostHud.place(200, 5, 176, 600, 100, 40, 1.0f);
        assertEquals(1.0f, placed.scale(), "links ist genug Platz");
        assertEquals(200 - 100 - 42, placed.x());
        assertEquals(5, placed.y());
    }

    @Test
    void theBoxNeverLeavesTheScreenSideways() {
        // Ein breiter Kasten über einem Fenster am linken Rand: die Mitte läge bei -62
        assertEquals(2, RecipeCostHud.place(0, 80, 176, 400, 300, 40, 1.0f).x(), "links bleibt der Rand");
        // und am rechten Rand
        Placement right = RecipeCostHud.place(380, 80, 176, 400, 300, 40, 1.0f);
        assertEquals(400 - 300 - 2, right.x(), "rechts bleibt der Rand");
    }

    @Test
    void aBoxIsNeverMadeBiggerThanChosenNorShrunkBelowTheMinimumOfTheSideRoom() {
        // Wer ohnehin klein gewählt hat (0,4 liegt unter dem Mindestanteil 0,6): passt er in die Höhe, bleibt es 0,4
        assertEquals(0.4f, RecipeCostHud.place(100, 80, 176, 400, 50, 30, 0.4f).scale(), 1e-6f);
        // Links geht es nie unter 0,35, auch wenn der Platz noch kleiner ist
        assertEquals(0.35f, RecipeCostHud.place(45, 5, 176, 400, 1000, 500, 1.0f).scale(), 1e-6f);
    }

    @Test
    void anEmptyBoxIsPlacedWithoutDividingByZero() {
        Placement placed = RecipeCostHud.place(100, 80, 176, 400, 0, 0, 1.0f);
        assertEquals(1.0f, placed.scale());
    }

    // ------------------------------------------------------------------ Wann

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
