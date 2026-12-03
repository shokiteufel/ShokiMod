package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Der Rueckfall fuer die Kaesten (2.9.13): Die Frage "wurde in diesem Bild schon gezeichnet?" - ohne sie zeichnete der Rueckfall zweimal oder gar nicht. */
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
        assertFalse(NearbyOverlay.drawnThisFrame(), "in jedem Bild neu: sonst zeichnete der Rueckfall nach dem ersten Bild nie mehr");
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
