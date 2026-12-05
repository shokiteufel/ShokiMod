package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.render.hud.SafariHud;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chocolate Factory stats: von Haus aus aus, speichern und laden, der Kasten im HUD-Editor und keine Funktion der 26.3-Umstellung */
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
        assertEquals(0.02f, c.hudX);
        assertEquals(0.12f, c.hudY);
        assertEquals(1.0f, c.hudScale);
        assertEquals(0.0f, c.hudAlpha, "ohne eigene Wahl kein Untergrund");
        assertFalse(FeatureGate.chocolateFactory(), "die Frage in jedem Tick");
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
        assertFalse(Update263Scope.categoryFields().contains(field), "Chocolate Factory gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.chocolateFactory.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.chocolateFactory(), "mit dem 26.3-Schalter aus bleibt Chocolate Factory an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.chocolateFactory());
            c.inventory.chocolateFactory.enabled = false;
            assertFalse(FeatureGate.chocolateFactory());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxIsABoxOfTheHudEditor() {
        assertFalse(SafariHud.Panel.CHOCOLATE_FACTORY.from263());
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            SafariHud.Panel panel = SafariHud.Panel.CHOCOLATE_FACTORY;
            assertEquals("Chocolate Factory", panel.settingsSearch());
            assertEquals(0.02f, panel.x());
            assertEquals(0.12f, panel.y());
            assertEquals(1.0f, panel.scale());
            assertEquals(0.0f, panel.alpha());
            assertFalse(panel.visible(), "ohne den Schalter steht er nie");

            panel.setPosition(0.6f, 0.2f);
            panel.setScale(2.0f);
            panel.setAlpha(0.5f);
            assertEquals(0.6f, ModConfig.INSTANCE.inventory.chocolateFactory.hudX);
            assertEquals(0.2f, ModConfig.INSTANCE.inventory.chocolateFactory.hudY);
            assertEquals(2.0f, ModConfig.INSTANCE.inventory.chocolateFactory.hudScale);
            assertEquals(0.5f, ModConfig.INSTANCE.inventory.chocolateFactory.hudAlpha);
            panel.setScale(9.0f);
            assertEquals(3.0f, panel.scale(), "die Grenze des Editors");
            panel.setAlpha(7.0f);
            assertEquals(1.0f, panel.alpha());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
