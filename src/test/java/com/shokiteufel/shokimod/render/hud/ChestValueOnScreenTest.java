package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChestValueOnScreenTest {

    @Test
    void aPanelThatFitsStaysAsItIs() {
        WindowRoom.Spot own = new WindowRoom.Spot(100, 20, 1);
        assertEquals(own, ChestValueHud.onScreen(own, 200, 640));
    }

    @Test
    void aLittleTooWideGetsSmallerAtTheSamePlace() {
        WindowRoom.Spot spot = ChestValueHud.onScreen(new WindowRoom.Spot(440, 20, 1), 220, 640);
        assertEquals(440, spot.x());
        assertTrue(440 + 220 * spot.scale() <= 638.01);
    }

    @Test
    void farTooWideAlsoMovesToTheLeft() {
        WindowRoom.Spot spot = ChestValueHud.onScreen(new WindowRoom.Spot(600, 20, 1), 200, 640);
        assertEquals(0.7f, spot.scale(), 1e-6);
        assertTrue(spot.x() + 200 * spot.scale() <= 638.01);
    }
}
