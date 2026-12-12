package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sack value > Auction House prices: off by default, saving and loading */
class ModConfigSackAuctionTest {

    @Test
    void itIsOffFromTheStart() {
        assertFalse(new ModConfig().inventory.sacks.sackValue.auctionPrices);
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.sacks.sackValue.auctionPrices = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.sacks.sackValue.auctionPrices);
    }

    @Test
    void aFileFromBeforeKeepsItOff() {
        // The file still carries Sack value in the place from before 2.11.9 (inventory.sackValue): on loading it moves into Sacks & storage
        ModConfig old = ModConfig.GSON.fromJson("{\"inventory\":{\"sackValue\":{\"enabled\":true}}}", ModConfig.class);
        ModConfig.migrateInventoryGroups(old);
        assertTrue(old.inventory.sacks.sackValue.enabled);
        assertFalse(old.inventory.sacks.sackValue.auctionPrices, "a file without the setting stays off");
    }
}
