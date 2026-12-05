package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.render.hud.SafariHud;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sack value: von Haus aus aus, speichern und laden, und - das Wichtige - keine Funktion der 26.3-Umstellung */
class ModConfigSackValueTest {

    @Test
    void itIsOffFromTheStartWithTheChosenDefaults() {
        ModConfig.SackValueCategory c = new ModConfig().inventory.sacks.sackValue;
        assertFalse(c.enabled, "neue Funktionen sind von Haus aus aus");
        assertEquals(ModConfig.SackValueMode.INSTANT_SELL, c.mode);
        assertEquals(10, c.entries, "Top 10");
        assertEquals(ModConfig.ShopValuePosition.LEFT_OF_WINDOW, c.position);
    }

    @Test
    void theModeHasLabelsAndSwitchesToTheOther() {
        assertEquals("Insta Sell", ModConfig.SackValueMode.INSTANT_SELL.toString());
        assertEquals("Sell Order", ModConfig.SackValueMode.SELL_ORDER.toString());
        assertEquals(ModConfig.SackValueMode.SELL_ORDER, ModConfig.SackValueMode.INSTANT_SELL.other());
        assertEquals(ModConfig.SackValueMode.INSTANT_SELL, ModConfig.SackValueMode.SELL_ORDER.other());
    }

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.sacks.sackValue.enabled = true;
        c.inventory.sacks.sackValue.mode = ModConfig.SackValueMode.SELL_ORDER;
        c.inventory.sacks.sackValue.entries = 6;
        c.inventory.sacks.sackValue.position = ModConfig.ShopValuePosition.HUD_EDITOR;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.sacks.sackValue.enabled);
        assertEquals(ModConfig.SackValueMode.SELL_ORDER, again.inventory.sacks.sackValue.mode);
        assertEquals(6, again.inventory.sacks.sackValue.entries);
        assertEquals(ModConfig.ShopValuePosition.HUD_EDITOR, again.inventory.sacks.sackValue.position);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.sacks.sackValue);
        assertFalse(loaded.inventory.sacks.sackValue.enabled);
        assertEquals(ModConfig.SackValueMode.INSTANT_SELL, loaded.inventory.sacks.sackValue.mode);
        assertEquals(10, loaded.inventory.sacks.sackValue.entries);
    }

    @Test
    void anExplicitNullBlockOrValueIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"sackValue\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.sacks.sackValue);

        ModConfig second = ModConfig.GSON.fromJson("{\"inventory\":{\"sackValue\":{\"mode\":null,\"position\":null}}}", ModConfig.class);
        ModConfig.repairInventory(second);
        assertEquals(ModConfig.SackValueMode.INSTANT_SELL, second.inventory.sacks.sackValue.mode);
        assertEquals(ModConfig.ShopValuePosition.LEFT_OF_WINDOW, second.inventory.sacks.sackValue.position);
    }

    @Test
    void theNumberOfEntriesStaysBetweenThreeAndTwenty() {
        ModConfig c = new ModConfig();
        c.inventory.sacks.sackValue.entries = 0;
        ModConfig.repairInventory(c);
        assertEquals(3, c.inventory.sacks.sackValue.entries);
        c.inventory.sacks.sackValue.entries = 99;
        ModConfig.repairInventory(c);
        assertEquals(20, c.inventory.sacks.sackValue.entries);
        c.inventory.sacks.sackValue.entries = 7;
        ModConfig.repairInventory(c);
        assertEquals(7, c.inventory.sacks.sackValue.entries);
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.SacksCategory.class.getField("sackValue");
        assertFalse(Update263Scope.categoryFields().contains(field), "Sack value gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.sacks.sackValue.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.sackValue(), "mit dem 26.3-Schalter aus bleibt Sack value an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.sackValue());
            c.inventory.sacks.sackValue.enabled = false;
            assertFalse(FeatureGate.sackValue());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxIsNoBoxOfThe263Functions() {
        assertFalse(SafariHud.Panel.SACK_VALUE.from263());
    }

    @Test
    void theBoxCarriesItsOwnPositionAndSize() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            SafariHud.Panel panel = SafariHud.Panel.SACK_VALUE;
            panel.setPosition(0.3f, 0.4f);
            panel.setScale(1.5f);
            panel.setAlpha(0.5f);
            assertEquals(0.3f, ModConfig.INSTANCE.inventory.sacks.sackValue.hudX);
            assertEquals(0.4f, ModConfig.INSTANCE.inventory.sacks.sackValue.hudY);
            assertEquals(1.5f, panel.scale());
            assertEquals(0.5f, panel.alpha());
            assertEquals(0.3f, panel.x());
            assertEquals(0.4f, panel.y());
            assertEquals("Sack value", panel.settingsSearch());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxIsNotVisibleWhileTheSwitchIsOff() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(SafariHud.Panel.SACK_VALUE.visible());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
