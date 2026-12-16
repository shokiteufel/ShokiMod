package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Request of the user (18.11.): the Sea Creature Tracker's fishing time stops after a warp like the Profit Tracker's,
 * and "Pause after" sets after how many seconds without a catch (10 to 60).
 */
class SeaCreatureTrackerZeitTest {

    /** Thirty seconds, the default */
    private static final long P = 30_000L;

    @BeforeEach
    void frisch() {
        SeaCreatureTracker.clockReset();
    }

    @Test
    void catchesCloseTogetherCountTheWholeGap() {
        SeaCreatureTracker.markCatch(1_000L, P);
        SeaCreatureTracker.markCatch(11_000L, P);
        SeaCreatureTracker.markCatch(26_000L, P);
        // The clock starts with the first catch; then 10 s + 15 s
        assertEquals(25_000L, SeaCreatureTracker.sessionMillisAt(26_000L, P));
    }

    @Test
    void aPauseByHandStopsTheClockUntilResume() {
        SeaCreatureTracker.markCatch(1_000L, P);
        SeaCreatureTracker.markCatch(11_000L, P);
        SeaCreatureTracker.togglePause(16_000L, P);
        assertTrue(SeaCreatureTracker.pausedAt(17_000L, P));
        assertEquals(15_000L, SeaCreatureTracker.sessionMillisAt(26_000L, P), "up to the click");
        SeaCreatureTracker.togglePause(100_000L, P);
        assertFalse(SeaCreatureTracker.pausedAt(101_000L, P));
        SeaCreatureTracker.markCatch(104_000L, P);
        assertEquals(19_000L, SeaCreatureTracker.sessionMillisAt(104_000L, P), "the pause itself never counts");
    }

    @Test
    void aGapLongerThanThePauseCountsNothing() {
        SeaCreatureTracker.markCatch(1_000L, P);
        SeaCreatureTracker.markCatch(11_000L, P);
        // 60 s of silence: the clock stood still, the waiting time does not count
        SeaCreatureTracker.markCatch(71_000L, P);
        assertEquals(10_000L, SeaCreatureTracker.sessionMillisAt(71_000L, P));
        // and from the next catch on it runs again
        SeaCreatureTracker.markCatch(76_000L, P);
        assertEquals(15_000L, SeaCreatureTracker.sessionMillisAt(76_000L, P));
    }

    @Test
    void aGapExactlyAtThePauseStillCounts() {
        SeaCreatureTracker.markCatch(1_000L, P);
        SeaCreatureTracker.markCatch(1_000L + P, P);
        assertEquals(P, SeaCreatureTracker.sessionMillisAt(1_000L + P, P));
    }

    @Test
    void theRunningPieceCountsUntilThePauseThenDrops() {
        SeaCreatureTracker.markCatch(1_000L, P);
        SeaCreatureTracker.markCatch(11_000L, P);
        assertEquals(10_000L + 20_000L, SeaCreatureTracker.sessionMillisAt(31_000L, P), "20 s after the catch the clock is running");
        assertEquals(10_000L, SeaCreatureTracker.sessionMillisAt(11_000L + P + 1L, P), "after the pause the waiting time is off again");
    }

    @Test
    void aShorterPauseSettingPausesSooner() {
        long zehn = SeaCreatureTracker.pauseAfterMillis(10);
        SeaCreatureTracker.markCatch(1_000L, zehn);
        SeaCreatureTracker.markCatch(9_000L, zehn);
        // 20 s of silence are already a pause with ten seconds, not yet with thirty
        assertEquals(8_000L, SeaCreatureTracker.sessionMillisAt(29_000L, zehn));
        assertEquals(8_000L + 20_000L, SeaCreatureTracker.sessionMillisAt(29_000L, P));
    }

    @Test
    void changingAreaOrServerStopsTheClockAtOnce() {
        SeaCreatureTracker.markCatch(1_000L, P);
        SeaCreatureTracker.markCatch(11_000L, P);
        // 5 s after the catch there is a warp: the 5 s of waiting do not count
        SeaCreatureTracker.pauseNow();
        assertEquals(10_000L, SeaCreatureTracker.sessionMillisAt(16_000L, P));
        assertTrue(SeaCreatureTracker.pausedAt(16_000L, P));
        // The next catch does not count back over the gap
        SeaCreatureTracker.markCatch(60_000L, P);
        assertEquals(10_000L, SeaCreatureTracker.sessionMillisAt(60_000L, P));
        SeaCreatureTracker.markCatch(65_000L, P);
        assertEquals(15_000L, SeaCreatureTracker.sessionMillisAt(65_000L, P));
        assertFalse(SeaCreatureTracker.pausedAt(65_000L, P));
    }

    @Test
    void pausedOnlyAfterTheClockHasStarted() {
        assertFalse(SeaCreatureTracker.pausedAt(5_000L, P), "before the first catch there is nothing to pause");
        SeaCreatureTracker.markCatch(5_000L, P);
        assertFalse(SeaCreatureTracker.pausedAt(5_000L + P, P), "exactly at the limit it is still running");
        assertTrue(SeaCreatureTracker.pausedAt(5_000L + P + 1L, P));
        SeaCreatureTracker.clockReset();
        assertFalse(SeaCreatureTracker.pausedAt(500_000L, P), "after the reset back to how it was at the start");
    }

    @Test
    void thePauseSettingStaysInsideTheSlider() throws NoSuchFieldException {
        ModConfig.INSTANCE = new ModConfig();
        int vorgabe = ModConfig.INSTANCE.fishing.tracker.pauseAfterSeconds;
        ConfigEditorSlider regler = ModConfig.SeaTrackerCategory.class.getField("pauseAfterSeconds")
                .getAnnotation(ConfigEditorSlider.class);
        assertEquals(10f, regler.minValue(), "the slider starts at 10 s");
        assertEquals(60f, regler.maxValue(), "the slider ends at 60 s");
        assertTrue(vorgabe >= regler.minValue() && vorgabe <= regler.maxValue(), "default within the slider: " + vorgabe);
        // Manually changed values outside are clamped
        assertEquals(10_000L, SeaCreatureTracker.pauseAfterMillis(0));
        assertEquals(10_000L, SeaCreatureTracker.pauseAfterMillis(-5));
        assertEquals(60_000L, SeaCreatureTracker.pauseAfterMillis(600));
        assertEquals(45_000L, SeaCreatureTracker.pauseAfterMillis(45));
    }
}
