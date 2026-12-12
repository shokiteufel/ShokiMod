package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rod is only looked for when the box needs it (check of the tick handlers, 09.12.2026) */
class SeaCreatureTrackerWatchTest {

    @Test
    void onlyWithTrackerHudAndHideWhenIdle() {
        assertTrue(SeaCreatureTracker.watchesHook(true, true, true));
    }

    @Test
    void anyMissingPartMeansNoSearch() {
        assertFalse(SeaCreatureTracker.watchesHook(false, true, true), "tracker off (the default)");
        assertFalse(SeaCreatureTracker.watchesHook(true, false, true), "without the box");
        assertFalse(SeaCreatureTracker.watchesHook(true, true, false), "without Hide when idle the box always shows");
    }
}
