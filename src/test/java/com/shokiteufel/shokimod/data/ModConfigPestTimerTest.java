package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.render.hud.SafariHud;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pest timer: von Haus aus aus, die Zeiten (130 s ohne, 70 s mit dem Perk von Finnegan), speichern und laden, und keine Funktion der 26.3-Umstellung */
class ModConfigPestTimerTest {

    @Test
    void itIsOffFromTheStart() {
        ModConfig.GardenPestTimerCategory c = new ModConfig().garden.pestTimer;
        assertFalse(c.enabled);
        assertFalse(c.alert);
        assertFalse(c.customCooldown);
        assertTrue(c.sound, "kommt eine Warnung, dann mit Ton");
        assertEquals("", c.soundFile);
        assertFalse(FeatureGate.pestTimer(), "das Mitlesen von Chat und Tab-Liste");
    }

    @Test
    void theCustomCooldownIsOneThirtySecondsWithoutAndSeventyWithTheFinneganPerk() {
        ModConfig.GardenPestTimerCategory c = new ModConfig().garden.pestTimer;
        assertEquals(130, c.customCooldownTime);
        assertEquals(70, c.customCooldownTimeFinnegan);
        assertEquals(5, c.warnBefore);
    }

    @Test
    void theBoxOrTheAlertAloneSwitchOnTheReading() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            ModConfig.INSTANCE = c;
            assertFalse(FeatureGate.pestTimer());
            c.garden.pestTimer.enabled = true;
            assertTrue(FeatureGate.pestTimer());
            c.garden.pestTimer.enabled = false;
            c.garden.pestTimer.alert = true;
            assertTrue(FeatureGate.pestTimer());
            c.garden.pestTimer.alert = false;
            c.garden.pestTimer.customCooldown = true;
            assertFalse(FeatureGate.pestTimer(), "der eigene Cooldown allein liest nichts: er gehoert zu Kasten und Warnung");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.garden.pestTimer.enabled = true;
        c.garden.pestTimer.alert = true;
        c.garden.pestTimer.customCooldown = true;
        c.garden.pestTimer.customCooldownTime = 140;
        c.garden.pestTimer.customCooldownTimeFinnegan = 80;
        c.garden.pestTimer.warnBefore = 12;
        c.garden.pestTimer.soundFile = "ping.ogg";
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.garden.pestTimer.enabled);
        assertTrue(again.garden.pestTimer.alert);
        assertTrue(again.garden.pestTimer.customCooldown);
        assertEquals(140, again.garden.pestTimer.customCooldownTime);
        assertEquals(80, again.garden.pestTimer.customCooldownTimeFinnegan);
        assertEquals(12, again.garden.pestTimer.warnBefore);
        assertEquals("ping.ogg", again.garden.pestTimer.soundFile);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"garden\":{\"traps\":{}}}", ModConfig.class);
        ModConfig.repairGardenTools(loaded.garden);
        assertNotNull(loaded.garden.pestTimer);
        assertFalse(loaded.garden.pestTimer.enabled);
        assertEquals(130, loaded.garden.pestTimer.customCooldownTime);
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"garden\":{\"pestTimer\":null}}", ModConfig.class);
        assertTrue(ModConfig.repairGardenTools(loaded.garden), "etwas wurde zurechtgerueckt: zu speichern");
        assertNotNull(loaded.garden.pestTimer);
        assertEquals(70, loaded.garden.pestTimer.customCooldownTimeFinnegan);
    }

    @Test
    void damagedNumbersAreBroughtBackIntoRange() {
        ModConfig loaded = ModConfig.GSON.fromJson(
                "{\"garden\":{\"pestTimer\":{\"warnBefore\":999,\"customCooldownTime\":5,\"customCooldownTimeFinnegan\":9999,\"hudX\":7.0,\"hudScale\":0}}}", ModConfig.class);
        assertTrue(ModConfig.repairGardenTools(loaded.garden));
        ModConfig.GardenPestTimerCategory t = loaded.garden.pestTimer;
        assertEquals(30, t.warnBefore);
        assertEquals(30, t.customCooldownTime);
        assertEquals(300, t.customCooldownTimeFinnegan);
        assertTrue(t.hudX >= 0f && t.hudX <= 1f);
        assertTrue(t.hudScale >= 0.5f);
    }

    @Test
    void aNullSoundFileBecomesEmpty() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"garden\":{\"pestTimer\":{\"soundFile\":null}}}", ModConfig.class);
        ModConfig.repairGardenTools(loaded.garden);
        assertEquals("", loaded.garden.pestTimer.soundFile);
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.GardenCategory.class.getField("pestTimer");
        assertFalse(Update263Scope.categoryFields().contains(field), "Pest Timer gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.garden.pestTimer.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.pestTimer(), "mit dem 26.3-Schalter aus bleibt Pest Timer an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.pestTimer());
            c.garden.pestTimer.enabled = false;
            assertFalse(FeatureGate.pestTimer());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxIsNoBoxOfThe263Functions() {
        assertFalse(SafariHud.Panel.PEST_TIMER.from263());
    }

    @Test
    void theBoxCarriesItsOwnPositionAndSize() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            SafariHud.Panel panel = SafariHud.Panel.PEST_TIMER;
            panel.setPosition(0.3f, 0.4f);
            panel.setScale(1.5f);
            panel.setAlpha(0.5f);
            assertEquals(0.3f, ModConfig.INSTANCE.garden.pestTimer.hudX);
            assertEquals(0.4f, ModConfig.INSTANCE.garden.pestTimer.hudY);
            assertEquals(1.5f, panel.scale());
            assertEquals(0.5f, panel.alpha());
            assertEquals(0.3f, panel.x());
            assertEquals(0.4f, panel.y());
            assertEquals("Pest timer", panel.settingsSearch());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxIsNotVisibleWhileTheSwitchIsOff() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(SafariHud.Panel.PEST_TIMER.visible());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
