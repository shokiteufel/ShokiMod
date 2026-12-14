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
 * NPC Shop Values, Moby (user request, 14.12., picture of the "Moby" window: the price of Glowing Mushrooms should be easier to see): one list, coins per Glowing Mushroom.
 * The wording of the cost lines in the game has not been seen here; they are built after the pattern of the other merchants.
 */
class ShopValueMobyTest {

    private static final Prices PRICES = new Prices() {
        private final Map<String, Double> ids = Map.of("HAT", 64_000.0, "CAP", 320_000.0);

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
            return -1;
        }
    };

    private static Offer offer(String name, String id, Cost... costs) {
        return new Offer(name, "§f", 1, List.of(id), List.of(costs));
    }

    private static List<Row> rank(boolean subtract, Offer... offers) {
        return ShopValue.rank(Currency.GLOWING_MUSHROOM, List.of(offers), PRICES, subtract, 10);
    }

    @Test
    void mobyHasOneListInGlowingMushrooms() {
        assertEquals(List.of(Currency.GLOWING_MUSHROOM), ShopValue.shopOf("Moby").currencies());
        assertTrue(ShopValue.shopOf("Moby Dick") == null);
    }

    @Test
    void theMushroomNameMatchesWithAndWithoutPlural() {
        assertTrue(Currency.GLOWING_MUSHROOM.matches("Glowing Mushroom"));
        assertTrue(Currency.GLOWING_MUSHROOM.matches("§aGlowing Mushrooms"));
        assertFalse(Currency.GLOWING_MUSHROOM.matches("Enchanted Glowing Mushroom"));
        assertFalse(Currency.GLOWING_MUSHROOM.matches("Red Mushroom"));
        assertEquals(1L, Currency.GLOWING_MUSHROOM.unitsOf("Glowing Mushrooms"));
        assertEquals(160L, Currency.GLOWING_MUSHROOM.unitsOf("Enchanted Glowing Mushroom"));
        assertEquals(0L, Currency.GLOWING_MUSHROOM.unitsOf("Coins"));
        assertEquals(0L, Currency.KERNEL.unitsOf("Enchanted Glowing Mushroom"), "only the mushroom has a second form");
    }

    @Test
    void coinsPerMushroomIsTheValueDividedByTheMushrooms() {
        Row row = rank(true, offer("Hat", "HAT", new Cost("Glowing Mushroom", 64))).get(0);
        assertEquals(1_000.0, row.ratio(), 1e-9);
        assertEquals(64L, row.cost());
    }

    @Test
    void anEnchantedMushroomCountsAs160AndIsNotARawMaterial() {
        // No price is known for the enchanted mushroom: as a raw material it would drop the item
        Row row = rank(true, offer("Cap", "CAP", new Cost("Enchanted Glowing Mushroom", 2))).get(0);
        assertEquals(320L, row.cost());
        assertEquals(1_000.0, row.ratio(), 1e-9);
        Row both = rank(true, offer("Cap", "CAP", new Cost("Enchanted Glowing Mushroom", 1), new Cost("Glowing Mushrooms", 160))).get(0);
        assertEquals(320L, both.cost(), "both forms together");
    }

    @Test
    void coinsInTheCostsComeOffTheValue() {
        Row row = rank(true, offer("Hat", "HAT", new Cost("Glowing Mushroom", 64), new Cost("Coins", 32_000))).get(0);
        assertEquals(500.0, row.ratio(), 1e-9);
        assertEquals("§eCoins per Glowing Mushroom§f:", ShopValue.heading(Currency.GLOWING_MUSHROOM));
    }
}
