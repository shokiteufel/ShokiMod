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
        ModConfig.QuickSearchCategory c = new ModConfig().inventory.bazaarAuction.quickSearch;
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
            c.inventory.bazaarAuction.quickSearch.enableBazaar = true;
            assertTrue(FeatureGate.quickSearch());
            c.inventory.bazaarAuction.quickSearch.enableBazaar = false;
            c.inventory.bazaarAuction.quickSearch.enableAuctionHouse = true;
            assertTrue(FeatureGate.quickSearch());
            c.inventory.bazaarAuction.quickSearch.enableAuctionHouse = false;
            assertFalse(FeatureGate.quickSearch());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void itSurvivesSavingAndLoadingWithItsButtons() {
        ModConfig c = new ModConfig();
        c.inventory.bazaarAuction.quickSearch.enableBazaar = true;
        c.inventory.bazaarAuction.quickSearch.maxSuggestions = 4;
        c.inventory.bazaarAuction.quickSearch.bazaarButtons = List.of("Enchanted Bone", "Glowstone Dust");
        c.inventory.bazaarAuction.quickSearch.auctionButtons = List.of("Hyperion");
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.bazaarAuction.quickSearch.enableBazaar);
        assertFalse(again.inventory.bazaarAuction.quickSearch.enableAuctionHouse);
        assertEquals(4, again.inventory.bazaarAuction.quickSearch.maxSuggestions);
        assertEquals(List.of("Enchanted Bone", "Glowstone Dust"), again.inventory.bazaarAuction.quickSearch.bazaarButtons);
        assertEquals(List.of("Hyperion"), again.inventory.bazaarAuction.quickSearch.auctionButtons);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.bazaarAuction.quickSearch);
        assertFalse(loaded.inventory.bazaarAuction.quickSearch.enableBazaar);
        assertEquals(6, loaded.inventory.bazaarAuction.quickSearch.maxSuggestions);
        assertTrue(loaded.inventory.bazaarAuction.quickSearch.bazaarButtons.isEmpty());
    }

    @Test
    void anExplicitNullBlockOrListIsRepairedOnLoading() {
        ModConfig noBlock = ModConfig.GSON.fromJson("{\"inventory\":{\"quickSearch\":null}}", ModConfig.class);
        ModConfig.repairInventory(noBlock);
        assertNotNull(noBlock.inventory.bazaarAuction.quickSearch);

        ModConfig noLists = ModConfig.GSON.fromJson("{\"inventory\":{\"quickSearch\":{\"bazaarButtons\":null,\"auctionButtons\":null}}}", ModConfig.class);
        ModConfig.repairInventory(noLists);
        assertNotNull(noLists.inventory.bazaarAuction.quickSearch.bazaarButtons);
        assertNotNull(noLists.inventory.bazaarAuction.quickSearch.auctionButtons);
    }

    @Test
    void theListsKeepTheRulesOnLoading() {
        // Von Hand bearbeitet: leere Namen, Doppelte, Farbcodes und mehr als sechs
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"quickSearch\":{\"bazaarButtons\":[\"a\",\"A\",\"\",\"§bb\",\"c\",\"d\",\"e\",\"f\",\"g\"]}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertEquals(List.of("a", "b", "c", "d", "e", "f"), loaded.inventory.bazaarAuction.quickSearch.bazaarButtons);
    }

    @Test
    void theSuggestionsAreBroughtIntoTheRangeOnLoading() {
        ModConfig high = ModConfig.GSON.fromJson("{\"inventory\":{\"quickSearch\":{\"maxSuggestions\":99}}}", ModConfig.class);
        ModConfig.repairInventory(high);
        assertEquals(10, high.inventory.bazaarAuction.quickSearch.maxSuggestions, "mehr passt nicht in das Fenster");

        ModConfig low = ModConfig.GSON.fromJson("{\"inventory\":{\"quickSearch\":{\"maxSuggestions\":0}}}", ModConfig.class);
        ModConfig.repairInventory(low);
        assertEquals(1, low.inventory.bazaarAuction.quickSearch.maxSuggestions, "ohne Vorschlaege gaebe es keine Vervollstaendigung");
    }

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.BazaarAuctionCategory.class.getField("quickSearch");
        assertFalse(Update263Scope.categoryFields().contains(field), "Quick search gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.bazaarAuction.quickSearch.enableAuctionHouse = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.quickSearch(), "mit dem 26.3-Schalter aus bleiben die Knoepfe an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.quickSearch());
            c.inventory.bazaarAuction.quickSearch.enableAuctionHouse = false;
            assertFalse(FeatureGate.quickSearch());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
