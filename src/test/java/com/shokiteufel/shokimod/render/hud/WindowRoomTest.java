package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.render.hud.WindowRoom.Spot;
import com.shokiteufel.shokimod.render.hud.WindowRoom.Window;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** No panel lies on an open window: smaller, beside it, or gone */
class WindowRoomTest {

    private static final Window CHEST = new Window(200, 120, 376, 342);
    private static final int SCREEN = 576;

    private static Spot fit(float x, float y, float scale, int wide, int high) {
        return WindowRoom.fit(new Spot(x, y, scale), wide, high, CHEST, SCREEN);
    }

    @Test
    void whatDoesNotTouchTheWindowStays() {
        for (Spot own : new Spot[] {new Spot(0, 0, 1), new Spot(151, 200, 1), new Spot(375, 200, 1), new Spot(250, 91, 1), new Spot(250, 342, 1)}) {
            assertSame(own, WindowRoom.fit(own, 50, 30, CHEST, SCREEN), own.toString());
        }
    }

    @Test
    void theTreasureListGetsALittleSmaller() {
        Spot spot = fit(17, 15, 1, 197, 172);
        assertEquals(17, spot.x());
        assertEquals(15, spot.y());
        assertEquals(180 / 197f, spot.scale(), 1e-4);
    }

    @Test
    void onTheRightAndBelowTheFarEdgeStays() {
        Spot right = fit(360, 200, 2, 50, 10);
        assertEquals(460, right.x() + 50 * right.scale(), 1e-3);
        assertTrue(right.x() >= 379);
        Spot below = fit(220, 330, 1, 100, 40);
        assertEquals(370, below.y() + 40 * below.scale(), 1e-3);
        assertTrue(below.y() >= 345);
        assertEquals(220, below.x());
        Spot above = fit(220, 80, 1, 100, 60);
        assertEquals(80, above.y());
        assertEquals(117, above.y() + 60 * above.scale(), 1e-3);
    }

    @Test
    void inTheMiddleOfTheWindowItMovesBesideIt() {
        Spot left = fit(220, 200, 1, 50, 20);
        assertEquals(new Spot(147, 200, 1), left);
        assertEquals(new Spot(379, 200, 1), fit(310, 200, 1, 50, 20));
    }

    @Test
    void withoutAnyRoomItIsGone() {
        assertNull(WindowRoom.fit(new Spot(20, 130, 1), 300, 150, new Window(10, 10, 320, 300), 330));
    }

    /** Whatever the place and the size: nothing is left on the window, and nothing grows */
    @Test
    void neverOnTheWindow() {
        for (int x = -20; x < SCREEN; x += 13) {
            for (int y = 0; y < 360; y += 11) {
                for (int wide : new int[] {8, 60, 190, 400}) {
                    for (int high : new int[] {9, 70, 250}) {
                        Spot spot = fit(x, y, 1, wide, high);
                        if (spot == null) continue;
                        float right = spot.x() + wide * spot.scale(), bottom = spot.y() + high * spot.scale();
                        boolean on = spot.x() < CHEST.right() - 1.01 && right > CHEST.left() + 1.01 && spot.y() < CHEST.bottom() - 1.01 && bottom > CHEST.top() + 1.01;
                        assertTrue(!on && spot.scale() <= 1 && spot.scale() >= 0.5f - 1e-4, x + " " + y + " " + wide + " " + high + " " + spot);
                    }
                }
            }
        }
    }
}
