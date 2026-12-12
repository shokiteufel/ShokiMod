package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.ShopValue.Cost;
import com.shokiteufel.shokimod.util.ShopValue.Currency;
import com.shokiteufel.shokimod.util.ShopValue.Offer;
import com.shokiteufel.shokimod.util.ShopValue.Prices;
import com.shokiteufel.shokimod.util.ShopValue.Row;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * NPC Shop Values, Junker Joel (2.10.18; user request, 5.12.: "prices per Rusty Coin, Busted Belt Buckle and Old Leather Boot, for some items also combined price"): one list per type of junk
 * and a fourth one for pieces that cost several types together. The wording of the cost lines in the game has not been seen here; they are built after the pattern of the other merchants.
 */
class ShopValueJunkerTest {

    private static final Prices PRICES = new Prices() {
        private final Map<String, Double> ids = Map.of("HOOK", 1_000.0, "SINKER", 1_600.0, "RING", 5_000.0, "CAP", 4_000.0, "PLAIN", 600.0);
        private final Map<String, Double> names = Map.of("Enchanted Fig Log", 160.0);

        @Override
        public double valueOfItem(List<String> candidates) {
            for (String id : candidates) {
                Double v = ids.get(id);
                if (v != null) return v;
            }
            return -1;
        }

        @Override
        public double valueOfName(String name) {
            Double v = names.get(name);
            return v == null ? -1 : v;
        }
    };

    private static Offer offer(String name, String id, Cost... costs) {
        return new Offer(name, "§f", 1, List.of(id), List.of(costs));
    }

    private static List<Row> rank(Currency currency, boolean subtract, Offer... offers) {
        return ShopValue.rank(currency, List.of(offers), PRICES, subtract, 10);
    }

    @Test
    void junkerJoelHasOneListPerKindOfJunkAndACombinedOne() {
        assertEquals(List.of(Currency.RUSTY_COIN, Currency.BUSTED_BELT_BUCKLE, Currency.OLD_LEATHER_BOOT, Currency.JUNK_COMBINED), ShopValue.shopOf("Junker Joel").currencies());
        assertEquals(List.of(Currency.RUSTY_COIN, Currency.BUSTED_BELT_BUCKLE, Currency.OLD_LEATHER_BOOT, Currency.JUNK_COMBINED), ShopValue.shopOf("(1/2) Junker Joel").currencies());
        assertEquals("Junker Joel", ShopValue.shopOf("§aJunker Joel").name());
    }

    @Test
    void theJunkNamesMatchWithAndWithoutPluralAndNeverEachOther() {
        assertTrue(Currency.RUSTY_COIN.matches("Rusty Coin"));
        assertTrue(Currency.RUSTY_COIN.matches("Rusty Coins"));
        assertTrue(Currency.BUSTED_BELT_BUCKLE.matches("Busted Belt Buckle"));
        assertTrue(Currency.BUSTED_BELT_BUCKLE.matches("§fBusted Belt Buckles"));
        assertTrue(Currency.OLD_LEATHER_BOOT.matches("Old Leather Boot"));
        assertTrue(Currency.OLD_LEATHER_BOOT.matches("Old Leather Boots"));
        assertFalse(Currency.RUSTY_COIN.matches("Coin"), "the coins are not a type of junk");
        assertFalse(Currency.RUSTY_COIN.matches("Old Leather Boot"));
        assertFalse(Currency.JUNK_COMBINED.matches("Rusty Coin"), "the combined list has no name in the cost lines");
        assertTrue(Currency.RUSTY_COIN.junk());
        assertFalse(Currency.COPPER.junk());
        assertFalse(Currency.JUNK_COMBINED.junk());
        assertTrue(Currency.JUNK_COMBINED.combined());
    }

    @Test
    void theCostLinesOfTwoKindsAreBothRead() {
        List<Cost> costs = ShopValue.readCosts(List.of("Some item", "", "Cost", "5x Rusty Coin", "3 Busted Belt Buckles", "", "Click to trade!"));
        assertEquals(List.of(new Cost("Rusty Coin", 5), new Cost("Busted Belt Buckles", 3)), costs);
    }

    @Test
    void anItemOfOneKindIsInItsOwnListOnly() {
        Offer hook = offer("Junk Hook", "HOOK", new Cost("Rusty Coin", 10));
        List<Row> rusty = rank(Currency.RUSTY_COIN, true, hook);
        assertEquals(1, rusty.size());
        assertEquals(100.0, rusty.get(0).ratio(), 1e-9);
        assertEquals(10L, rusty.get(0).cost());
        assertTrue(rank(Currency.BUSTED_BELT_BUCKLE, true, hook).isEmpty());
        assertTrue(rank(Currency.OLD_LEATHER_BOOT, true, hook).isEmpty());
        assertTrue(rank(Currency.JUNK_COMBINED, true, hook).isEmpty(), "one type alone is not combined");
    }

