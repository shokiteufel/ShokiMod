package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Profit Tracker > Run in Dungeons and Kuudra: von Haus aus an (der Tracker selbst ist aus), speichern und laden, eine Datei von vorher, das Tor. */
class ModConfigProfitInstanceTest {

    @Test
    void theSwitchIsOnFromTheStartButTheTrackerItselfIsOff() {
        ModConfig c = new ModConfig();
        assertTrue(c.profit.runInInstances);
        assertFalse(c.profit.enabled, "ohne den Tracker ruht alles");
    }

    @Test
    void theChoiceSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.profit.runInInstances = false;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertFalse(again.profit.runInInstances);
        c.profit.runInInstances = true;
        assertTrue(ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class).profit.runInInstances);
    }

    @Test
    void aFileFromBeforeKeepsTheSwitchOn() {
        // Die Datei von vorher kennt das Feld nicht: wer den Tracker an hat, bekommt die durchlaufende Uhr im Dungeon
        ModConfig old = ModConfig.GSON.fromJson("{\"profit\":{\"enabled\":true,\"pauseAfterSeconds\":60}}", ModConfig.class);
        assertTrue(old.profit.enabled);
        assertTrue(old.profit.runInInstances);
    }

    @Test
    void theSidebarIsReadOnlyWithTheTrackerAndTheSwitchOn() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.profitInstanceClock(), "Tracker aus");
            ModConfig.INSTANCE.profit.enabled = true;
            assertTrue(FeatureGate.profitInstanceClock());
            ModConfig.INSTANCE.profit.runInInstances = false;
            assertFalse(FeatureGate.profitInstanceClock(), "Schalter aus: die Uhr bleibt, wie sie war");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
