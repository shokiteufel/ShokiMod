package com.shokiteufel.shokimod.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Effects only run down while you are in SkyBlock: a pause is added to every end that was still ahead */
class EffectsOnlineClockTest {

    private static final long HOUR = 3_600_000L;

    @Test
    void aPauseIsAddedToARunningEffect() {
        // Left with one hour remaining, back eight hours later: still one hour
        long lastOnline = 1_000_000L;
        long now = lastOnline + 8 * HOUR;
        assertEquals(now + HOUR, EffectsTracker.afterPause(lastOnline + HOUR, lastOnline, now));
    }

    @Test
    void anEffectThatHadRunOutStaysRunOut() {
        assertEquals(900_000L, EffectsTracker.afterPause(900_000L, 1_000_000L, 1_000_000L + HOUR));
        assertEquals(0L, EffectsTracker.afterPause(0L, 1_000_000L, 1_000_000L + HOUR));
    }

    @Test
    void aShortPauseCounts() {
        long lastOnline = 1_000_000L;
        assertEquals(lastOnline + HOUR, EffectsTracker.afterPause(lastOnline + HOUR, lastOnline, lastOnline + EffectsTracker.PAUSE_MILLIS - 1));
        assertEquals(lastOnline + HOUR + EffectsTracker.PAUSE_MILLIS, EffectsTracker.afterPause(lastOnline + HOUR, lastOnline, lastOnline + EffectsTracker.PAUSE_MILLIS));
    }

    @Test
    void withoutARememberedTimeOrWithAClockSetBackNothingChanges() {
        assertEquals(5_000_000L, EffectsTracker.afterPause(5_000_000L, 0L, 9_000_000L));
        assertEquals(5_000_000L, EffectsTracker.afterPause(5_000_000L, 2_000_000L, 1_000_000L));
    }

    @Test
    void onThePrivateIslandEverySecondIsAdded() {
        long lastOnline = 1_000_000L;
        assertEquals(lastOnline + HOUR + 1000L, EffectsTracker.afterPause(lastOnline + HOUR, lastOnline, lastOnline + 1000L, true));
        assertEquals(lastOnline + HOUR, EffectsTracker.afterPause(lastOnline + HOUR, lastOnline, lastOnline + 1000L, false));
        // An effect that had run out stays so there too
        assertEquals(900_000L, EffectsTracker.afterPause(900_000L, lastOnline, lastOnline + 1000L, true));
    }
}
