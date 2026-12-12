package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** IQ > Fire Veil Timer: the timer box is a feature of its own, separate from the overlay (ring, wall, hidden flames) */
class FireVeilTimerConfigTest {

    @Test
    void bothAreOffFromTheStartAndTheTimerSoundIsOn() {
        ModConfig c = new ModConfig();
        assertFalse(c.iq.fireVeil, "the overlay stays off by default");
        assertFalse(c.iq.fireVeilTimer, "a new feature is off by default");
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
        assertFalse(back.iq.fireVeil, "the overlay stays unaffected by it");
    }

    @Test
    void anOldFileWithoutTheEntryKeepsTheDefaults() {
        ModConfig old = ModConfig.GSON.fromJson("{\"iq\":{\"fireVeil\":true,\"fireVeilCountdown\":true}}", ModConfig.class);
        assertTrue(old.iq.fireVeil);
        assertFalse(old.iq.fireVeilTimer, "whoever already had the overlay does not get the timer added automatically");
        assertTrue(old.iq.fireVeilTimerSound);
    }

    @Test
    void theTimerNeedsNeitherTheOverlayNorTheMasterSwitch() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.fireVeilCast(), "nothing on: the cast is not even detected");
            ModConfig.INSTANCE.iq.fireVeilTimer = true;
            assertTrue(FeatureGate.fireVeilTimer());
            assertFalse(FeatureGate.fireVeil(), "without the overlay: no ring, no hidden flames");
            assertTrue(FeatureGate.fireVeilCast(), "the cast is detected for the timer");
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.fireVeilTimer(), "not a feature of the 26.3 transition");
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
