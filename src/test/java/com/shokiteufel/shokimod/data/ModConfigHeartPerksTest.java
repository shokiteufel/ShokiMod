package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Heart perks: von Haus aus aus, speichern und laden, und keine Funktion der 26.3-Umstellung */
class ModConfigHeartPerksTest {

    @Test
    void itIsOffFromTheStartWithHighlightAndLevelButNotTheMaxLevel() {
        ModConfig.HeartPerksCategory c = new ModConfig().inventory.heartPerks;
        assertFalse(c.enabled);
        assertTrue(c.highlight);
        assertTrue(c.level);
        assertFalse(c.maxLevel, "SkyHannis Regel ist die Vorgabe");
        assertFalse(FeatureGate.heartPerks(), "die Frage in jedem Tick");
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.heartPerks.enabled = true;
        c.inventory.heartPerks.highlight = false;
        c.inventory.heartPerks.level = false;
        c.inventory.heartPerks.maxLevel = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.heartPerks.enabled);
        assertFalse(again.inventory.heartPerks.highlight);
        assertFalse(again.inventory.heartPerks.level);
        assertTrue(again.inventory.heartPerks.maxLevel);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.heartPerks);
        assertFalse(loaded.inventory.heartPerks.enabled);
        assertTrue(loaded.inventory.heartPerks.highlight);
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"heartPerks\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.heartPerks);
        assertEquals(false, loaded.inventory.heartPerks.enabled);
    }

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.InventoryCategory.class.getField("heartPerks");
        assertFalse(Update263Scope.categoryFields().contains(field), "Heart perks gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.heartPerks.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.heartPerks(), "mit dem 26.3-Schalter aus bleibt Heart perks an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.heartPerks());
            c.inventory.heartPerks.enabled = false;
            assertFalse(FeatureGate.heartPerks());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
