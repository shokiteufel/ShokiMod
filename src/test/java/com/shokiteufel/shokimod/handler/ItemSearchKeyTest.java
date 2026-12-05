package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Die Such-Taste (Inventory > Item search, 28.11.2026): von Haus aus keine Taste, einmal je Druck, und keine Funktion der 26.3-Umstellung */
class ItemSearchKeyTest {

    @AfterEach
    void reset() {
        ModConfig.INSTANCE = new ModConfig();
    }

    // ------------------------------------------------------------------ einmal je Druck

    @Test
    void aSearchStartsOnlyWhenTheKeyGoesDown() {
        assertTrue(ItemSearchKey.pressed(true, false), "gerade gedrueckt");
        assertFalse(ItemSearchKey.pressed(true, true), "gehalten: keine zweite Suche");
        assertFalse(ItemSearchKey.pressed(false, true), "losgelassen");
        assertFalse(ItemSearchKey.pressed(false, false), "nichts gedrueckt");
    }

    // ------------------------------------------------------------------ Einstellung

    @Test
    void thereIsNoKeyFromTheStartSoTheFunctionIsOff() {
        ModConfig c = new ModConfig();
        assertEquals(-1, c.inventory.bazaarAuction.itemSearch.searchKey);
        assertFalse(c.inventory.bazaarAuction.itemSearch.hasKey());
        ModConfig.INSTANCE = c;
        assertFalse(FeatureGate.itemSearch(), "ohne Taste fragt der Tick nach nichts");
    }

    @Test
    void anyRealKeyTurnsItOn() {
        ModConfig c = new ModConfig();
        c.inventory.bazaarAuction.itemSearch.searchKey = 75;
        ModConfig.INSTANCE = c;
        assertTrue(c.inventory.bazaarAuction.itemSearch.hasKey());
        assertTrue(FeatureGate.itemSearch());
    }

    @Test
    void valuesBelowThirtyTwoAreNoKeys() {
        ModConfig c = new ModConfig();
        for (int value : new int[] {-1, 0, 1, 31}) {
            c.inventory.bazaarAuction.itemSearch.searchKey = value;
            assertFalse(c.inventory.bazaarAuction.itemSearch.hasKey(), "Wert " + value);
        }
        c.inventory.bazaarAuction.itemSearch.searchKey = 32;
        assertTrue(c.inventory.bazaarAuction.itemSearch.hasKey());
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        java.lang.reflect.Field field = ModConfig.BazaarAuctionCategory.class.getField("itemSearch");
        assertFalse(com.shokiteufel.shokimod.data.Update263Scope.categoryFields().contains(field), "Item search gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig c = new ModConfig();
        c.inventory.bazaarAuction.itemSearch.searchKey = 75;
        c.update263.enabled = false;
        ModConfig.INSTANCE = c;
        assertTrue(FeatureGate.itemSearch(), "mit dem 26.3-Schalter aus bleibt die Such-Taste an");
        c.update263.enabled = true;
        assertTrue(FeatureGate.itemSearch());
    }
}
