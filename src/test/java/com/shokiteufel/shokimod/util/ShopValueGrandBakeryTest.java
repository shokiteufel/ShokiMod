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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * NPC Shop Values, Grand Bakery (Wunsch des Users, 6.12., Bild des Fensters "Grand Bakery": "noch ein npc shop fuer value umrechnung Kernels : Coins"): eine Liste, Coins je Kernel.
 * Der Wortlaut der Kostenzeilen im Spiel ist hier nicht gesehen; sie sind nach dem Muster der anderen Haendler gebaut.
 */
class ShopValueGrandBakeryTest {

    private static final Prices PRICES = new Prices() {
        private final Map<String, Double> ids = Map.of("BREAD", 50_000.0, "CAKE", 20_000.0);
        private final Map<String, Double> names = Map.of("Enchanted Wheat", 160.0);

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

    private static List<Row> rank(boolean subtract, Offer... offers) {
        return ShopValue.rank(Currency.KERNEL, List.of(offers), PRICES, subtract, 10);
    }

    @Test
    void theGrandBakeryHasOneListInKernels() {
        assertEquals(List.of(Currency.KERNEL), ShopValue.shopOf("Grand Bakery").currencies());
        assertEquals(List.of(Currency.KERNEL), ShopValue.shopOf("(1/2) Grand Bakery").currencies());
        assertEquals("Grand Bakery", ShopValue.shopOf("§aGrand Bakery").name());
        assertNotNull(ShopValue.shopOf("Grand Bakery"));
    }

    @Test
    void otherWindowsAreNotTheGrandBakery() {
        assertTrue(ShopValue.shopOf("Bakery") == null);
        assertTrue(ShopValue.shopOf("Grand Bakery Recipes") == null);
    }

    @Test
    void theKernelNameMatchesWithAndWithoutPluralAndNothingElse() {
        assertTrue(Currency.KERNEL.matches("Kernel"));
        assertTrue(Currency.KERNEL.matches("Kernels"));
        assertTrue(Currency.KERNEL.matches("§6Kernels"));
        assertTrue(Currency.KERNEL.matches("kernels"));
        assertFalse(Currency.KERNEL.matches("Coins"));
        assertFalse(Currency.KERNEL.matches("Copper"));
        assertFalse(Currency.COPPER.matches("Kernels"));
        assertFalse(Currency.KERNEL.junk());
        assertFalse(Currency.KERNEL.combined());
    }

    @Test
    void theCostLineInKernelsIsRead() {
        assertEquals(List.of(new Cost("Kernels", 100)), ShopValue.readCosts(List.of("Some item", "", "Cost", "100 Kernels", "", "Click to trade!")));
        assertEquals(List.of(new Cost("Kernels", 1_500)), ShopValue.readCosts(List.of("Some item", "", "Cost", "1,500x Kernels", "", "Click to trade!")));
    }

    @Test
    void coinsPerKernelIsTheValueOfTheItemDividedByTheKernels() {
        List<Row> rows = rank(true, offer("Bread", "BREAD", new Cost("Kernels", 100)));
        assertEquals(1, rows.size());
        assertEquals(500.0, rows.get(0).ratio(), 1e-9);
        assertEquals(100L, rows.get(0).cost());
        assertEquals(50_000.0, rows.get(0).total(), 1e-6);
    }

    @Test
    void otherMaterialsComeOffTheValueAndTheBestComesFirst() {
        Offer plain = offer("Bread", "BREAD", new Cost("Kernels", 100));
        Offer withWheat = offer("Cake", "CAKE", new Cost("Kernels", 50), new Cost("Enchanted Wheat", 25));
        List<Row> rows = rank(true, plain, withWheat);
        assertEquals(2, rows.size());
        assertEquals("Bread", rows.get(0).name(), "500 je Kernel vor (20000 - 4000) / 50 = 320");
        assertEquals(320.0, rows.get(1).ratio(), 1e-9);
        assertEquals(400.0, rank(false, withWheat).get(0).ratio(), 1e-9, "ohne Abzug der Rohstoffe");
    }

    @Test
    void anItemWithoutAPriceOrWithoutKernelsIsLeftOut() {
        assertTrue(rank(true, offer("Mystery", "NOPRICE", new Cost("Kernels", 10))).isEmpty(), "ohne Basar-/AH-Preis");
        assertTrue(rank(true, offer("Bread", "BREAD", new Cost("Coins", 1_000))).isEmpty(), "kostet keine Kernels");
        assertTrue(rank(true, offer("Bread", "BREAD", new Cost("Kernels", 10), new Cost("Unknown Stuff", 3))).isEmpty(), "ein Rohstoff ohne Preis laesst sich nicht rechnen");
    }

    @Test
    void theHeadingAndTheLineNameTheKernel() {
        assertEquals("§eCoins per Kernel§f:", ShopValue.heading(Currency.KERNEL));
        Row row = rank(true, offer("Bread", "BREAD", new Cost("Kernels", 100))).get(0);
        String line = ShopValue.line(Currency.KERNEL, row, 1, false);
        assertTrue(line.contains("Bread"), line);
        assertTrue(line.contains("§6100"), "die Menge Kernels in der Farbe der Waehrung: " + line);
    }
}
