package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The fallback for the boxes (2.9.13): the question "has it already been drawn in this frame?" - without it the fallback would draw twice or not at all. */
class NearbyOverlayFallbackTest {

    @BeforeEach
    void newFrame() {
        NearbyOverlay.frameStart();
    }

    @Test
    void aNewFrameStartsWithNothingDrawn() {
        assertFalse(NearbyOverlay.drawnThisFrame());
    }

    @Test
    void drawingMarksTheFrameAsDrawn() {
        NearbyOverlay.markDrawn();
        assertTrue(NearbyOverlay.drawnThisFrame());
    }

    @Test
    void theNextFrameForgetsIt() {
        NearbyOverlay.markDrawn();
        NearbyOverlay.frameStart();
        assertFalse(NearbyOverlay.drawnThisFrame(), "anew in every frame: otherwise the fallback would never draw again after the first frame");
    }

    @Test
    void markingTwiceChangesNothing() {
        NearbyOverlay.markDrawn();
        NearbyOverlay.markDrawn();
        assertTrue(NearbyOverlay.drawnThisFrame());
        NearbyOverlay.frameStart();
        assertFalse(NearbyOverlay.drawnThisFrame());
    }
}
