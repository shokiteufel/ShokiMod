package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Die Angel wird nur gesucht, wenn der Kasten sie braucht (Prüfung der Tick-Handler, 09.12.2026) */
class SeaCreatureTrackerWatchTest {

    @Test
    void onlyWithTrackerHudAndHideWhenIdle() {
        assertTrue(SeaCreatureTracker.watchesHook(true, true, true));
    }

    @Test
    void anyMissingPartMeansNoSearch() {
        assertFalse(SeaCreatureTracker.watchesHook(false, true, true), "Tracker aus (die Voreinstellung)");
        assertFalse(SeaCreatureTracker.watchesHook(true, false, true), "ohne Kasten");
        assertFalse(SeaCreatureTracker.watchesHook(true, true, false), "ohne Hide when idle zeigt der Kasten immer");
    }
}
