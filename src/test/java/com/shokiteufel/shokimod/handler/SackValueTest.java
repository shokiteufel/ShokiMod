package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.SackValue.Result;
import com.shokiteufel.shokimod.handler.SackValue.Stack;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sack value: ob ein Fenster ein Sack ist, wie die Menge gelesen wird und wie die Liste und die Summe entstehen */
class SackValueTest {

    private static Stack stack(int slot, String name, long amount) {
        return new Stack(slot, name, "§f", amount, List.of(name));
    }

    /** Preise je Name, wie ein Test sie vorgibt; was nicht darin steht, hat keinen */
    private static SackValue.Prices prices(Map<String, Double> byName) {
        return ids -> {
            for (String id : ids) {
                Double price = byName.get(id);
                if (price != null) return price;
            }
            return 0;
        };
    }

    // ------------------------------------------------------------------ der Titel

    @Test
    void theTitlesOfSacksAreRecognised() {
        assertTrue(SackValue.isSackTitle("Fishing Sack"));
        assertTrue(SackValue.isSackTitle("Mining Sack"));
        assertTrue(SackValue.isSackTitle("Enchanted Fishing Sack"));
        assertTrue(SackValue.isSackTitle("Fishing Sack (Page 1/2)"));
        assertTrue(SackValue.isSackTitle("  Combat Sack "), "Leerraum am Rand stoert nicht");
    }

    @Test
    void theMenuOfSacksAndOtherWindowsAreNoSacks() {
        assertFalse(SackValue.isSackTitle("Sack of Sacks"), "das Menue, aus dem man einen Sack waehlt");
        assertFalse(SackValue.isSackTitle("Sacks"));
        assertFalse(SackValue.isSackTitle("Bazaar"));
        assertFalse(SackValue.isSackTitle("Craft Item"));
        assertFalse(SackValue.isSackTitle("Backpack"), "\"Sack\" muss ein ganzes Wort sein, nicht der Rest eines anderen");
        assertFalse(SackValue.isSackTitle(""));
        assertFalse(SackValue.isSackTitle(null));
    }

    // ------------------------------------------------------------------ die Menge

    @Test
    void theAmountIsTheFirstNumberOfTheStoredLine() {
        assertEquals(31_441L, SackValue.storedOf(List.of("Fishing Sack", "", "Stored: 31,441/155.2k", "Right-Click for stack!")));
        assertEquals(0L, SackValue.storedOf(List.of("Stored: 0/155.2k")));
        assertEquals(7L, SackValue.storedOf(List.of("Stored: 7/20k")));
        assertEquals(1_234_567L, SackValue.storedOf(List.of("Stored: 1,234,567/2.5M")));
    }

    @Test
    void withoutAStoredLineThereIsNoAmount() {
        assertEquals(-1L, SackValue.storedOf(List.of("Click to open!")));
        assertEquals(-1L, SackValue.storedOf(List.of()));
        assertEquals(-1L, SackValue.storedOf(null));
        assertEquals(-1L, SackValue.storedOf(List.of("Stored: lots")), "keine Zahl: keine Menge");
    }

    @Test
    void anAbsurdNumberIsNoAmountInsteadOfAnError() {
        assertEquals(-1L, SackValue.storedOf(List.of("Stored: 99999999999999999999999/1k")));
    }

    // ------------------------------------------------------------------ die Liste

    @Test
    void theListIsSortedByTheValueOfTheWholeStackTheMostValuableFirst() {
        List<Stack> stacks = List.of(stack(10, "Cheap", 1_000), stack(11, "Rare", 10), stack(12, "Middle", 100));
        // 1 000 * 1 = 1 000; 10 * 500 = 5 000; 100 * 20 = 2 000: nicht der Preis je Stueck entscheidet, sondern der Wert des Postens
        Result result = SackValue.rank(stacks, prices(Map.of("Cheap", 1.0, "Rare", 500.0, "Middle", 20.0)), 10);
        assertEquals(List.of("Rare", "Middle", "Cheap"), result.rows().stream().map(r -> r.stack().name()).toList());
        assertEquals(List.of(5_000L, 2_000L, 1_000L), result.rows().stream().map(SackValue.Row::value).toList());
    }

