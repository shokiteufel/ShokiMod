package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Since 2.4.9 the glow of the HUD font draws its outline at four instead of eight spots. */
class GlowOffsetsTest {

    @Test
    void theOutlineIsDrawnFourTimes() {
        assertEquals(4, GlowOffsets.OFFSETS.length, "eight passes cost half of the frame time on a large panel");
    }

    @Test
    void everyOffsetIsOnePixelAwayAboveBelowLeftOrRight() {
        Set<String> seen = new HashSet<>();
        for (int[] o : GlowOffsets.OFFSETS) {
            assertEquals(1, Math.abs(o[0]) + Math.abs(o[1]), "exactly one pixel, only horizontal or vertical");
            assertFalse(!seen.add(o[0] + "," + o[1]), "no offset twice");
        }
    }

    @Test
    void allFourDirectionsAreCovered() {
        int left = 0, right = 0, up = 0, down = 0;
        for (int[] o : GlowOffsets.OFFSETS) {
            if (o[0] < 0) left++;
            if (o[0] > 0) right++;
            if (o[1] < 0) up++;
            if (o[1] > 0) down++;
        }
        assertEquals(1, left);
        assertEquals(1, right);
        assertEquals(1, up);
        assertEquals(1, down);
    }
}
