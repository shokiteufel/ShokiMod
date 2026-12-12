package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The search key (Inventory > Item search, 28.11.2026): no key by default, once per press, and not a feature of the 26.3 transition */
class ItemSearchKeyTest {

    @AfterEach
    void reset() {
        ModConfig.INSTANCE = new ModConfig();
    }

    // ------------------------------------------------------------------ once per press

    @Test
    void aSearchStartsOnlyWhenTheKeyGoesDown() {
        assertTrue(ItemSearchKey.pressed(true, false), "just pressed");
        assertFalse(ItemSearchKey.pressed(true, true), "held: no second search");
        assertFalse(ItemSearchKey.pressed(false, true), "losgelassen");
        assertFalse(ItemSearchKey.pressed(false, false), "nothing pressed");
    }

    // ------------------------------------------------------------------ setting

    @Test
    void thereIsNoKeyFromTheStartSoTheFunctionIsOff() {
        ModConfig c = new ModConfig();
        assertEquals(-1, c.inventory.bazaarAuction.itemSearch.searchKey);
        assertFalse(c.inventory.bazaarAuction.itemSearch.hasKey());
        ModConfig.INSTANCE = c;
        assertFalse(FeatureGate.itemSearch(), "without a key the tick asks for nothing");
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
            assertFalse(c.inventory.bazaarAuction.itemSearch.hasKey(), "value " + value);
        }
        c.inventory.bazaarAuction.itemSearch.searchKey = 32;
        assertTrue(c.inventory.bazaarAuction.itemSearch.hasKey());
    }

    // ------------------------------------------------------------------ not a 26.3 feature

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        java.lang.reflect.Field field = ModConfig.BazaarAuctionCategory.class.getField("itemSearch");
        assertFalse(com.shokiteufel.shokimod.data.Update263Scope.categoryFields().contains(field), "Item search does not belong to 26.3: it must not disappear with the switch");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig c = new ModConfig();
        c.inventory.bazaarAuction.itemSearch.searchKey = 75;
        c.update263.enabled = false;
        ModConfig.INSTANCE = c;
        assertTrue(FeatureGate.itemSearch(), "with the 26.3 switch off the search key stays active");
        c.update263.enabled = true;
        assertTrue(FeatureGate.itemSearch());
    }
}
