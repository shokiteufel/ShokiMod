package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** IQ > Fire Veil Timer: der Zeitkasten ist eine eigene Funktion, getrennt vom Overlay (Ring, Wand, verborgene Flammen) */
class FireVeilTimerConfigTest {

    @Test
    void bothAreOffFromTheStartAndTheTimerSoundIsOn() {
        ModConfig c = new ModConfig();
        assertFalse(c.iq.fireVeil, "das Overlay bleibt von Haus aus aus");
        assertFalse(c.iq.fireVeilTimer, "eine neue Funktion ist von Haus aus aus");
        assertTrue(c.iq.fireVeilTimerSound);
    }

    @Test
    void theSettingsSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.iq.fireVeilTimer = true;
        c.iq.fireVeilTimerSound = false;
        ModConfig back = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(back.iq.fireVeilTimer);
        assertFalse(back.iq.fireVeilTimerSound);
        assertFalse(back.iq.fireVeil, "das Overlay bleibt davon unberührt");
    }

    @Test
    void anOldFileWithoutTheEntryKeepsTheDefaults() {
        ModConfig old = ModConfig.GSON.fromJson("{\"iq\":{\"fireVeil\":true,\"fireVeilCountdown\":true}}", ModConfig.class);
        assertTrue(old.iq.fireVeil);
        assertFalse(old.iq.fireVeilTimer, "wer das Overlay schon hatte, bekommt den Timer nicht von selbst dazu");
        assertTrue(old.iq.fireVeilTimerSound);
    }

    @Test
    void theTimerNeedsNeitherTheOverlayNorTheMasterSwitch() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.fireVeilCast(), "nichts an: der Wurf wird nicht einmal erkannt");
            ModConfig.INSTANCE.iq.fireVeilTimer = true;
            assertTrue(FeatureGate.fireVeilTimer());
            assertFalse(FeatureGate.fireVeil(), "ohne das Overlay: kein Ring, keine verborgenen Flammen");
            assertTrue(FeatureGate.fireVeilCast(), "der Wurf wird für den Timer erkannt");
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.fireVeilTimer(), "keine Funktion der 26.3-Umstellung");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theOverlayAloneStillRecognisesTheCast() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.iq.fireVeil = true;
            assertTrue(FeatureGate.fireVeilCast());
            assertFalse(FeatureGate.fireVeilTimer());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
