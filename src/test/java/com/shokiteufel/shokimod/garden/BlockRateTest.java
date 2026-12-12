package com.shokiteufel.shokimod.garden;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** BPS for the Farming HUD: sliding window, run-out after stopping, limit 20 */
class BlockRateTest {

    private static BlockRate steady(int hitsPerSecond, long fromMs, long toMs) {
        BlockRate rate = new BlockRate();
        long gap = 1000L / hitsPerSecond;
        for (long t = fromMs; t < toMs; t += gap) rate.record(t);
        return rate;
    }

    @Test
    void nothingRecordedIsZero() {
        assertEquals(0.0, new BlockRate().perSecond(123_456L));
    }

    @Test
    void oneHitIsNotAThousandBlocksPerSecond() {
        BlockRate rate = new BlockRate();
        rate.record(10_000L);
        // at least one second in the denominator: a single hit shows 1, not 1000
        assertEquals(1.0, rate.perSecond(10_000L), 1e-9);
    }

    @Test
    void aSteadyTenPerSecondShowsAboutTen() {
        BlockRate rate = steady(10, 0, 10_000);
        assertEquals(10.0, rate.perSecond(10_000L), 0.5);
    }

    @Test
    void theRampUpCountsFromTheFirstHitOfTheRun() {
        BlockRate rate = steady(10, 0, 3000);
        // ran for three seconds: 30 hits divided by 3 seconds, not by the whole window of five
        assertEquals(10.0, rate.perSecond(3000L), 0.5);
    }

    @Test
    void afterStoppingTheNumberRunsBackSteadilyAndEndsAtZero() {
        BlockRate rate = steady(10, 0, 10_000);
        double atStop = rate.perSecond(10_000L);
        double later = rate.perSecond(12_500L);
        double muchLater = rate.perSecond(14_000L);
        assertTrue(later < atStop, "laeuft zurueck");
        assertTrue(later > 0.0, "not zero yet: there are still hits in the window");
        assertTrue(muchLater < later);
        assertEquals(0.0, rate.perSecond(15_001L), "a whole window later nothing is there anymore");
    }

    @Test
    void theTopIsTwenty() {
        BlockRate rate = new BlockRate();
        for (int i = 0; i < 100; i++) rate.record(5000L);
        assertEquals(BlockRate.MAX, rate.perSecond(5000L));
    }

    @Test
    void aNewRunStartsAfterAPause() {
        BlockRate rate = steady(10, 0, 1000);
        rate.record(30_000L);
        // the old round is over: the one hit counts like a first one
        assertEquals(1.0, rate.perSecond(30_000L), 1e-9);
    }

    @Test
    void theWindowCanBeChangedAndIsAtLeastOneSecond() {
        BlockRate rate = new BlockRate();
        rate.window(10);
        assertEquals(1000L, rate.window());
        rate.window(2000L);
        assertEquals(2000L, rate.window());
        for (long t = 0; t < 4000; t += 100) rate.record(t);
        // only the hits of the last two seconds are in the window: 2000 to 3900 are twenty
        assertEquals(20, rate.count(3999L));
    }

    @Test
    void clearForgetsEverything() {
        BlockRate rate = steady(10, 0, 3000);
        rate.clear();
        assertEquals(0, rate.count(3000L));
        assertEquals(0.0, rate.perSecond(3000L));
    }

    @Test
    void itGrowsWhenMoreHitsComeThanTheFirstSizeHolds() {
        BlockRate rate = new BlockRate();
        for (long t = 0; t < 500; t++) rate.record(t);
        assertEquals(500, rate.count(500L));
        // and the order remains: after one window they drop out from the front
        assertEquals(0, rate.count(500L + rate.window()));
    }
}
