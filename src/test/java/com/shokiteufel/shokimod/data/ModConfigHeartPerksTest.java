package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Heart perks: off by default, saving and loading, and not a feature of the 26.3 switchover */
class ModConfigHeartPerksTest {

    @Test
    void itIsOffFromTheStartWithHighlightAndLevelButNotTheMaxLevel() {
        ModConfig.HeartPerksCategory c = new ModConfig().inventory.heartPerks;
        assertFalse(c.enabled);
        assertTrue(c.highlight);
        assertTrue(c.level);
        assertFalse(c.maxLevel, "SkyHanni's rule is the default");
        assertFalse(FeatureGate.heartPerks(), "the check in every tick");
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
        assertFalse(Update263Scope.categoryFields().contains(field), "Heart perks does not belong to 26.3: it must not disappear with the switch");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.heartPerks.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.heartPerks(), "with the 26.3 switch off, Heart perks stays on");
            c.update263.enabled = true;
            assertTrue(FeatureGate.heartPerks());
            c.inventory.heartPerks.enabled = false;
            assertFalse(FeatureGate.heartPerks());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
