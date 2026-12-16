package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** [Pause] in the heading of the Profit Tracker lasts until something new comes in */
class ProfitPauseTest {

    @Test
    void aSackMessageAboutTheTimeBeforeThePauseDoesNotEndIt() {
        assertTrue(ProfitTracker.fromBeforePause(120_000L, 30_000L, 100_000L));
        assertFalse(ProfitTracker.fromBeforePause(131_000L, 30_000L, 100_000L), "everything in it is new");
        assertFalse(ProfitTracker.fromBeforePause(101_000L, 0L, 100_000L), "a find in the inventory is new");
        assertFalse(ProfitTracker.fromBeforePause(120_000L, 30_000L, 0L), "not paused");
    }
}
