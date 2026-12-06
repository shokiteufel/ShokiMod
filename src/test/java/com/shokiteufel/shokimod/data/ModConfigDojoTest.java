package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Dojo (seit 2.11.16): ein Schalter je Test, von Haus aus aus; speichern und laden, eine Datei von vorher, das Tor mit dem 26.3-Schalter. */
class ModConfigDojoTest {

    @Test
    void everyHelperIsOffFromTheStart() {
        ModConfig c = new ModConfig();
        assertNotNull(c.dojo);
        assertFalse(c.dojo.discipline, "Discipline helper");
        assertFalse(c.dojo.force, "Force helper");
        assertFalse(c.dojo.swiftness, "Swiftness helper");
        assertFalse(c.dojo.mastery, "Mastery helper");
        assertFalse(c.dojo.control, "Control helper");
        assertFalse(c.dojo.tenacity, "Tenacity helper");
        assertFalse(c.dojo.stamina, "Stamina helper");
    }

    @Test
    void theChoiceSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.dojo.discipline = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.dojo.discipline);
        c.dojo.discipline = false;
        assertFalse(ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class).dojo.discipline);
    }

    @Test
    void theForceSwitchSurvivesSavingAndLoadingAndAnOlderDojoFileKeepsItOff() {
        ModConfig fresh = new ModConfig();
        fresh.dojo.force = true;
        assertTrue(ModConfig.GSON.fromJson(ModConfig.GSON.toJson(fresh), ModConfig.class).dojo.force);
        // Eine Datei aus 2.11.16 kennt nur Discipline: Force bleibt aus
        ModConfig old = ModConfig.GSON.fromJson("{\"dojo\":{\"discipline\":true}}", ModConfig.class);
        assertTrue(old.dojo.discipline);
        assertFalse(old.dojo.force, "eine Datei von vorher kennt den Schalter nicht: aus");
    }

    @Test
    void theForceGateNeedsItsOwnSwitchAndTheSwitchOf263() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoForce(), "Schalter aus");
            ModConfig.INSTANCE.dojo.force = true;
            assertTrue(FeatureGate.dojoForce());
            assertTrue(FeatureGate.dojo(), "Force allein reicht, dass die Chatzeilen gelesen werden");
            assertFalse(FeatureGate.dojoDiscipline(), "Discipline bleibt aus");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoForce(), "mit dem 26.3-Schalter aus: ruht");
            assertFalse(FeatureGate.dojo());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theSwiftnessSwitchSurvivesSavingAndLoadingAndTheGateNeedsItAndTheSwitchOf263() {
        ModConfig fresh = new ModConfig();
        fresh.dojo.swiftness = true;
        assertTrue(ModConfig.GSON.fromJson(ModConfig.GSON.toJson(fresh), ModConfig.class).dojo.swiftness);
        ModConfig old = ModConfig.GSON.fromJson("{\"dojo\":{\"discipline\":true,\"force\":true}}", ModConfig.class);
        assertFalse(old.dojo.swiftness, "eine Datei von vorher kennt den Schalter nicht: aus");
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoSwiftness(), "Schalter aus");
            ModConfig.INSTANCE.dojo.swiftness = true;
            assertTrue(FeatureGate.dojoSwiftness());
            assertTrue(FeatureGate.dojo(), "Swiftness allein reicht, dass die Chatzeilen gelesen werden");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoSwiftness(), "mit dem 26.3-Schalter aus: ruht");
            assertFalse(FeatureGate.dojo());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theMasterySwitchSurvivesSavingAndLoadingAndTheGateNeedsItAndTheSwitchOf263() {
        ModConfig fresh = new ModConfig();
        fresh.dojo.mastery = true;
        assertTrue(ModConfig.GSON.fromJson(ModConfig.GSON.toJson(fresh), ModConfig.class).dojo.mastery);
        ModConfig old = ModConfig.GSON.fromJson("{\"dojo\":{\"discipline\":true,\"force\":true,\"swiftness\":true}}", ModConfig.class);
        assertFalse(old.dojo.mastery, "eine Datei von vorher kennt den Schalter nicht: aus");
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoMastery(), "Schalter aus");
            ModConfig.INSTANCE.dojo.mastery = true;
            assertTrue(FeatureGate.dojoMastery());
            assertTrue(FeatureGate.dojo(), "Mastery allein reicht, dass die Chatzeilen gelesen werden");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoMastery(), "mit dem 26.3-Schalter aus: ruht");
            assertFalse(FeatureGate.dojo());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theControlSwitchSurvivesSavingAndLoadingAndTheGateNeedsItAndTheSwitchOf263() {
        ModConfig fresh = new ModConfig();
        fresh.dojo.control = true;
        assertTrue(ModConfig.GSON.fromJson(ModConfig.GSON.toJson(fresh), ModConfig.class).dojo.control);
        ModConfig old = ModConfig.GSON.fromJson("{\"dojo\":{\"discipline\":true,\"force\":true,\"swiftness\":true,\"mastery\":true}}", ModConfig.class);
        assertFalse(old.dojo.control, "eine Datei von vorher kennt den Schalter nicht: aus");
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoControl(), "Schalter aus");
            ModConfig.INSTANCE.dojo.control = true;
            assertTrue(FeatureGate.dojoControl());
            assertTrue(FeatureGate.dojo(), "Control allein reicht, dass die Chatzeilen gelesen werden");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoControl(), "mit dem 26.3-Schalter aus: ruht");
            assertFalse(FeatureGate.dojo());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theTenacitySwitchSurvivesSavingAndLoadingAndTheGateNeedsItAndTheSwitchOf263() {
        ModConfig fresh = new ModConfig();
        fresh.dojo.tenacity = true;
        assertTrue(ModConfig.GSON.fromJson(ModConfig.GSON.toJson(fresh), ModConfig.class).dojo.tenacity);
        ModConfig old = ModConfig.GSON.fromJson("{\"dojo\":{\"discipline\":true,\"force\":true,\"swiftness\":true,\"mastery\":true,\"control\":true}}", ModConfig.class);
        assertFalse(old.dojo.tenacity, "eine Datei von vorher kennt den Schalter nicht: aus");
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoTenacity(), "Schalter aus");
            ModConfig.INSTANCE.dojo.tenacity = true;
            assertTrue(FeatureGate.dojoTenacity());
            assertTrue(FeatureGate.dojo(), "Tenacity allein reicht, dass die Chatzeilen gelesen werden");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoTenacity(), "mit dem 26.3-Schalter aus: ruht");
            assertFalse(FeatureGate.dojo());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theStaminaSwitchSurvivesSavingAndLoadingAndTheGateNeedsItAndTheSwitchOf263() {
        ModConfig fresh = new ModConfig();
        fresh.dojo.stamina = true;
        assertTrue(ModConfig.GSON.fromJson(ModConfig.GSON.toJson(fresh), ModConfig.class).dojo.stamina);
        ModConfig old = ModConfig.GSON.fromJson("{\"dojo\":{\"discipline\":true,\"force\":true,\"swiftness\":true,\"mastery\":true,\"control\":true,\"tenacity\":true}}", ModConfig.class);
        assertFalse(old.dojo.stamina, "eine Datei von vorher kennt den Schalter nicht: aus");
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoStamina(), "Schalter aus");
            ModConfig.INSTANCE.dojo.stamina = true;
            assertTrue(FeatureGate.dojoStamina());
            assertTrue(FeatureGate.dojo(), "Stamina allein reicht, dass die Chatzeilen gelesen werden");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoStamina(), "mit dem 26.3-Schalter aus: ruht");
            assertFalse(FeatureGate.dojo());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void aFileFromBeforeKnowsNoDojoAndKeepsEverythingOff() {
        ModConfig old = ModConfig.GSON.fromJson("{\"profit\":{\"enabled\":true}}", ModConfig.class);
        assertNotNull(old.dojo, "die Datei von vorher kennt den Reiter nicht: die Vorgabe bleibt stehen");
        assertFalse(old.dojo.discipline);
    }

    @Test
    void theGateNeedsTheSwitchOfTheHelperAndTheSwitchOf263() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoDiscipline(), "Schalter aus");
            assertFalse(FeatureGate.dojo());
            ModConfig.INSTANCE.dojo.discipline = true;
            assertTrue(FeatureGate.dojoDiscipline());
            assertTrue(FeatureGate.dojo());
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoDiscipline(), "mit dem 26.3-Schalter aus: ruht");
            assertFalse(FeatureGate.dojo());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
