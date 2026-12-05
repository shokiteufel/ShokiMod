package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Inventory > Item search: die Taste wird gespeichert und geladen, und eine Datei von vorher bekommt die Vorgabe (keine Taste) */
class ModConfigItemSearchTest {

    @Test
    void theKeySurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.bazaarAuction.itemSearch.searchKey = 75;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertEquals(75, again.inventory.bazaarAuction.itemSearch.searchKey);
    }

    @Test
    void aFileFromBeforeGetsTheCategoryWithoutAKey() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.bazaarAuction.itemSearch);
        assertEquals(-1, loaded.inventory.bazaarAuction.itemSearch.searchKey);
        assertFalse(loaded.inventory.bazaarAuction.itemSearch.hasKey());
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"itemSearch\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.bazaarAuction.itemSearch);
        assertFalse(loaded.inventory.bazaarAuction.itemSearch.hasKey());
    }
}
