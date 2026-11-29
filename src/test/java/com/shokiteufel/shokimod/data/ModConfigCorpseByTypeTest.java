package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.data.ModConfig.CorpseItem;
import com.shokiteufel.shokimod.data.ModConfig.CorpseTrackerCategory;
import com.shokiteufel.shokimod.data.ModConfig.CorpseTypeStand;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Corpse tracker: der Stand je Sorte fuer die Reiter des Fensters - speichern, laden, alte und beschaedigte Dateien */
class ModConfigCorpseByTypeTest {

    private static CorpseTrackerCategory loadTracker(String json) {
        ModConfig loaded = ModConfig.GSON.fromJson(json, ModConfig.class);
        CorpseTrackerCategory c = loaded.mining.corpseTracker;
        c.repair();
        return c;
    }

    @Test
    void aFreshTrackerHasNoStandPerKind() {
        assertTrue(new ModConfig().mining.corpseTracker.byType.isEmpty());
    }

    @Test
    void theStandPerKindSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        CorpseTypeStand stand = new CorpseTypeStand();
        stand.corpses = 3;
        stand.keysUsed = 2;
        stand.keysCost = 6_000_000.0;
        stand.keysSaved = 1;
        stand.itemsValue = 1_234_567.0;
        stand.unpriced = 4;
        CorpseItem item = new CorpseItem();
        item.name = "Flawless Onyx Gemstone";
        item.id = "FLAWLESS_ONYX_GEM";
        item.amount = 7L;
        item.value = 3_500_000.0;
        stand.items.put(item.name, item);
        c.mining.corpseTracker.byType.put("UMBER", stand);

        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        CorpseTypeStand back = again.mining.corpseTracker.byType.get("UMBER");
        assertNotNull(back);
        assertEquals(3, back.corpses);
        assertEquals(2, back.keysUsed);
        assertEquals(6_000_000.0, back.keysCost, 1e-6);
        assertEquals(1, back.keysSaved);
        assertEquals(1_234_567.0, back.itemsValue, 1e-6);
        assertEquals(4, back.unpriced);
        assertEquals(7L, back.items.get("Flawless Onyx Gemstone").amount);
        assertEquals(3_500_000.0, back.items.get("Flawless Onyx Gemstone").value, 1e-6);
    }

    @Test
    void aFileFromBeforeTheTabsGetsAnEmptyMapAndKeepsTheTotals() {
        CorpseTrackerCategory c = loadTracker("{\"mining\":{\"corpseTracker\":{\"enabled\":true,\"corpses\":{\"UMBER\":5},\"itemsValue\":1000.0}}}");
        assertNotNull(c.byType);
        assertTrue(c.byType.isEmpty());
        assertTrue(c.enabled);
        assertEquals(5, c.corpses.get("UMBER"));
        assertEquals(1000.0, c.itemsValue, 1e-9);
    }

    @Test
    void anExplicitNullMapIsRepaired() {
        CorpseTrackerCategory c = loadTracker("{\"mining\":{\"corpseTracker\":{\"byType\":null}}}");
        assertNotNull(c.byType);
        assertTrue(c.byType.isEmpty());
    }

    @Test
    void aNullStandIsDroppedAndAStandWithoutItemsGetsAnEmptyMap() {
        CorpseTrackerCategory c = loadTracker("{\"mining\":{\"corpseTracker\":{\"byType\":{\"LAPIS\":null,\"UMBER\":{\"corpses\":2,\"items\":null}}}}}");
        assertFalse(c.byType.containsKey("LAPIS"));
        CorpseTypeStand umber = c.byType.get("UMBER");
        assertNotNull(umber);
        assertEquals(2, umber.corpses);
        assertNotNull(umber.items);
        assertTrue(umber.items.isEmpty());
    }

    @Test
    void aNullWareInAStandIsDropped() {
        CorpseTrackerCategory c = loadTracker("{\"mining\":{\"corpseTracker\":{\"byType\":{\"LAPIS\":{\"items\":{\"Gone\":null}}}}}}");
        assertTrue(c.byType.get("LAPIS").items.isEmpty());
    }

    @Test
    void clearingTheTrackerClearsTheStandPerKindToo() {
        CorpseTrackerCategory c = new ModConfig().mining.corpseTracker;
        c.byType.put("LAPIS", new CorpseTypeStand());
        c.clear();
        assertTrue(c.byType.isEmpty(), "ein Reset darf in den Reitern nichts stehen lassen");
    }
}
