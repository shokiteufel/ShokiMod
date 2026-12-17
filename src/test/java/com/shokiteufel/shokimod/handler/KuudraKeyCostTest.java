package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Profit Tracker > Chest key as minus: the cost of a Kuudra key comes from the emissary's shop */
class KuudraKeyCostTest {

    private static final Map<String, String> IDS = Map.of("Enchanted Red Sand", "ENCHANTED_RED_SAND", "Nether Star", "NETHER_STAR");
    /** The description from the user's picture of the Barbarian Shop (18 December) */
    private static final List<String> SHOP = List.of("Used to unlock the reward chest in", "the Infernal Tier of the Kuudra fight.", "", "* Co-op Soulbound *",
            "LEGENDARY", "", "Cost", "2,328,000 Coins", "Enchanted Red Sand x80", "Nether Star x2", "", "Click to trade!");

    @Test
    void theNameTellsTheKey() {
        assertEquals("KUUDRA_INFERNAL_TIER_KEY", KuudraKeyCost.keyId("Infernal Kuudra Key"));
        assertEquals("KUUDRA_TIER_KEY", KuudraKeyCost.keyId("Kuudra Key"));
        assertNull(KuudraKeyCost.keyId("Kuudra Teeth"));
        assertTrue(KuudraKeyCost.isKey("KUUDRA_HOT_TIER_KEY"));
        assertTrue(KuudraKeyCost.isKey("KUUDRA_TIER_KEY"));
        assertFalse(KuudraKeyCost.isKey("DUNGEON_CHEST_KEY"));
    }

    @Test
    void theShopNamesCoinsAndMaterials() {
        Map<String, Integer> cost = KuudraKeyCost.read(SHOP, IDS::get);
        assertEquals(Map.of(KuudraKeyCost.COINS, 2_328_000, "ENCHANTED_RED_SAND", 80, "NETHER_STAR", 2), cost);
        Map<String, Double> prices = Map.of("ENCHANTED_RED_SAND", 50_000.0, "NETHER_STAR", 20_000.0);
        assertEquals(2_328_000 + 80 * 50_000 + 2 * 20_000, KuudraKeyCost.value(cost, id -> prices.getOrDefault(id, -1.0)));
        // Without a price for a material the coins still count
        assertEquals(2_328_000, KuudraKeyCost.value(cost, id -> -1));
    }

    @Test
    void aKeyWithoutACostOrWithAnUnknownMaterialHasNoPrice() {
        assertEquals(Map.of(), KuudraKeyCost.read(SHOP.subList(0, 5), IDS::get));
        assertEquals(Map.of(), KuudraKeyCost.read(SHOP, name -> null));
        assertEquals(-1, KuudraKeyCost.value(Map.of(), id -> 1));
        assertEquals(-1, KuudraKeyCost.value(null, id -> 1));
    }
}