    @Test
    void anItemOfTwoKindsIsOnlyInTheCombinedListWithTheTotalAmount() {
        Offer sinker = offer("Junk Sinker", "SINKER", new Cost("Rusty Coin", 5), new Cost("Old Leather Boots", 3));
        for (boolean subtract : new boolean[] {true, false}) {
            assertTrue(rank(Currency.RUSTY_COIN, subtract, sinker).isEmpty(), "not in the single lists, even without deducting the raw materials (" + subtract + ")");
            assertTrue(rank(Currency.OLD_LEATHER_BOOT, subtract, sinker).isEmpty());
            List<Row> combined = rank(Currency.JUNK_COMBINED, subtract, sinker);
            assertEquals(1, combined.size());
            assertEquals(8L, combined.get(0).cost(), "five and three pieces of junk");
            assertEquals(200.0, combined.get(0).ratio(), 1e-9, "1,600 coins divided by eight pieces");
            assertEquals(1_600.0, combined.get(0).total(), 1e-9);
        }
    }

    @Test
    void threeKindsAreSummedToo() {
        Offer all = offer("Junk Ring", "RING", new Cost("Rusty Coin", 10), new Cost("Busted Belt Buckle", 10), new Cost("Old Leather Boot", 5));
        List<Row> combined = rank(Currency.JUNK_COMBINED, true, all);
        assertEquals(25L, combined.get(0).cost());
        assertEquals(200.0, combined.get(0).ratio(), 1e-9);
    }

    @Test
    void theSameKindOnTwoLinesIsStillOneKind() {
        Offer split = offer("Junk Hook", "HOOK", new Cost("Rusty Coin", 6), new Cost("Rusty Coin", 4));
        assertEquals(10L, rank(Currency.RUSTY_COIN, true, split).get(0).cost());
        assertTrue(rank(Currency.JUNK_COMBINED, true, split).isEmpty());
    }

    @Test
    void coinsAndMaterialsAreTakenOffInTheCombinedListToo() {
        Offer ring = offer("Junk Ring", "RING", new Cost("Rusty Coin", 5), new Cost("Busted Belt Buckle", 5), new Cost("Coins", 1_000), new Cost("Enchanted Fig Log", 5));
        List<Row> combined = rank(Currency.JUNK_COMBINED, true, ring);
        // 5,000 - 1,000 coins - 5 times 160 = 3,200 divided by 10 pieces
        assertEquals(320.0, combined.get(0).ratio(), 1e-9);
        // Without deduction the full value counts
        assertEquals(500.0, rank(Currency.JUNK_COMBINED, false, ring).get(0).ratio(), 1e-9);
    }

    @Test
    void anotherCurrencyInTheCostsLeavesTheItemOutWhenMaterialsAreTakenOff() {
        Offer odd = offer("Odd Cap", "CAP", new Cost("Rusty Coin", 5), new Cost("Old Leather Boot", 5), new Cost("Copper", 100));
        assertTrue(rank(Currency.JUNK_COMBINED, true, odd).isEmpty(), "Copper has no price in coins");
        assertEquals(1, rank(Currency.JUNK_COMBINED, false, odd).size());
    }

    @Test
    void anItemWithoutAPriceIsNotListed() {
        Offer none = offer("Soulbound Thing", "UNKNOWN", new Cost("Rusty Coin", 5), new Cost("Old Leather Boot", 5));
        assertTrue(rank(Currency.JUNK_COMBINED, true, none).isEmpty());
    }

    @Test
    void theOtherShopsAreNotTouched() {
        // A piece with two currencies in the Fear Mongerer behaves as before: with deduction out, without deduction in both lists
        Offer candy = offer("Candy Thing", "PLAIN", new Cost("Green Candy", 10), new Cost("Purple Candy", 20));
        assertTrue(rank(Currency.GREEN_CANDY, true, candy).isEmpty());
        assertEquals(1, rank(Currency.GREEN_CANDY, false, candy).size());
        assertEquals(1, rank(Currency.PURPLE_CANDY, false, candy).size());
    }

    @Test
    void theCombinedListHasItsHeadingAndShowsTheTotal() {
        assertEquals("§eCoins per Junk (combined)§f:", ShopValue.heading(Currency.JUNK_COMBINED));
        assertEquals("§eCoins per Rusty Coin§f:", ShopValue.heading(Currency.RUSTY_COIN));
        Row row = new Row("Junk Sinker", "§f", 1, 8, 200.0);
        String line = ShopValue.line(Currency.JUNK_COMBINED, row, 1, false);
        assertTrue(line.contains("Junk Sinker"), line);
        assertTrue(line.contains("(§78§7)"), line);
    }
}
