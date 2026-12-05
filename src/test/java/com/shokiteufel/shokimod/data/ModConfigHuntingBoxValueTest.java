package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.render.hud.SafariHud;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hunting Box value: von Haus aus aus, speichern und laden, und - das Wichtige - keine Funktion der 26.3-Umstellung */
class ModConfigHuntingBoxValueTest {

    @Test
    void itIsOffFromTheStartWithTheChosenDefaults() {
        ModConfig.HuntingBoxValueCategory c = new ModConfig().inventory.sacks.huntingBoxValue;
        assertFalse(c.enabled, "neue Funktionen sind von Haus aus aus");
        assertTrue(c.tooltip, "ist die Funktion an, steht der Preis auch in der Beschreibung");
        assertEquals(ModConfig.SackValueMode.INSTANT_SELL, c.mode);
        assertEquals(ModConfig.ShopValuePosition.LEFT_OF_WINDOW, c.position);
    }

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.sacks.huntingBoxValue.enabled = true;
        c.inventory.sacks.huntingBoxValue.tooltip = false;
        c.inventory.sacks.huntingBoxValue.mode = ModConfig.SackValueMode.SELL_ORDER;
        c.inventory.sacks.huntingBoxValue.position = ModConfig.ShopValuePosition.HUD_EDITOR;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.sacks.huntingBoxValue.enabled);
        assertFalse(again.inventory.sacks.huntingBoxValue.tooltip);
        assertEquals(ModConfig.SackValueMode.SELL_ORDER, again.inventory.sacks.huntingBoxValue.mode);
        assertEquals(ModConfig.ShopValuePosition.HUD_EDITOR, again.inventory.sacks.huntingBoxValue.position);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.sacks.huntingBoxValue);
        assertFalse(loaded.inventory.sacks.huntingBoxValue.enabled);
        assertEquals(ModConfig.SackValueMode.INSTANT_SELL, loaded.inventory.sacks.huntingBoxValue.mode);
    }

    @Test
    void anExplicitNullBlockOrValueIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"huntingBoxValue\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.sacks.huntingBoxValue);

        ModConfig second = ModConfig.GSON.fromJson("{\"inventory\":{\"huntingBoxValue\":{\"mode\":null,\"position\":null}}}", ModConfig.class);
        ModConfig.repairInventory(second);
        assertEquals(ModConfig.SackValueMode.INSTANT_SELL, second.inventory.sacks.huntingBoxValue.mode);
        assertEquals(ModConfig.ShopValuePosition.LEFT_OF_WINDOW, second.inventory.sacks.huntingBoxValue.position);
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.SacksCategory.class.getField("huntingBoxValue");
        assertFalse(Update263Scope.categoryFields().contains(field), "Hunting Box value gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.sacks.huntingBoxValue.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.huntingBoxValue(), "mit dem 26.3-Schalter aus bleibt Hunting Box value an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.huntingBoxValue());
            c.inventory.sacks.huntingBoxValue.enabled = false;
            assertFalse(FeatureGate.huntingBoxValue());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxIsNoBoxOfThe263Functions() {
        assertFalse(SafariHud.Panel.HUNTING_BOX_VALUE.from263());
    }

    @Test
    void theBoxCarriesItsOwnPositionAndSize() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            SafariHud.Panel panel = SafariHud.Panel.HUNTING_BOX_VALUE;
            panel.setPosition(0.3f, 0.4f);
            panel.setScale(1.5f);
            panel.setAlpha(0.5f);
            assertEquals(0.3f, ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.hudX);
            assertEquals(0.4f, ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.hudY);
            assertEquals(1.5f, panel.scale());
            assertEquals(0.5f, panel.alpha());
            assertEquals(0.3f, panel.x());
            assertEquals(0.4f, panel.y());
            assertEquals("Hunting Box value", panel.settingsSearch());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxIsNotVisibleWhileTheSwitchIsOff() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(SafariHud.Panel.HUNTING_BOX_VALUE.visible());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