    @Test
    void theTotalCountsEveryStackEvenThoseBeyondTheListLimit() {
        List<Stack> stacks = new ArrayList<>();
        java.util.Map<String, Double> byName = new java.util.HashMap<>();
        for (int i = 1; i <= 15; i++) {
            stacks.add(stack(i, "Item " + i, 10));
            byName.put("Item " + i, (double) i);
        }
        Result result = SackValue.rank(stacks, prices(byName), 10);
        assertEquals(10, result.rows().size(), "die Liste hat hoechstens so viele Zeilen wie gewuenscht");
        // 10 * (1 + 2 + ... + 15) = 1 200
        assertEquals(1_200L, result.total(), "die Summe gilt fuer den ganzen Sack, nicht nur fuer die Zeilen der Liste");
        assertEquals("Item 15", result.rows().get(0).stack().name());
        assertEquals("Item 6", result.rows().get(9).stack().name());
    }

    @Test
    void aStackWithoutAPriceIsLeftOutOfTheListAndTheTotalButCounted() {
        List<Stack> stacks = List.of(stack(10, "Priced", 10), stack(11, "Unknown", 500));
        Result result = SackValue.rank(stacks, prices(Map.of("Priced", 3.0)), 10);
        assertEquals(1, result.rows().size());
        assertEquals(30L, result.total());
        assertEquals(1, result.unpriced(), "der Kasten sagt, dass die Summe nicht alles enthaelt");
        assertEquals(2, result.stored());
    }

    @Test
    void anEmptyStackCountsForNothingAndIsNotUnpriced() {
        List<Stack> stacks = List.of(stack(10, "Empty", 0), stack(11, "Full", 4));
        Result result = SackValue.rank(stacks, prices(Map.of("Full", 2.5)), 10);
        assertEquals(1, result.rows().size());
        assertEquals(0, result.unpriced(), "ein leerer Posten hat keinen Preis noetig");
        assertEquals(1, result.stored());
        assertEquals(10L, result.total());
    }

    @Test
    void anEmptySackHasNothingStoredAndATotalOfZero() {
        Result result = SackValue.rank(List.of(stack(10, "Empty", 0)), prices(Map.of()), 10);
        assertEquals(0, result.stored());
        assertEquals(0L, result.total());
        assertTrue(result.rows().isEmpty());
    }

    @Test
    void stacksOfTheSameValueKeepAStableOrderByName() {
        List<Stack> stacks = List.of(stack(10, "Beta", 10), stack(11, "Alpha", 10), stack(12, "Gamma", 10));
        Result result = SackValue.rank(stacks, prices(Map.of("Alpha", 1.0, "Beta", 1.0, "Gamma", 1.0)), 10);
        assertEquals(List.of("Alpha", "Beta", "Gamma"), result.rows().stream().map(r -> r.stack().name()).toList(),
                "gleicher Wert: nach dem Namen, damit die Liste nicht von Bild zu Bild wechselt");
    }

    @Test
    void aLimitOfZeroOrLessGivesNoRowsButTheTotal() {
        Result result = SackValue.rank(List.of(stack(10, "A", 10)), prices(Map.of("A", 2.0)), 0);
        assertTrue(result.rows().isEmpty());
        assertEquals(20L, result.total());
        assertTrue(SackValue.rank(List.of(stack(10, "A", 10)), prices(Map.of("A", 2.0)), -3).rows().isEmpty());
    }

    @Test
    void thePriceIsTheOneOfTheFirstIdThatHasOne() {
        // Die Kennungen kommen der Reihe nach; die erste mit einem Preis gilt
        Stack stack = new Stack(10, "Thing", "§f", 10, List.of("NO_PRICE", "HAS_PRICE", "OTHER"));
        Result result = SackValue.rank(List.of(stack), prices(Map.of("HAS_PRICE", 4.0, "OTHER", 99.0)), 10);
        assertEquals(40L, result.total());
    }

    @Test
    void fractionalPricesAreRoundedOnTheValueOfTheWholeStack() {
        // 3 Stueck zu 3,3333 Coins: gerundet wird der Posten, nicht das Stueck
        Result result = SackValue.rank(List.of(stack(10, "A", 3)), prices(Map.of("A", 3.3333)), 10);
        assertEquals(10L, result.total());
    }

    @Test
    void theInputIsNotChanged() {
        List<Stack> stacks = new ArrayList<>(List.of(stack(10, "B", 1), stack(11, "A", 5)));
        List<Stack> copy = List.copyOf(stacks);
        SackValue.rank(stacks, prices(Map.of("A", 1.0, "B", 1.0)), 10);
        assertEquals(copy, stacks);
    }
}
