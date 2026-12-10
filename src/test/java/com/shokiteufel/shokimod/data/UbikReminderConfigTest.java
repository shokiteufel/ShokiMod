package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Alerts > Reminder > Ubik's Cube: die Einstellung bleibt beim Speichern erhalten, und die Funktion hängt allein an ihrem Schalter */
class UbikReminderConfigTest {

    @Test
    void theRememberedTimeSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.chat.reminder.ubikAlert = true;
        c.chat.reminder.ubikSound = false;
        c.chat.reminder.ubikReadyAt = 1_800_000_000_000L;
        ModConfig back = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(back.chat.reminder.ubikAlert);
        assertFalse(back.chat.reminder.ubikSound);
        assertEquals(1_800_000_000_000L, back.chat.reminder.ubikReadyAt);
    }

    @Test
    void anOldFileWithoutTheEntryKeepsTheDefaults() {
        ModConfig old = ModConfig.GSON.fromJson("{\"chat\":{\"reminder\":{\"cakeAlert\":true}}}", ModConfig.class);
        assertTrue(old.chat.reminder.cakeAlert);
        assertFalse(old.chat.reminder.ubikAlert);
        assertEquals(0L, old.chat.reminder.ubikReadyAt);
    }

    @Test
    void thePanelSettingsSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.chat.reminder.ubikHud = true;
        c.chat.reminder.ubikHudOnlyReady = true;
        c.chat.reminder.ubikAnnounced = true;
        c.chat.reminder.ubikHudX = 0.4f;
        c.chat.reminder.ubikHudY = 0.6f;
        c.chat.reminder.ubikHudScale = 1.5f;
        c.chat.reminder.ubikHudAlpha = 0.25f;
        ModConfig back = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(back.chat.reminder.ubikHud);
        assertTrue(back.chat.reminder.ubikHudOnlyReady);
        assertTrue(back.chat.reminder.ubikAnnounced);
        assertEquals(0.4f, back.chat.reminder.ubikHudX);
        assertEquals(0.6f, back.chat.reminder.ubikHudY);
        assertEquals(1.5f, back.chat.reminder.ubikHudScale);
        assertEquals(0.25f, back.chat.reminder.ubikHudAlpha);
    }

    @Test
    void thePanelIsOffByDefaultAndAnOldFileKeepsThat() {
        ModConfig fresh = new ModConfig();
        assertFalse(fresh.chat.reminder.ubikHud, "neue Funktionen sind von Haus aus aus");
        assertFalse(fresh.chat.reminder.ubikHudOnlyReady);
        assertFalse(fresh.chat.reminder.ubikAnnounced);
        ModConfig old = ModConfig.GSON.fromJson("{\"chat\":{\"reminder\":{\"ubikAlert\":true,\"ubikReadyAt\":1800000000000}}}", ModConfig.class);
        assertFalse(old.chat.reminder.ubikHud);
        assertEquals(1_800_000_000_000L, old.chat.reminder.ubikReadyAt);
        assertFalse(old.chat.reminder.ubikAnnounced, "ein alter Stand gilt als nicht abgehandelt: die Meldung kommt, wenn die Zeit um ist");
    }

    @Test
    void trackingNeedsTheReminderOrThePanelButTheReminderGateStaysItsOwn() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.ubikTracking(), "von Haus aus aus");
            ModConfig.INSTANCE.chat.reminder.ubikHud = true;
            assertTrue(FeatureGate.ubikTracking(), "der Kasten allein braucht die Zeit");
            assertFalse(FeatureGate.ubikReminder(), "und löst die Meldung nicht aus");
            ModConfig.INSTANCE.chat.reminder.ubikHud = false;
            ModConfig.INSTANCE.chat.reminder.ubikAlert = true;
            assertTrue(FeatureGate.ubikTracking());
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.ubikTracking(), "keine Funktion der 26.3-Umstellung");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theGateFollowsOnlyItsOwnSwitch() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.ubikReminder(), "von Haus aus aus");
            ModConfig.INSTANCE.chat.reminder.ubikAlert = true;
            assertTrue(FeatureGate.ubikReminder());
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.ubikReminder(), "keine Funktion der 26.3-Umstellung: der 26.3-Schalter sperrt sie nicht");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
