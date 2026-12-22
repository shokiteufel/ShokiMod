package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NearbyOverlayFillTest {

    @Test
    void aWindowAsLargeAsTheScreenIsAnOverview() {
        assertTrue(NearbyOverlay.fillsScreen(0, 0, 960, 540, 960, 540));
        assertTrue(NearbyOverlay.fillsScreen(-4, 0, 970, 540, 960, 540));
    }

    @Test
    void anOrdinaryChestWindowIsNot() {
        assertFalse(NearbyOverlay.fillsScreen(392, 159, 176, 222, 960, 540));
        assertFalse(NearbyOverlay.fillsScreen(0, 0, 176, 222, 0, 0));
    }
}
