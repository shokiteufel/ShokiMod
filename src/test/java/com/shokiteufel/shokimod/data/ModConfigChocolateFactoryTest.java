package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.render.hud.SafariHud;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chocolate Factory stats: off by default, saving and loading, the box in the HUD editor and not a feature of the 26.3 switchover */
class ModConfigChocolateFactoryTest {

    @Test
    void itIsOffFromTheStartWithEveryGroupOn() {
        ModConfig.ChocolateFactoryCategory c = new ModConfig().inventory.chocolateFactory;
        assertFalse(c.enabled);
        assertTrue(c.production);
        assertTrue(c.barn);
        assertTrue(c.timeTower);
        assertTrue(c.leaderboard);
        assertTrue(c.hitman);
        assertTrue(c.iconNumbers, "the numbers on the icons are part of switching it on");
        assertEquals(0.02f, c.hudX);
        assertEquals(0.12f, c.hudY);
        assertEquals(1.0f, c.hudScale);
        assertEquals(0.0f, c.hudAlpha, "no background without an own choice");
        assertFalse(FeatureGate.chocolateFactory(), "the check in every tick");
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        ModConfig.ChocolateFactoryCategory f = c.inventory.chocolateFactory;
        f.enabled = true;
        f.production = false;
        f.barn = false;
        f.timeTower = false;
        f.leaderboard = false;
        f.hitman = false;
        f.iconNumbers = false;
        f.hudX = 0.4f;
        f.hudY = 0.6f;
        f.hudScale = 1.5f;
        f.hudAlpha = 0.5f;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        ModConfig.ChocolateFactoryCategory a = again.inventory.chocolateFactory;
        assertTrue(a.enabled);
        assertFalse(a.production);
        assertFalse(a.barn);
        assertFalse(a.timeTower);
        assertFalse(a.leaderboard);
        assertFalse(a.hitman);
        assertFalse(a.iconNumbers);
        assertEquals(0.4f, a.hudX);
        assertEquals(0.6f, a.hudY);
        assertEquals(1.5f, a.hudScale);
        assertEquals(0.5f, a.hudAlpha);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.chocolateFactory);
        assertFalse(loaded.inventory.chocolateFactory.enabled);
        assertTrue(loaded.inventory.chocolateFactory.hitman);
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"chocolateFactory\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.chocolateFactory);
        assertFalse(loaded.inventory.chocolateFactory.enabled);
    }

    @Test
    void damagedNumbersOfThePositionAreStraightened() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"chocolateFactory\":{\"hudX\":7.0,\"hudY\":-3.0,\"hudScale\":0,\"hudAlpha\":9.0}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        ModConfig.ChocolateFactoryCategory f = loaded.inventory.chocolateFactory;
        assertEquals(1.0f, f.hudX);
        assertEquals(0.0f, f.hudY);
        assertEquals(0.5f, f.hudScale);
        assertEquals(1.0f, f.hudAlpha);
    }

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.InventoryCategory.class.getField("chocolateFactory");
        assertFalse(Update263Scope.categoryFields().contains(field), "Chocolate Factory does not belong to 26.3: it must not disappear with the switch");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.chocolateFactory.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.chocolateFactory(), "with the 26.3 switch off, Chocolate Factory stays on");
            c.update263.enabled = true;
            assertTrue(FeatureGate.chocolateFactory());
            c.inventory.chocolateFactory.enabled = false;
            assertFalse(FeatureGate.chocolateFactory());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxHasAFixedPlaceAndIsNotInTheHudEditor() {
        SafariHud.Panel box = SafariHud.Panel.CHOCOLATE_FACTORY;
        assertFalse(box.from263());
        assertFalse(box.editable(), "the user's request: not in the HUD editor, otherwise it gets cluttered");
        for (SafariHud.Panel panel : SafariHud.Panel.values()) {
            if (panel != box) assertTrue(panel.editable(), panel + " stays in the editor");
        }
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertEquals("Chocolate Factory", box.settingsSearch());
            assertEquals(0.02f, box.x());
            assertEquals(0.12f, box.y());
            assertEquals(1.0f, box.scale());
            assertEquals(0.0f, box.alpha());
            assertFalse(box.visible(), "without the switch it is never shown");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
