package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The credit at the start of a series of the profit clock. Background: Schiggy's recording of 09.11. (13:15 to 14:46) - Hypixel bundles the sacks into
 * batches of thirty seconds ("[Sacks] +254 items. (Last 30s.)"), the first message of a series came 18 to 58 seconds after the
 * start of the work, and the clock stood still until then.
 */
class ProfitClockCreditTest {

    @Test
    void theFirstSackMessageOfASeriesCreditsItsWindow() {
        assertEquals(30_000L, ProfitTracker.startGutschrift(true, true, 30_000L, 0L));
        assertEquals(12_000L, ProfitTracker.startGutschrift(true, true, 12_000L, 0L), "Last 12s heisst zwoelf Sekunden");
    }

    @Test
    void inTheMiddleOfASeriesThereIsNothingToCredit() {
        assertEquals(0L, ProfitTracker.startGutschrift(false, true, 30_000L, 0L), "the clock is running anyway - otherwise the time would count twice");
    }

    @Test
    void withoutARunningClockNothingIsCredited() {
        assertEquals(0L, ProfitTracker.startGutschrift(true, false, 30_000L, 0L));
    }

    @Test
    void aFindWithoutAWindowCreditsNothing() {
        assertEquals(0L, ProfitTracker.startGutschrift(true, true, 0L, 0L), "a find from the inventory says nothing about the time before");
        assertEquals(0L, ProfitTracker.startGutschrift(true, true, -5L, 0L));
    }

    @Test
    void theCreditNeverExceedsThirtySeconds() {
        assertEquals(30_000L, ProfitTracker.startGutschrift(true, true, 120_000L, 0L));
    }

    @Test
    void theCreditNeverReachesBackBeyondTheLastFind() {
        // A change of area has ended the series; the next find comes 8 seconds after the last: only these 8 seconds are new
        assertEquals(8_000L, ProfitTracker.startGutschrift(true, true, 30_000L, 8_000L));
        assertEquals(30_000L, ProfitTracker.startGutschrift(true, true, 30_000L, 90_000L));
    }
}
