package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sven tier V (2.13.18): phase 1 marks the wolf he is inside; below that everything rests as long as he is invisible. */
class SvenT5Test {

    @BeforeEach
    void freshFight() {
        SvenT5.reset();
    }

    @Test
    void onlyTheTierFiveBossCounts() {
        assertTrue(SvenT5.isBoss("[Lv512] ☠ Packmaster Soul 60M/60M❤", null));
        assertTrue(SvenT5.isBoss("[Lv487] ☠ Sven Packmaster 60M/60M❤", "Sven Packmaster V"));
        assertFalse(SvenT5.isBoss("[Lv200] ☠ Sven Packmaster 2M/2M❤", "Sven Packmaster IV"));
        assertFalse(SvenT5.isBoss("[Lv200] ☠ Sven Packmaster 2M/2M❤", null));
        assertFalse(SvenT5.isBoss("[Lv377] Atoned Horror 10M/10M❤", "Sven Packmaster V"));
        assertFalse(SvenT5.isBoss(null, "Sven Packmaster V"));
    }

    @Test
    void theFirstPhaseEndsAtTwoThirds() {
        assertTrue(SvenT5.firstPhase("[Lv512] ☠ Packmaster Soul 60M/60M❤"));
        assertTrue(SvenT5.firstPhase("§c☠ §bPackmaster Soul §a40.1M§f/§a60M§c❤"), "with color codes");
        assertFalse(SvenT5.firstPhase("☠ Packmaster Soul 40M/60M❤"), "from exactly two thirds on, the second one counts");
        assertFalse(SvenT5.firstPhase("☠ Packmaster Soul 38.7M/60M❤"));
        assertTrue(SvenT5.firstPhase("☠ Packmaster Soul 45.2M❤"), "without a maximum value, 60M applies");
        assertFalse(SvenT5.firstPhase("☠ Packmaster Soul 900k❤"));
        assertTrue(SvenT5.firstPhase("☠ Packmaster Soul 41,000,000/60,000,000❤"));
        assertFalse(SvenT5.firstPhase("☠ Packmaster Soul"), "without a number no wolf is given away");
        assertFalse(SvenT5.firstPhase(null));
    }

    @Test
    void theWolfAtTheHitboxIsTheHost() {
        assertEquals(1, SvenT5.hostOf(new double[] {2.4, 0.1, 3.0}));
        assertEquals(0, SvenT5.hostOf(new double[] {0.9}));
        assertEquals(-1, SvenT5.hostOf(new double[] {1.2, 3.0}), "none close enough");
        assertEquals(-1, SvenT5.hostOf(new double[] {0.30, 0.45}), "two almost equally close: better none");
        assertEquals(-1, SvenT5.hostOf(new double[0]));
        assertEquals(1, SvenT5.hostOf(new double[] {0.5, 0.0}));
    }

    @Test
    void theFirstPhaseShowsTheWolfInsteadOfTheHitbox() {
        assertEquals(SvenT5.View.BOSS, SvenT5.view(false, true, false), "visible: himself");
        assertEquals(SvenT5.View.HOST, SvenT5.view(true, true, true));
        assertEquals(SvenT5.View.NOTHING, SvenT5.view(true, true, false), "no unambiguous wolf: nothing, never the hitbox");
    }

    @Test
    void belowTwoThirdsNothingShowsUntilHeIsVisibleAgain() {
        assertEquals(SvenT5.View.BOSS, SvenT5.view(false, true, false));
        assertEquals(SvenT5.View.NOTHING, SvenT5.view(true, false, true), "not the wolf either");
        assertEquals(SvenT5.View.BOSS, SvenT5.view(false, false, false), "back again");
    }

    @Test
    void aBossThatWasNeverVisibleIsShownAsBefore() {
        assertEquals(SvenT5.View.BOSS, SvenT5.view(true, true, false));
        SvenT5.view(false, true, false);
        SvenT5.reset();
        assertEquals(SvenT5.View.BOSS, SvenT5.view(true, false, false), "new fight, nothing remembered");
    }
}
