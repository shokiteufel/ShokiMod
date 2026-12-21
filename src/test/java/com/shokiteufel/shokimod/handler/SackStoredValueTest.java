package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SackStoredValueTest {

    @Test
    void allThreeTotalsUnderTheAmount() {
        assertEquals(List.of("", "§7All §f2,403 §7stored:", "§6Insta Sell: §6353,993,139 coins", "§6Sell Order: §6357,783,872 coins", "§6NPC Sell: §6360,450,000 coins"),
                SackStoredValue.lines(2403, 353_993_139.0, 357_783_871.5, 360_450_000.0));
    }

    @Test
    void aTotalThatDoesNotExistHasNoLine() {
        assertEquals(List.of("", "§7All §f12 §7stored:", "§6NPC Sell: §6600 coins"), SackStoredValue.lines(12, 0, -1, 600));
    }

    @Test
    void nothingWithoutAnyPriceOrWithoutAnAmount() {
        assertTrue(SackStoredValue.lines(12, 0, 0, 0).isEmpty());
        assertTrue(SackStoredValue.lines(0, 5, 5, 5).isEmpty());
    }
}
