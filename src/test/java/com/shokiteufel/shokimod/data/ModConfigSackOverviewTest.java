package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sack overview: off by default, saving and loading, and not a feature of the 26.3 switchover */
class ModConfigSackOverviewTest {

    @Test
    void itIsOffFromTheStartWithInstaSell() {
        ModConfig.SackOverviewCategory c = new ModConfig().inventory.sacks.sackOverview;
        assertFalse(c.enabled);
        assertEquals(ModConfig.SackValueMode.INSTANT_SELL, c.mode);
        assertEquals(10, c.pageSize, "ten per page, as before");
        assertFalse(FeatureGate.sackOverview(), "the check in every tick");
        assertTrue(c.markMissing, "the red marking in the menu applies as soon as the feature is on");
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
        assertEquals(10, old.inventory.sacks.sackOverview.pageSize, "a file without the number stays at ten");
    }

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.SacksCategory.class.getField("sackOverview");
        assertFalse(Update263Scope.categoryFields().contains(field), "Sack overview does not belong to 26.3: it must not disappear with the switch");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.sacks.sackOverview.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.sackOverview(), "with the 26.3 switch off, Sack overview stays on");
            c.update263.enabled = true;
            assertTrue(FeatureGate.sackOverview());
            c.inventory.sacks.sackOverview.enabled = false;
            assertFalse(FeatureGate.sackOverview());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
