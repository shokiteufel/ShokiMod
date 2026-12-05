package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sack value > Auction House prices: von Haus aus aus, speichern und laden */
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
        // Die Datei traegt Sack value noch an der Stelle von vor 2.11.9 (inventory.sackValue): Es zieht beim Laden in Sacks & storage um
        ModConfig old = ModConfig.GSON.fromJson("{\"inventory\":{\"sackValue\":{\"enabled\":true}}}", ModConfig.class);
        ModConfig.migrateInventoryGroups(old);
        assertTrue(old.inventory.sacks.sackValue.enabled);
        assertFalse(old.inventory.sacks.sackValue.auctionPrices, "eine Datei ohne die Einstellung bleibt bei aus");
    }
}
