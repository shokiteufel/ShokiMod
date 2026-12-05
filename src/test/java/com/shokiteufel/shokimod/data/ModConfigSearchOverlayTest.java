package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Search overlay: von Haus aus aus mit je drei Vorschlaegen und Suchen, speichern und laden, und keine Funktion der 26.3-Umstellung */
class ModConfigSearchOverlayTest {

    @Test
    void itIsOffFromTheStartWithThreeSuggestionsAndThreeSearches() {
        ModConfig.SearchOverlayCategory c = new ModConfig().inventory.searchOverlay;
        assertFalse(c.enableBazaar);
        assertFalse(c.enableAuctionHouse);
        assertFalse(c.enableIronmanAuctionHouse);
        assertFalse(c.keepPreviousSearches);
        assertEquals(3, c.maxSuggestions);
        assertEquals(3, c.historyLength);
        assertTrue(c.bazaarHistory.isEmpty());
        assertTrue(c.auctionHistory.isEmpty());
        assertFalse(FeatureGate.searchOverlay(), "die Frage in jedem Schild");
    }

    @Test
    void theGateIsOpenAsSoonAsOnePlaceIsOn() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            ModConfig.INSTANCE = c;
            c.inventory.searchOverlay.enableBazaar = true;
            assertTrue(FeatureGate.searchOverlay());
            c.inventory.searchOverlay.enableBazaar = false;
            c.inventory.searchOverlay.enableAuctionHouse = true;
            assertTrue(FeatureGate.searchOverlay());
            c.inventory.searchOverlay.enableAuctionHouse = false;
            c.inventory.searchOverlay.enableIronmanAuctionHouse = true;
            assertTrue(FeatureGate.searchOverlay());
            c.inventory.searchOverlay.enableIronmanAuctionHouse = false;
            assertFalse(FeatureGate.searchOverlay());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void itSurvivesSavingAndLoadingWithItsHistory() {
        ModConfig c = new ModConfig();
        c.inventory.searchOverlay.enableBazaar = true;
        c.inventory.searchOverlay.keepPreviousSearches = true;
        c.inventory.searchOverlay.maxSuggestions = 6;
        c.inventory.searchOverlay.historyLength = 5;
        c.inventory.searchOverlay.bazaarHistory = List.of("Glowstone", "Enchanted Coal");
        c.inventory.searchOverlay.auctionHistory = List.of("Hyperion");
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.searchOverlay.enableBazaar);
        assertFalse(again.inventory.searchOverlay.enableAuctionHouse);
        assertTrue(again.inventory.searchOverlay.keepPreviousSearches);
        assertEquals(6, again.inventory.searchOverlay.maxSuggestions);
        assertEquals(5, again.inventory.searchOverlay.historyLength);
        assertEquals(List.of("Glowstone", "Enchanted Coal"), again.inventory.searchOverlay.bazaarHistory);
        assertEquals(List.of("Hyperion"), again.inventory.searchOverlay.auctionHistory);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.searchOverlay);
        assertFalse(loaded.inventory.searchOverlay.enableBazaar);
        assertEquals(3, loaded.inventory.searchOverlay.maxSuggestions);
        assertEquals(3, loaded.inventory.searchOverlay.historyLength);
    }

    @Test
    void anExplicitNullBlockOrListIsRepairedOnLoading() {
        ModConfig noBlock = ModConfig.GSON.fromJson("{\"inventory\":{\"searchOverlay\":null}}", ModConfig.class);
        ModConfig.repairInventory(noBlock);
        assertNotNull(noBlock.inventory.searchOverlay);

        ModConfig noLists = ModConfig.GSON.fromJson("{\"inventory\":{\"searchOverlay\":{\"bazaarHistory\":null,\"auctionHistory\":null}}}", ModConfig.class);
        ModConfig.repairInventory(noLists);
        assertNotNull(noLists.inventory.searchOverlay.bazaarHistory);
        assertNotNull(noLists.inventory.searchOverlay.auctionHistory);
    }

    @Test
    void theSuggestionsAndTheHistoryAreBroughtIntoTheRangeOnLoading() {
        ModConfig high = ModConfig.GSON.fromJson("{\"inventory\":{\"searchOverlay\":{\"maxSuggestions\":99,\"historyLength\":99}}}", ModConfig.class);
        ModConfig.repairInventory(high);
        assertEquals(10, high.inventory.searchOverlay.maxSuggestions, "mehr passt nicht in das Fenster");
        assertEquals(10, high.inventory.searchOverlay.historyLength);

        ModConfig low = ModConfig.GSON.fromJson("{\"inventory\":{\"searchOverlay\":{\"maxSuggestions\":-4,\"historyLength\":-1}}}", ModConfig.class);
        ModConfig.repairInventory(low);
        assertEquals(0, low.inventory.searchOverlay.maxSuggestions);
        assertEquals(0, low.inventory.searchOverlay.historyLength);
    }

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.InventoryCategory.class.getField("searchOverlay");
        assertFalse(Update263Scope.categoryFields().contains(field), "Search overlay gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.searchOverlay.enableBazaar = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.searchOverlay(), "mit dem 26.3-Schalter aus bleibt das Fenster an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.searchOverlay());
            c.inventory.searchOverlay.enableBazaar = false;
            assertFalse(FeatureGate.searchOverlay());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
