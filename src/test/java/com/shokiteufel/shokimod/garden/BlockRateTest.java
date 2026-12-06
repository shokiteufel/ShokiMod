package com.shokiteufel.shokimod.garden;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** BPS fuer das Farming HUD: gleitendes Fenster, Auslauf nach dem Aufhoeren, Grenze 20 */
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
        // mindestens eine Sekunde im Nenner: ein einzelner Schlag zeigt 1, nicht 1000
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
        // drei Sekunden gelaufen: 30 Schlaege durch 3 Sekunden, nicht durch das ganze Fenster von fuenf
        assertEquals(10.0, rate.perSecond(3000L), 0.5);
    }

    @Test
    void afterStoppingTheNumberRunsBackSteadilyAndEndsAtZero() {
        BlockRate rate = steady(10, 0, 10_000);
        double atStop = rate.perSecond(10_000L);
        double later = rate.perSecond(12_500L);
        double muchLater = rate.perSecond(14_000L);
        assertTrue(later < atStop, "laeuft zurueck");
        assertTrue(later > 0.0, "noch nicht null: es liegen noch Schlaege im Fenster");
        assertTrue(muchLater < later);
        assertEquals(0.0, rate.perSecond(15_001L), "ein ganzes Fenster danach ist nichts mehr da");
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
        // die alte Runde ist vorbei: der eine Schlag zaehlt wie ein erster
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
        // nur die Schlaege der letzten zwei Sekunden liegen im Fenster: 2000 bis 3900 sind zwanzig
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
        // und die Reihenfolge bleibt: nach einem Fenster fallen sie von vorn heraus
        assertEquals(0, rate.count(500L + rate.window()));
    }
}
