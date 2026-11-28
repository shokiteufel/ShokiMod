package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.SackValue;
import com.shokiteufel.shokimod.render.hud.SackValueHud.Entry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Der Kasten von Sack value: was in ihm steht und welche Zeile zu welchem Platz im Sack gehoert */
class SackValueHudTest {

    private static SackValue.Row row(int slot, String name, String colour, long amount, long value) {
        return new SackValue.Row(new SackValue.Stack(slot, name, colour, amount, List.of()), 1.0, value);
    }

    // ------------------------------------------------------------------ Zeilen

    @Test
    void everyStackGetsALineWithItsAmountNameAndValueThenTheTotal() {
        SackValue.Result result = new SackValue.Result(List.of(
                row(10, "Agarimoo Tongue", "§a", 31_441, 32_000),
                row(11, "Sponge", "§9", 12, 6_000)), 38_000, 0, 2);
        List<Entry> entries = SackValueHud.entries(result, false);
        assertEquals(3, entries.size());
        assertEquals("§731,441x §r§aAgarimoo Tongue", entries.get(0).label());
        assertEquals("32k", entries.get(0).value());
        assertEquals(HudColours.GOLD, entries.get(0).valueColour());
        assertEquals(10, entries.get(0).slot());
        assertEquals("§712x §r§9Sponge", entries.get(1).label());
        assertEquals(11, entries.get(1).slot());
        assertEquals("Total value:", entries.get(2).label());
        assertEquals("38k", entries.get(2).value());
        assertEquals(HudColours.GOLD, entries.get(2).valueColour());
        assertEquals(-1, entries.get(2).slot(), "die Summe gehoert zu keinem Platz");
    }

    @Test
    void stacksWithoutAPriceAreSaidAndMarkTheTotalIncomplete() {
        SackValue.Result result = new SackValue.Result(List.of(row(10, "A", "§f", 1, 32_000)), 32_000, 3, 4);
        List<Entry> entries = SackValueHud.entries(result, false);
        assertEquals(3, entries.size());
        assertEquals("32k+?", entries.get(1).value(), "eine zu kleine Zahl wird nicht als die ganze ausgegeben");
        assertEquals(HudColours.YELLOW, entries.get(1).valueColour());
        assertEquals("3 without a price", entries.get(2).label());
        assertEquals(-1, entries.get(2).slot());
    }

    @Test
    void anEmptySackSaysSoAndStillHasATotal() {
        List<Entry> entries = SackValueHud.entries(new SackValue.Result(List.of(), 0, 0, 0), false);
        assertEquals("Nothing stored", entries.get(0).label());
        assertEquals("Total value:", entries.get(1).label());
    }

    @Test
    void whilePricesAreLoadingAHintComesLast() {
        SackValue.Result result = new SackValue.Result(List.of(row(10, "A", "§f", 1, 1_000)), 1_000, 0, 1);
        List<Entry> entries = SackValueHud.entries(result, true);
        assertEquals("Loading prices...", entries.get(entries.size() - 1).label());
        assertFalse(SackValueHud.entries(result, false).stream().anyMatch(e -> e.label().startsWith("Loading")));
    }

    @Test
    void theAmountHasThousandsCommasLikeTheSack() {
        assertEquals("0", SackValueHud.amount(0));
        assertEquals("999", SackValueHud.amount(999));
        assertEquals("31,441", SackValueHud.amount(31_441));
        assertEquals("1,234,567", SackValueHud.amount(1_234_567));
    }

    // ------------------------------------------------------------------ Ueberschrift und Beispiel

    @Test
    void theTitleCarriesTheUnderlinedPriceKind() {
        assertEquals("Sack value  §nInsta Sell§r", SackValueHud.titleText(ModConfig.SackValueMode.INSTANT_SELL));
        assertEquals("Sack value  §nSell Order§r", SackValueHud.titleText(ModConfig.SackValueMode.SELL_ORDER));
    }

    @Test
    void theSampleForTheEditorHasLinesAndATotalOfItsOwn() {
        SackValue.Result sample = SackValueHud.sample();
        assertFalse(sample.rows().isEmpty());
        assertEquals(0, sample.unpriced());
        long sum = 0;
        for (SackValue.Row r : sample.rows()) sum += r.value();
        assertEquals(sum, sample.total(), "das Beispiel rechnet in sich auf");
        assertTrue(SackValueHud.entries(sample, false).size() > sample.rows().size());
    }
}
