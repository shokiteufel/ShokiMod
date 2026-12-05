package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Quick search: von Haus aus aus, speichern und laden, die Listen halten die Regeln, und keine Funktion der 26.3-Umstellung */
class ModConfigQuickSearchTest {

    @Test
    void itIsOffFromTheStartWithSixSuggestionsAndNoButtons() {
        ModConfig.QuickSearchCategory c = new ModConfig().inventory.quickSearch;
        assertFalse(c.enableBazaar);
        assertFalse(c.enableAuctionHouse);
        assertEquals(6, c.maxSuggestions);
        assertTrue(c.bazaarButtons.isEmpty());
        assertTrue(c.auctionButtons.isEmpty());
        assertFalse(FeatureGate.quickSearch(), "die Frage in jedem Fenster");
    }

    @Test
    void theGateIsOpenAsSoonAsOnePlaceIsOn() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            ModConfig.INSTANCE = c;
            c.inventory.quickSearch.enableBazaar = true;
            assertTrue(FeatureGate.quickSearch());
            c.inventory.quickSearch.enableBazaar = false;
            c.inventory.quickSearch.enableAuctionHouse = true;
            assertTrue(FeatureGate.quickSearch());
            c.inventory.quickSearch.enableAuctionHouse = false;
            assertFalse(FeatureGate.quickSearch());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void itSurvivesSavingAndLoadingWithItsButtons() {
        ModConfig c = new ModConfig();
        c.inventory.quickSearch.enableBazaar = true;
        c.inventory.quickSearch.maxSuggestions = 4;
        c.inventory.quickSearch.bazaarButtons = List.of("Enchanted Bone", "Glowstone Dust");
        c.inventory.quickSearch.auctionButtons = List.of("Hyperion");
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.quickSearch.enableBazaar);
        assertFalse(again.inventory.quickSearch.enableAuctionHouse);
        assertEquals(4, again.inventory.quickSearch.maxSuggestions);
        assertEquals(List.of("Enchanted Bone", "Glowstone Dust"), again.inventory.quickSearch.bazaarButtons);
        assertEquals(List.of("Hyperion"), again.inventory.quickSearch.auctionButtons);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.quickSearch);
        assertFalse(loaded.inventory.quickSearch.enableBazaar);
        assertEquals(6, loaded.inventory.quickSearch.maxSuggestions);
        assertTrue(loaded.inventory.quickSearch.bazaarButtons.isEmpty());
    }

    @Test
    void anExplicitNullBlockOrListIsRepairedOnLoading() {
        ModConfig noBlock = ModConfig.GSON.fromJson("{\"inventory\":{\"quickSearch\":null}}", ModConfig.class);
        ModConfig.repairInventory(noBlock);
        assertNotNull(noBlock.inventory.quickSearch);

        ModConfig noLists = ModConfig.GSON.fromJson("{\"inventory\":{\"quickSearch\":{\"bazaarButtons\":null,\"auctionButtons\":null}}}", ModConfig.class);
        ModConfig.repairInventory(noLists);
        assertNotNull(noLists.inventory.quickSearch.bazaarButtons);
        assertNotNull(noLists.inventory.quickSearch.auctionButtons);
    }

    @Test
    void theListsKeepTheRulesOnLoading() {
        // Von Hand bearbeitet: leere Namen, Doppelte, Farbcodes und mehr als sechs
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"quickSearch\":{\"bazaarButtons\":[\"a\",\"A\",\"\",\"§bb\",\"c\",\"d\",\"e\",\"f\",\"g\"]}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertEquals(List.of("a", "b", "c", "d", "e", "f"), loaded.inventory.quickSearch.bazaarButtons);
    }

    @Test
    void theSuggestionsAreBroughtIntoTheRangeOnLoading() {
        ModConfig high = ModConfig.GSON.fromJson("{\"inventory\":{\"quickSearch\":{\"maxSuggestions\":99}}}", ModConfig.class);
        ModConfig.repairInventory(high);
        assertEquals(10, high.inventory.quickSearch.maxSuggestions, "mehr passt nicht in das Fenster");

        ModConfig low = ModConfig.GSON.fromJson("{\"inventory\":{\"quickSearch\":{\"maxSuggestions\":0}}}", ModConfig.class);
        ModConfig.repairInventory(low);
        assertEquals(1, low.inventory.quickSearch.maxSuggestions, "ohne Vorschlaege gaebe es keine Vervollstaendigung");
    }

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.InventoryCategory.class.getField("quickSearch");
        assertFalse(Update263Scope.categoryFields().contains(field), "Quick search gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.quickSearch.enableAuctionHouse = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.quickSearch(), "mit dem 26.3-Schalter aus bleiben die Knoepfe an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.quickSearch());
            c.inventory.quickSearch.enableAuctionHouse = false;
            assertFalse(FeatureGate.quickSearch());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
