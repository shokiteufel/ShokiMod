package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sack overview: von Haus aus aus, speichern und laden, und keine Funktion der 26.3-Umstellung */
class ModConfigSackOverviewTest {

    @Test
    void itIsOffFromTheStartWithInstaSell() {
        ModConfig.SackOverviewCategory c = new ModConfig().inventory.sacks.sackOverview;
        assertFalse(c.enabled);
        assertEquals(ModConfig.SackValueMode.INSTANT_SELL, c.mode);
        assertEquals(10, c.pageSize, "zehn je Seite, wie vorher");
        assertFalse(FeatureGate.sackOverview(), "die Frage in jedem Tick");
        assertTrue(c.markMissing, "die rote Markierung im Menue gilt, sobald die Funktion an ist");
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.sacks.sackOverview.enabled = true;
        c.inventory.sacks.sackOverview.markMissing = false;
        c.inventory.sacks.sackOverview.mode = ModConfig.SackValueMode.SELL_ORDER;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.sacks.sackOverview.enabled);
        assertFalse(again.inventory.sacks.sackOverview.markMissing);
        assertEquals(ModConfig.SackValueMode.SELL_ORDER, again.inventory.sacks.sackOverview.mode);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.sacks.sackOverview);
        assertFalse(loaded.inventory.sacks.sackOverview.enabled);
    }

    @Test
    void anExplicitNullBlockOrValueIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"sackOverview\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.sacks.sackOverview);

        ModConfig second = ModConfig.GSON.fromJson("{\"inventory\":{\"sackOverview\":{\"mode\":null}}}", ModConfig.class);
        ModConfig.repairInventory(second);
        assertEquals(ModConfig.SackValueMode.INSTANT_SELL, second.inventory.sacks.sackOverview.mode);
    }

    @Test
    void theNumberPerPageSurvivesAndIsBroughtIntoTheRange() {
        ModConfig c = new ModConfig();
        c.inventory.sacks.sackOverview.pageSize = 15;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertEquals(15, again.inventory.sacks.sackOverview.pageSize);

        ModConfig low = ModConfig.GSON.fromJson("{\"inventory\":{\"sackOverview\":{\"pageSize\":1}}}", ModConfig.class);
        ModConfig.repairInventory(low);
        assertEquals(5, low.inventory.sacks.sackOverview.pageSize);
        ModConfig high = ModConfig.GSON.fromJson("{\"inventory\":{\"sackOverview\":{\"pageSize\":99}}}", ModConfig.class);
        ModConfig.repairInventory(high);
        assertEquals(20, high.inventory.sacks.sackOverview.pageSize);
        ModConfig old = ModConfig.GSON.fromJson("{\"inventory\":{\"sackOverview\":{\"enabled\":true}}}", ModConfig.class);
        ModConfig.repairInventory(old);
        assertEquals(10, old.inventory.sacks.sackOverview.pageSize, "eine Datei ohne die Zahl bleibt bei zehn");
    }

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.SacksCategory.class.getField("sackOverview");
        assertFalse(Update263Scope.categoryFields().contains(field), "Sack overview gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.sacks.sackOverview.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.sackOverview(), "mit dem 26.3-Schalter aus bleibt Sack overview an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.sackOverview());
            c.inventory.sacks.sackOverview.enabled = false;
            assertFalse(FeatureGate.sackOverview());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
