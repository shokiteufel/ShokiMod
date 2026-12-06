package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Experiments (seit 2.12.3): ein Schalter je Spiel von Haus aus aus, dazu die Sperre falscher Klicks; speichern und laden, eine Datei von vorher, das Tor mit dem 26.3-Schalter. */
class ModConfigExperimentsTest {

    @Test
    void theHelpersAreOffAndTheBlockIsOnFromTheStart() {
        ModConfig c = new ModConfig();
        assertNotNull(c.experiments);
        assertFalse(c.experiments.chronomatron, "Chronomatron helper");
        assertTrue(c.experiments.blockWrongClicks, "die Sperre ist von Haus aus an - sie tut nichts, solange kein Helfer an ist");
    }

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.experiments.chronomatron = true;
        c.experiments.blockWrongClicks = false;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.experiments.chronomatron);
        assertFalse(again.experiments.blockWrongClicks);
    }

    @Test
    void aFileFromBeforeKnowsNoExperimentsAndKeepsTheDefaults() {
        ModConfig old = ModConfig.GSON.fromJson("{\"dojo\":{\"discipline\":true}}", ModConfig.class);
        assertNotNull(old.experiments, "die Datei von vorher kennt den Reiter nicht: die Vorgabe bleibt stehen");
        assertFalse(old.experiments.chronomatron);
        assertTrue(old.experiments.blockWrongClicks);
    }

    @Test
    void theGatesNeedTheirSwitchAndTheSwitchOf263() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.experimentChronomatron(), "Schalter aus");
            assertFalse(FeatureGate.experiments());
            assertTrue(FeatureGate.experimentsBlock(), "die Sperre allein ist an; sie wirkt nur mit einem laufenden Helfer");
            ModConfig.INSTANCE.experiments.chronomatron = true;
            assertTrue(FeatureGate.experimentChronomatron());
            assertTrue(FeatureGate.experiments(), "ein Helfer reicht, dass die Fenster gelesen werden");
            ModConfig.INSTANCE.experiments.blockWrongClicks = false;
            assertFalse(FeatureGate.experimentsBlock(), "Sperre aus");
            ModConfig.INSTANCE.experiments.blockWrongClicks = true;
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(FeatureGate.experimentChronomatron(), "mit dem 26.3-Schalter aus: ruht");
            assertFalse(FeatureGate.experiments());
            assertFalse(FeatureGate.experimentsBlock());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
