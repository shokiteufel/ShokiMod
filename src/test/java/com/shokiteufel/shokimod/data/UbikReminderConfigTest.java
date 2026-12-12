package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Alerts > Reminder > Ubik's Cube: the setting is kept when saving, and the feature depends only on its switch */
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
        assertFalse(fresh.chat.reminder.ubikHud, "new features are off by default");
        assertFalse(fresh.chat.reminder.ubikHudOnlyReady);
        assertFalse(fresh.chat.reminder.ubikAnnounced);
        ModConfig old = ModConfig.GSON.fromJson("{\"chat\":{\"reminder\":{\"ubikAlert\":true,\"ubikReadyAt\":1800000000000}}}", ModConfig.class);
        assertFalse(old.chat.reminder.ubikHud);
        assertEquals(1_800_000_000_000L, old.chat.reminder.ubikReadyAt);
        assertFalse(old.chat.reminder.ubikAnnounced, "an old state counts as not handled: the message comes when the time is up");
    }

    @Test
    void trackingNeedsTheReminderOrThePanelButTheReminderGateStaysItsOwn() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.ubikTracking(), "off by default");
            ModConfig.INSTANCE.chat.reminder.ubikHud = true;
            assertTrue(FeatureGate.ubikTracking(), "the box alone needs the time");
            assertFalse(FeatureGate.ubikReminder(), "and does not trigger the message");
            ModConfig.INSTANCE.chat.reminder.ubikHud = false;
            ModConfig.INSTANCE.chat.reminder.ubikAlert = true;
            assertTrue(FeatureGate.ubikTracking());
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.ubikTracking(), "not a feature of the 26.3 update");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theGateFollowsOnlyItsOwnSwitch() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.ubikReminder(), "off by default");
            ModConfig.INSTANCE.chat.reminder.ubikAlert = true;
            assertTrue(FeatureGate.ubikReminder());
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.ubikReminder(), "not a feature of the 26.3 update: the 26.3 switch does not block it");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
