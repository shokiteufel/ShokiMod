package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The sound of the Fire Veil: each of the two features (overlay, timer) has its own */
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
        assertFalse(FireVeil.soundWanted(true, false, false, true), "overlay without sound, timer off: silent");
        assertFalse(FireVeil.soundWanted(false, true, true, false), "timer without sound, overlay off: silent");
        assertFalse(FireVeil.soundWanted(true, false, true, false), "both without sound");
    }

    @Test
    void nothingOnMeansNoSound() {
        assertFalse(FireVeil.soundWanted(false, true, false, true), "both features off, even if the sound switches are on");
    }

    @Test
    void oneSoundIsEnoughWhenBothAreOn() {
        assertTrue(FireVeil.soundWanted(true, false, true, true));
        assertTrue(FireVeil.soundWanted(true, true, true, false));
    }
}
