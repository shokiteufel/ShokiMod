package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Stats tuning: off by default, saving and loading, and not a feature of the 26.3 switchover */
class ModConfigStatsTuningTest {

    @Test
    void itIsOffFromTheStartWithBothNumbersButNoZero() {
        ModConfig.StatsTuningCategory c = new ModConfig().inventory.statsTuning;
        assertFalse(c.enabled);
        assertTrue(c.assigned);
        assertTrue(c.free);
        assertFalse(c.showZero, "Skyblocker's rule is the default");
        assertFalse(FeatureGate.statsTuning(), "the check in every tick");
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.statsTuning.enabled = true;
        c.inventory.statsTuning.assigned = false;
        c.inventory.statsTuning.free = false;
        c.inventory.statsTuning.showZero = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.statsTuning.enabled);
        assertFalse(again.inventory.statsTuning.assigned);
        assertFalse(again.inventory.statsTuning.free);
        assertTrue(again.inventory.statsTuning.showZero);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.statsTuning);
        assertFalse(loaded.inventory.statsTuning.enabled);
        assertTrue(loaded.inventory.statsTuning.assigned);
        assertTrue(loaded.inventory.statsTuning.free);
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"statsTuning\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.statsTuning);
        assertEquals(false, loaded.inventory.statsTuning.enabled);
    }

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.InventoryCategory.class.getField("statsTuning");
        assertFalse(Update263Scope.categoryFields().contains(field), "Stats tuning does not belong to 26.3: it must not disappear with the switch");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.statsTuning.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.statsTuning(), "with the 26.3 switch off, Stats tuning stays on");
            c.update263.enabled = true;
            assertTrue(FeatureGate.statsTuning());
            c.inventory.statsTuning.enabled = false;
            assertFalse(FeatureGate.statsTuning());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
