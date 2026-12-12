package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Dojo (since 2.11.16): one switch per test, off by default; saving and loading, a file from before, the gate with the 26.3 switch. */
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
        // A file from 2.11.16 only knows Discipline: Force stays off
        ModConfig old = ModConfig.GSON.fromJson("{\"dojo\":{\"discipline\":true}}", ModConfig.class);
        assertTrue(old.dojo.discipline);
        assertFalse(old.dojo.force, "a file from before does not know the switch: off");
    }

    @Test
    void theForceGateNeedsItsOwnSwitchAndTheSwitchOf263() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoForce(), "switch off");
            ModConfig.INSTANCE.dojo.force = true;
            assertTrue(FeatureGate.dojoForce());
            assertTrue(FeatureGate.dojo(), "Force alone is enough for the chat lines to be read");
            assertFalse(FeatureGate.dojoDiscipline(), "Discipline stays off");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoForce(), "with the 26.3 switch off: dormant");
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
        assertFalse(old.dojo.swiftness, "a file from before does not know the switch: off");
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoSwiftness(), "switch off");
            ModConfig.INSTANCE.dojo.swiftness = true;
            assertTrue(FeatureGate.dojoSwiftness());
            assertTrue(FeatureGate.dojo(), "Swiftness alone is enough for the chat lines to be read");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoSwiftness(), "with the 26.3 switch off: dormant");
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
        assertFalse(old.dojo.mastery, "a file from before does not know the switch: off");
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoMastery(), "switch off");
            ModConfig.INSTANCE.dojo.mastery = true;
            assertTrue(FeatureGate.dojoMastery());
            assertTrue(FeatureGate.dojo(), "Mastery alone is enough for the chat lines to be read");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoMastery(), "with the 26.3 switch off: dormant");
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
        assertFalse(old.dojo.control, "a file from before does not know the switch: off");
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoControl(), "switch off");
            ModConfig.INSTANCE.dojo.control = true;
            assertTrue(FeatureGate.dojoControl());
            assertTrue(FeatureGate.dojo(), "Control alone is enough for the chat lines to be read");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoControl(), "with the 26.3 switch off: dormant");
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
        assertFalse(old.dojo.tenacity, "a file from before does not know the switch: off");
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoTenacity(), "switch off");
            ModConfig.INSTANCE.dojo.tenacity = true;
            assertTrue(FeatureGate.dojoTenacity());
            assertTrue(FeatureGate.dojo(), "Tenacity alone is enough for the chat lines to be read");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoTenacity(), "with the 26.3 switch off: dormant");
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
        assertFalse(old.dojo.stamina, "a file from before does not know the switch: off");
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoStamina(), "switch off");
            ModConfig.INSTANCE.dojo.stamina = true;
            assertTrue(FeatureGate.dojoStamina());
            assertTrue(FeatureGate.dojo(), "Stamina alone is enough for the chat lines to be read");
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoStamina(), "with the 26.3 switch off: dormant");
            assertFalse(FeatureGate.dojo());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void aFileFromBeforeKnowsNoDojoAndKeepsEverythingOff() {
        ModConfig old = ModConfig.GSON.fromJson("{\"profit\":{\"enabled\":true}}", ModConfig.class);
        assertNotNull(old.dojo, "the file from before does not know the tab: the default stays");
        assertFalse(old.dojo.discipline);
    }

    @Test
    void theGateNeedsTheSwitchOfTheHelperAndTheSwitchOf263() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.dojoDiscipline(), "switch off");
            assertFalse(FeatureGate.dojo());
            ModConfig.INSTANCE.dojo.discipline = true;
            assertTrue(FeatureGate.dojoDiscipline());
            assertTrue(FeatureGate.dojo());
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.dojoDiscipline(), "with the 26.3 switch off: dormant");
            assertFalse(FeatureGate.dojo());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
