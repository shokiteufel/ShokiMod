package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Search overlay: off by default with three suggestions and searches each, saving and loading, and not a feature of the 26.3 switchover */
class ModConfigSearchOverlayTest {

    @Test
    void itIsOffFromTheStartWithThreeSuggestionsAndThreeSearches() {
        ModConfig.SearchOverlayCategory c = new ModConfig().inventory.bazaarAuction.searchOverlay;
        assertFalse(c.enableBazaar);
        assertFalse(c.enableAuctionHouse);
        assertFalse(c.enableIronmanAuctionHouse);
        assertFalse(c.keepPreviousSearches);
        assertEquals(3, c.maxSuggestions);
        assertEquals(3, c.historyLength);
        assertTrue(c.bazaarHistory.isEmpty());
        assertTrue(c.auctionHistory.isEmpty());
        assertFalse(FeatureGate.searchOverlay(), "the check in every sign");
    }

    @Test
    void theGateIsOpenAsSoonAsOnePlaceIsOn() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            ModConfig.INSTANCE = c;
            c.inventory.bazaarAuction.searchOverlay.enableBazaar = true;
            assertTrue(FeatureGate.searchOverlay());
            c.inventory.bazaarAuction.searchOverlay.enableBazaar = false;
            c.inventory.bazaarAuction.searchOverlay.enableAuctionHouse = true;
            assertTrue(FeatureGate.searchOverlay());
            c.inventory.bazaarAuction.searchOverlay.enableAuctionHouse = false;
            c.inventory.bazaarAuction.searchOverlay.enableIronmanAuctionHouse = true;
            assertTrue(FeatureGate.searchOverlay());
            c.inventory.bazaarAuction.searchOverlay.enableIronmanAuctionHouse = false;
            assertFalse(FeatureGate.searchOverlay());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void itSurvivesSavingAndLoadingWithItsHistory() {
        ModConfig c = new ModConfig();
        c.inventory.bazaarAuction.searchOverlay.enableBazaar = true;
        c.inventory.bazaarAuction.searchOverlay.keepPreviousSearches = true;
        c.inventory.bazaarAuction.searchOverlay.maxSuggestions = 6;
        c.inventory.bazaarAuction.searchOverlay.historyLength = 5;
        c.inventory.bazaarAuction.searchOverlay.bazaarHistory = List.of("Glowstone", "Enchanted Coal");
        c.inventory.bazaarAuction.searchOverlay.auctionHistory = List.of("Hyperion");
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.bazaarAuction.searchOverlay.enableBazaar);
        assertFalse(again.inventory.bazaarAuction.searchOverlay.enableAuctionHouse);
        assertTrue(again.inventory.bazaarAuction.searchOverlay.keepPreviousSearches);
        assertEquals(6, again.inventory.bazaarAuction.searchOverlay.maxSuggestions);
        assertEquals(5, again.inventory.bazaarAuction.searchOverlay.historyLength);
        assertEquals(List.of("Glowstone", "Enchanted Coal"), again.inventory.bazaarAuction.searchOverlay.bazaarHistory);
        assertEquals(List.of("Hyperion"), again.inventory.bazaarAuction.searchOverlay.auctionHistory);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.bazaarAuction.searchOverlay);
        assertFalse(loaded.inventory.bazaarAuction.searchOverlay.enableBazaar);
        assertEquals(3, loaded.inventory.bazaarAuction.searchOverlay.maxSuggestions);
        assertEquals(3, loaded.inventory.bazaarAuction.searchOverlay.historyLength);
    }

    @Test
    void anExplicitNullBlockOrListIsRepairedOnLoading() {
        ModConfig noBlock = ModConfig.GSON.fromJson("{\"inventory\":{\"searchOverlay\":null}}", ModConfig.class);
        ModConfig.repairInventory(noBlock);
        assertNotNull(noBlock.inventory.bazaarAuction.searchOverlay);

        ModConfig noLists = ModConfig.GSON.fromJson("{\"inventory\":{\"searchOverlay\":{\"bazaarHistory\":null,\"auctionHistory\":null}}}", ModConfig.class);
        ModConfig.repairInventory(noLists);
        assertNotNull(noLists.inventory.bazaarAuction.searchOverlay.bazaarHistory);
        assertNotNull(noLists.inventory.bazaarAuction.searchOverlay.auctionHistory);
    }

    @Test
    void theSuggestionsAndTheHistoryAreBroughtIntoTheRangeOnLoading() {
        ModConfig high = ModConfig.GSON.fromJson("{\"inventory\":{\"searchOverlay\":{\"maxSuggestions\":99,\"historyLength\":99}}}", ModConfig.class);
        ModConfig.repairInventory(high);
        assertEquals(10, high.inventory.bazaarAuction.searchOverlay.maxSuggestions, "more does not fit in the window");
        assertEquals(10, high.inventory.bazaarAuction.searchOverlay.historyLength);

        ModConfig low = ModConfig.GSON.fromJson("{\"inventory\":{\"searchOverlay\":{\"maxSuggestions\":-4,\"historyLength\":-1}}}", ModConfig.class);
        ModConfig.repairInventory(low);
        assertEquals(0, low.inventory.bazaarAuction.searchOverlay.maxSuggestions);
        assertEquals(0, low.inventory.bazaarAuction.searchOverlay.historyLength);
    }

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.BazaarAuctionCategory.class.getField("searchOverlay");
        assertFalse(Update263Scope.categoryFields().contains(field), "Search overlay does not belong to 26.3: it must not disappear with the switch");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.bazaarAuction.searchOverlay.enableBazaar = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.searchOverlay(), "with the 26.3 switch off, the window stays on");
            c.update263.enabled = true;
            assertTrue(FeatureGate.searchOverlay());
            c.inventory.bazaarAuction.searchOverlay.enableBazaar = false;
            assertFalse(FeatureGate.searchOverlay());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
