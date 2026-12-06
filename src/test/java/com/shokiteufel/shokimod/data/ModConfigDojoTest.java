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
