package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sack value > Auction House prices: von Haus aus aus, speichern und laden */
class ModConfigSackAuctionTest {

    @Test
    void itIsOffFromTheStart() {
        assertFalse(new ModConfig().inventory.sackValue.auctionPrices);
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.sackValue.auctionPrices = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.sackValue.auctionPrices);
    }

    @Test
    void aFileFromBeforeKeepsItOff() {
        ModConfig old = ModConfig.GSON.fromJson("{\"inventory\":{\"sackValue\":{\"enabled\":true}}}", ModConfig.class);
        assertTrue(old.inventory.sackValue.enabled);
        assertFalse(old.inventory.sackValue.auctionPrices, "eine Datei ohne die Einstellung bleibt bei aus");
    }
}
