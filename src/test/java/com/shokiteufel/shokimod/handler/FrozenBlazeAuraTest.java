package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Requested by the user (18.11.): the aura timer from Riccio Fishing Utils, under Fishing > Frozen Blaze.
 *
 * The rule (from there): the aura needs movement of the view AND of the body, each within thirty seconds; the remaining time is the
 * shorter of the two. When the set is put on, both clocks start over.
 */
class FrozenBlazeAuraTest {

    private static final long T0 = 1_000_000L;
    private static final long S = 1_000L;

    @BeforeEach
    void frisch() {
        FrozenBlaze.auraReset();
    }

    /** Put the set on and stand once: both clocks are at T0 */
    private static void putOn() {
        FrozenBlaze.observe(true, false, 10f, 20f, 1.0, 64.0, 2.0, T0);
    }

    private static long left(long now) {
        return FrozenBlaze.auraLeftMillis(now, FrozenBlaze.lookedAtForTests(), FrozenBlaze.movedAtForTests());
    }

    @Test
    void standingStillCountsDownFromThirtySeconds() {
        putOn();
        assertEquals(30 * S, left(T0));
        assertEquals(20 * S, left(T0 + 10 * S));
        assertEquals(0L, left(T0 + 30 * S));
        assertEquals(0L, left(T0 + 90 * S), "never below zero");
    }

    @Test
    void movingBodyAndViewTogetherStartsOver() {
        putOn();
        FrozenBlaze.observe(true, true, 11f, 20f, 2.0, 64.0, 2.0, T0 + 20 * S);
        assertEquals(30 * S, left(T0 + 20 * S));
        assertEquals(25 * S, left(T0 + 25 * S));
    }

    @Test
    void movingOnlyTheViewIsNotEnough() {
        putOn();
        // After twenty seconds only the mouse: the body clock keeps running
        FrozenBlaze.observe(true, true, 11f, 20f, 1.0, 64.0, 2.0, T0 + 20 * S);
        assertEquals(10 * S, left(T0 + 20 * S));
        // Whoever only looks the whole time still loses the aura after thirty seconds
        for (long t = 21; t <= 40; t++) FrozenBlaze.observe(true, true, 11f + t, 20f, 1.0, 64.0, 2.0, T0 + t * S);
        assertEquals(0L, left(T0 + 40 * S));
    }

    @Test
    void movingOnlyTheBodyIsNotEnough() {
        putOn();
        FrozenBlaze.observe(true, true, 10f, 20f, 5.0, 64.0, 2.0, T0 + 20 * S);
        assertEquals(10 * S, left(T0 + 20 * S));
        for (long t = 21; t <= 40; t++) FrozenBlaze.observe(true, true, 10f, 20f, 5.0 + t, 64.0, 2.0, T0 + t * S);
        assertEquals(0L, left(T0 + 40 * S));
    }

    @Test
    void jumpingChangesTheBodyAndThePitchChangesTheView() {
        putOn();
        // Height counts as movement of the body, pitch as movement of the view
        FrozenBlaze.observe(true, true, 10f, 25f, 1.0, 65.0, 2.0, T0 + 12 * S);
        assertEquals(30 * S, left(T0 + 12 * S));
    }

    @Test
    void thePositionOfTheFirstTickIsOnlyRemembered() {
        // Without a previous position there is nothing to compare: the first tick does not count as movement
        FrozenBlaze.observe(false, false, 10f, 20f, 1.0, 64.0, 2.0, T0);
        assertEquals(0L, FrozenBlaze.lookedAtForTests());
        assertEquals(0L, FrozenBlaze.movedAtForTests());
    }

    @Test
    void takingTheSetOffAndOnAgainRefreshesBothClocks() {
        putOn();
        // Stand for twenty seconds, set off (the clocks keep running unnoticed), on again after 40 seconds
        FrozenBlaze.observe(false, true, 10f, 20f, 1.0, 64.0, 2.0, T0 + 20 * S);
        FrozenBlaze.observe(true, false, 10f, 20f, 1.0, 64.0, 2.0, T0 + 40 * S);
        assertEquals(30 * S, left(T0 + 40 * S));
    }

    @Test
    void secondsAreRoundedUpAndZeroMeansOff() {
        assertEquals(30, FrozenBlaze.auraSeconds(30 * S));
        assertEquals(30, FrozenBlaze.auraSeconds(29_001L));
        assertEquals(29, FrozenBlaze.auraSeconds(29_000L));
        assertEquals(1, FrozenBlaze.auraSeconds(1L));
        assertEquals(0, FrozenBlaze.auraSeconds(0L));
        assertEquals(0, FrozenBlaze.auraSeconds(-5L));
    }

    @Test
    void theClockNeverShowsMoreThanThirtySeconds() {
        // A clock that jumps backwards once must not yield a remaining time of more than thirty seconds
        assertEquals(30 * S, FrozenBlaze.auraLeftMillis(T0 - 5 * S, T0, T0));
    }
}
