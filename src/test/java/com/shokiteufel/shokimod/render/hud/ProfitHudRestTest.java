package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.handler.ProfitTracker;
import com.shokiteufel.shokimod.render.hud.ProfitHud.RestLine;
import com.shokiteufel.shokimod.util.ItemValue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Profit tracker: der Wert hinter "+N more" und die Zeilen des Tooltips darueber (Wunsch des Users, 4.12., Bild des Kastens mit "+130 more": "bei +x Other noch den Wert der Other Items auflisten,
 * und wenn man das Inventar aufhat und drueberhovert, soll aufgelistet werden, welche Items mit welchem Wert"). Das Zeichnen braucht das Spiel und ist hier nicht pruefbar.
 */
class ProfitHudRestTest {

    private static ProfitTracker.Row row(String id, String name, long count, double value, boolean priced) {
        return new ProfitTracker.Row(id, name, count, value, priced, null);
    }

    @Test
    void theRestIsWorthTheSumOfItsPricedItems() {
        List<ProfitTracker.Row> rest = List.of(row("A", "Raw Cod", 67_300, 12_400_000.0, true), row("B", "Ink Sac", 4_059, 29_000_000.0, true), row("C", "Mystery", 5, 999_999.0, false));
        assertEquals(41_400_000.0, ProfitHud.restValue(rest), "der Posten ohne Preis zaehlt nicht");
    }

    @Test
    void restValueIsAPlainSumAndTheNegativeRowsNeverReachIt() {
        // restValue summiert nur; die Minusposten kommen erst gar nicht in die Liste (restOf)
        List<ProfitTracker.Row> rest = List.of(row("A", "Raw Cod", 1, 100.0, true), row("BAIT", "Whale Bait", -3, -40.0, true));
        assertEquals(60.0, ProfitHud.restValue(rest));
    }

    @Test
    void theRestLeavesOutTheNegativeRowsAndTheOnesInTheList() {
        // Wie im Bild des Users: zehn in der Liste, danach viele Waren, ganz hinten die verbrauchten Koeder (wertvollste zuerst, die Minusposten am Ende)
        List<ProfitTracker.Row> rows = new ArrayList<>();
        for (int i = 0; i < 60; i++) rows.add(row("ID" + i, "Item " + i, 1, 1_000_000.0 - i, true));
        rows.add(row("WHALE_BAIT", "Whale Bait", -900, -8_000_000.0, true));
        rows.add(row("HOTSPOT_BAIT", "Hotspot Bait", -40, -150_000.0, true));
        List<ProfitTracker.Row> rest = ProfitHud.restOf(rows, 10);
        assertEquals(50, rest.size(), "60 Waren minus die zehn der Liste; die zwei Koeder zaehlen nicht");
        assertEquals("ID10", rest.get(0).itemId());
        assertEquals("ID59", rest.get(49).itemId());
        double expected = 0.0;
        for (int i = 10; i < 60; i++) expected += 1_000_000.0 - i;
        assertEquals(expected, ProfitHud.restValue(rest), "der Wert ist die Summe der Waren darunter, nicht mehr durch die Koeder gedrueckt");
    }

    @Test
    void anUnpricedRowStaysInTheRestAndOnlyAMinusValueLeavesIt() {
        List<ProfitTracker.Row> rows = List.of(row("A", "A", 1, 5.0, true), row("B", "Mystery", 4, 0.0, false), row("C", "Bait", -2, -9.0, true));
        List<ProfitTracker.Row> rest = ProfitHud.restOf(rows, 1);
        assertEquals(1, rest.size());
        assertEquals("B", rest.get(0).itemId());
    }

    @Test
    void theRestIsEmptyWhenNothingIsBeyondTheLimitOrOnlyMinusRowsAre() {
        assertTrue(ProfitHud.restOf(List.of(row("A", "A", 1, 5.0, true)), 10).isEmpty());
        assertTrue(ProfitHud.restOf(List.of(row("A", "A", 1, 5.0, true), row("BAIT", "Bait", -1, -3.0, true)), 1).isEmpty());
        assertTrue(ProfitHud.restOf(null, 10).isEmpty());
        assertEquals(2, ProfitHud.restOf(List.of(row("A", "A", 1, 5.0, true), row("B", "B", 1, 4.0, true)), -3).size(), "eine negative Grenze zaehlt als null");
    }

    @Test
    void nothingIsWorthNothing() {
        assertEquals(0.0, ProfitHud.restValue(List.of()));
        assertEquals(0.0, ProfitHud.restValue(null));
    }

    @Test
    void everyItemOfTheRestGetsALineWithItsAmountAndItsValue() {
        List<ProfitTracker.Row> rest = List.of(row("COD", "Raw Cod", 67_300, 12_400_000.0, true), row("MYSTERY", "Mystery", 5, 0.0, false));
        List<RestLine> lines = ProfitHud.restLines(rest, 25);
        assertEquals(2, lines.size());
        assertTrue(lines.get(0).name().startsWith("Raw Cod x"), lines.get(0).name());
        assertEquals(ItemValue.format(12_400_000.0), lines.get(0).value());
        assertEquals("COD", lines.get(0).itemId());
        assertFalse(lines.get(0).negative());
        assertEquals("?", lines.get(1).value(), "ohne Preis ein Fragezeichen");
    }

    @Test
    void aNegativeValueIsMarkedForRed() {
        List<RestLine> lines = ProfitHud.restLines(List.of(row("BAIT", "Whale Bait", 3, -40.0, true)), 25);
        assertTrue(lines.get(0).negative());
        assertFalse(ProfitHud.restLines(List.of(row("X", "Thing", 1, 5.0, false)), 25).get(0).negative(), "ohne Preis nie rot");
    }

    @Test
    void onlyTheFirstManyAreListedAndTheRestIsCounted() {
        List<ProfitTracker.Row> rest = new ArrayList<>();
        for (int i = 0; i < 30; i++) rest.add(row("ID" + i, "Item " + i, 1, 1000.0 - i, true));
        List<RestLine> lines = ProfitHud.restLines(rest, 25);
        assertEquals(26, lines.size());
        assertEquals("+5 more", lines.get(25).name());
        assertEquals("", lines.get(25).value());
        assertNull(lines.get(25).itemId());
        assertTrue(lines.get(0).name().startsWith("Item 0 x"), "die Reihenfolge der Liste bleibt: die wertvollsten zuerst");
    }

    @Test
    void aListThatFitsHasNoCountLine() {
        List<ProfitTracker.Row> rest = new ArrayList<>();
        for (int i = 0; i < 25; i++) rest.add(row("ID" + i, "Item " + i, 1, 10.0, true));
        assertEquals(25, ProfitHud.restLines(rest, 25).size());
    }

    @Test
    void nothingLeftGivesNoLines() {
        assertTrue(ProfitHud.restLines(List.of(), 25).isEmpty());
        assertTrue(ProfitHud.restLines(null, 25).isEmpty());
    }

    @Test
    void aTooSmallMaximumStillShowsOneItem() {
        List<ProfitTracker.Row> rest = List.of(row("A", "A item", 1, 1.0, true), row("B", "B item", 1, 1.0, true));
        List<RestLine> lines = ProfitHud.restLines(rest, 0);
        assertEquals(2, lines.size());
        assertEquals("+1 more", lines.get(1).name());
    }
}
