package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The mod's sounds are marked (28.11.2026): "the sounds that come from ShokiMod should still be played" - the alarm from the bite sound and the
 * volume setting must be able to tell them apart from the server's.
 */
class ModSoundTest {

    @Test
    void outsideOfAModSoundNothingIsMarked() {
        assertFalse(ModSound.active());
    }

    @Test
    void whileAModSoundPlaysTheMarkIsSet() {
        boolean[] seen = new boolean[1];
        ModSound.run(() -> seen[0] = ModSound.active());
        assertTrue(seen[0]);
        assertFalse(ModSound.active(), "free again afterwards");
    }

    @Test
    void nestedCallsKeepTheMarkUntilTheOutermostEnds() {
        boolean[] afterInner = new boolean[1];
        ModSound.run(() -> {
            ModSound.run(() -> {
            });
            afterInner[0] = ModSound.active();
        });
        assertTrue(afterInner[0], "the outer sound is still playing");
        assertFalse(ModSound.active());
    }

    @Test
    void theMarkFallsEvenIfPlayingFails() {
        assertThrows(IllegalStateException.class, () -> ModSound.run(() -> {
            throw new IllegalStateException("kaputt");
        }));
        assertFalse(ModSound.active(), "otherwise all later sounds of the server would be marked as the mod's own");
    }

    @Test
    void theMarkBelongsToOneThread() throws InterruptedException {
        boolean[] other = new boolean[] {true};
        ModSound.run(() -> {
            Thread thread = new Thread(() -> other[0] = ModSound.active());
            thread.start();
            try {
                thread.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertEquals(false, other[0], "another thread does not see the mark");
    }
}
