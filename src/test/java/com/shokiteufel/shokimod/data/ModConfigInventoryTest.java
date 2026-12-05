package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Inventory (2.4.13): von Haus aus aus, speichern und laden, eine Datei von vorher. */
class ModConfigInventoryTest {

    @Test
    void everythingIsOffFromTheStart() {
        ModConfig c = new ModConfig();
        assertFalse(c.inventory.bazaarAuction.auctions.autoCopyUnderbid);
        assertEquals(-1, c.inventory.bazaarAuction.auctions.copyUnderbidKey);
    }

    @Test
    void theBazaarHelpersAreOffFromTheStart() {
        ModConfig.BazaarHelpersCategory b = new ModConfig().inventory.bazaarAuction.bazaar;
        assertFalse(b.purchaseHelper);
        assertFalse(b.orderHelper);
        assertFalse(b.bestSellMethod);
        assertFalse(b.cancelledBuyOrderClipboard);
        assertFalse(b.orderPrices);
        assertFalse(b.orderIcons);
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.bazaarAuction.bazaar.orderPrices = true;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.bazaarHelpers(), "auch die Preiszeilen allein brauchen den Ort");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theOrderIconsAloneTurnTheBazaarWindowReadingOn() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            ModConfig.INSTANCE = c;
            assertFalse(FeatureGate.bazaarHelpers());
            c.inventory.bazaarAuction.bazaar.orderIcons = true;
            assertTrue(FeatureGate.bazaarHelpers(), "Order icons allein lesen das Fenster");
            c.update263.enabled = false;
            assertFalse(FeatureGate.bazaarHelpers(), "mit dem 26.3-Schalter aus nicht");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBazaarChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.bazaarAuction.bazaar.orderHelper = true;
        c.inventory.bazaarAuction.bazaar.hudScale = 1.5f;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.bazaarAuction.bazaar.orderHelper);
        assertEquals(1.5f, again.inventory.bazaarAuction.bazaar.hudScale);
        assertFalse(again.inventory.bazaarAuction.bazaar.purchaseHelper);
    }

    @Test
    void aFileFromBeforeTheBazaarGetsIt() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.bazaarAuction.bazaar);
    }

    @Test
    void aKeyBelowThirtyTwoIsNoKey() {
        ModConfig c = new ModConfig();
        c.inventory.bazaarAuction.auctions.copyUnderbidKey = 5;
        assertFalse(c.inventory.bazaarAuction.auctions.hasCopyKey());
        c.inventory.bazaarAuction.auctions.copyUnderbidKey = 75;
        assertTrue(c.inventory.bazaarAuction.auctions.hasCopyKey());
    }

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.bazaarAuction.auctions.autoCopyUnderbid = true;
        c.inventory.bazaarAuction.auctions.copyUnderbidKey = 75;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.bazaarAuction.auctions.autoCopyUnderbid);
        assertEquals(75, again.inventory.bazaarAuction.auctions.copyUnderbidKey);
    }

    @Test
    void aFileWithoutTheNewPartsGetsThemOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":null}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory);
        assertNotNull(loaded.inventory.bazaarAuction.auctions);
        ModConfig second = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":null}}", ModConfig.class);
        ModConfig.repairInventory(second);
        assertNotNull(second.inventory.bazaarAuction.auctions);
    }
}
