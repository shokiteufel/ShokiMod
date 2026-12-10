package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Der Ton des Fire Veil: jede der zwei Funktionen (Overlay, Timer) hat ihren eigenen */
class FireVeilTimerTest {

    @Test
    void theTimerSoundWorksWithoutTheOverlay() {
        assertTrue(FireVeil.soundWanted(false, true, true, true));
        assertTrue(FireVeil.soundWanted(false, false, true, true));
    }

    @Test
    void theOverlaySoundStillWorksWithoutTheTimer() {
        assertTrue(FireVeil.soundWanted(true, true, false, true));
        assertTrue(FireVeil.soundWanted(true, true, false, false));
    }

    @Test
    void aSwitchedOffSoundStaysQuiet() {
        assertFalse(FireVeil.soundWanted(true, false, false, true), "Overlay ohne Ton, Timer aus: still");
        assertFalse(FireVeil.soundWanted(false, true, true, false), "Timer ohne Ton, Overlay aus: still");
        assertFalse(FireVeil.soundWanted(true, false, true, false), "beide ohne Ton");
    }

    @Test
    void nothingOnMeansNoSound() {
        assertFalse(FireVeil.soundWanted(false, true, false, true), "beide Funktionen aus, auch wenn die Tonschalter an stehen");
    }

    @Test
    void oneSoundIsEnoughWhenBothAreOn() {
        assertTrue(FireVeil.soundWanted(true, false, true, true));
        assertTrue(FireVeil.soundWanted(true, true, true, false));
    }
}
