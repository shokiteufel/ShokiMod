package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.render.hud.SafariHud;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chest value: von Haus aus aus, speichern und laden, und - das Wichtige - keine Funktion der 26.3-Umstellung */
class ModConfigChestValueTest {

    @Test
    void itIsOffFromTheStartWithTenEntriesNextToTheWindow() {
        ModConfig.ChestValueCategory c = new ModConfig().inventory.sacks.chestValue;
        assertFalse(c.enabled);
        assertEquals(10, c.entries);
        assertEquals(ModConfig.ShopValuePosition.LEFT_OF_WINDOW, c.position);
        assertFalse(FeatureGate.chestValue(), "die Abfrage in jedem Tick");
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.sacks.chestValue.enabled = true;
        c.inventory.sacks.chestValue.entries = 4;
        c.inventory.sacks.chestValue.position = ModConfig.ShopValuePosition.HUD_EDITOR;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.sacks.chestValue.enabled);
        assertEquals(4, again.inventory.sacks.chestValue.entries);
        assertEquals(ModConfig.ShopValuePosition.HUD_EDITOR, again.inventory.sacks.chestValue.position);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.sacks.chestValue);
        assertFalse(loaded.inventory.sacks.chestValue.enabled);
        assertEquals(10, loaded.inventory.sacks.chestValue.entries);
    }

    @Test
    void anExplicitNullBlockOrValueIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"chestValue\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.sacks.chestValue);

        ModConfig second = ModConfig.GSON.fromJson("{\"inventory\":{\"chestValue\":{\"position\":null}}}", ModConfig.class);
        ModConfig.repairInventory(second);
        assertEquals(ModConfig.ShopValuePosition.LEFT_OF_WINDOW, second.inventory.sacks.chestValue.position);
    }

    @Test
    void theNumberOfEntriesIsKeptBetweenZeroAndTwenty() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"chestValue\":{\"entries\":99}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertEquals(20, loaded.inventory.sacks.chestValue.entries);
        ModConfig low = ModConfig.GSON.fromJson("{\"inventory\":{\"chestValue\":{\"entries\":-3}}}", ModConfig.class);
        ModConfig.repairInventory(low);
        assertEquals(0, low.inventory.sacks.chestValue.entries);
        ModConfig zero = ModConfig.GSON.fromJson("{\"inventory\":{\"chestValue\":{\"entries\":0}}}", ModConfig.class);
        ModConfig.repairInventory(zero);
        assertEquals(0, zero.inventory.sacks.chestValue.entries, "0 heisst: nur die Summe");
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.SacksCategory.class.getField("chestValue");
        assertFalse(Update263Scope.categoryFields().contains(field), "Chest value gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.sacks.chestValue.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.chestValue(), "mit dem 26.3-Schalter aus bleibt Chest value an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.chestValue());
            c.inventory.sacks.chestValue.enabled = false;
            assertFalse(FeatureGate.chestValue());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxIsNoBoxOfThe263Functions() {
        assertFalse(SafariHud.Panel.CHEST_VALUE.from263());
    }

    @Test
    void theBoxCarriesItsOwnPositionAndSize() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            SafariHud.Panel panel = SafariHud.Panel.CHEST_VALUE;
            panel.setPosition(0.3f, 0.4f);
            panel.setScale(1.5f);
            panel.setAlpha(0.5f);
            assertEquals(0.3f, ModConfig.INSTANCE.inventory.sacks.chestValue.hudX);
            assertEquals(0.4f, ModConfig.INSTANCE.inventory.sacks.chestValue.hudY);
            assertEquals(1.5f, panel.scale());
            assertEquals(0.5f, panel.alpha());
            assertEquals(0.3f, panel.x());
            assertEquals(0.4f, panel.y());
            assertEquals("Chest value", panel.settingsSearch());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxIsNotVisibleWhileTheSwitchIsOff() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(SafariHud.Panel.CHEST_VALUE.visible());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
