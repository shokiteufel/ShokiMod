package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Profit Tracker > Run in Dungeons and Kuudra: on by default (the tracker itself is off), saving and loading, a file from before, the gate. */
class ModConfigProfitInstanceTest {

    @Test
    void theSwitchIsOnFromTheStartButTheTrackerItselfIsOff() {
        ModConfig c = new ModConfig();
        assertTrue(c.profit.runInInstances);
        assertFalse(c.profit.enabled, "without the tracker everything is dormant");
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
        // The file from before does not know the field: whoever has the tracker on gets the continuously running clock in the dungeon
        ModConfig old = ModConfig.GSON.fromJson("{\"profit\":{\"enabled\":true,\"pauseAfterSeconds\":60}}", ModConfig.class);
        assertTrue(old.profit.enabled);
        assertTrue(old.profit.runInInstances);
    }

    @Test
    void theSidebarIsReadOnlyWithTheTrackerAndTheSwitchOn() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.profitInstanceClock(), "tracker off");
            ModConfig.INSTANCE.profit.enabled = true;
            assertTrue(FeatureGate.profitInstanceClock());
            ModConfig.INSTANCE.profit.runInInstances = false;
            assertFalse(FeatureGate.profitInstanceClock(), "switch off: the clock stays as it was");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
