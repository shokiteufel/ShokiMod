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
