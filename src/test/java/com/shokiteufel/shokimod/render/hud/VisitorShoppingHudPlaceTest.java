package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.render.hud.VisitorShoppingHud.Placement;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The visitors' shopping list does not reach onto the window while a window is open (user's picture, 09.12.) */
class VisitorShoppingHudPlaceTest {

    // An inventory: left at 348, 176 wide, from 20 to 186
    private static final int LEFT = 348;
    private static final int TOP = 20;
    private static final int BOTTOM = 186;

    @Test
    void aListOnTheWindowMovesBesideItAndShrinks() {
        // 460 wide at size 1: reaches over the window; on the left 348 - 42 - 2 = 304 pixels remain
        Placement placed = VisitorShoppingHud.place(20, 30, 1.0f, 460, 120, LEFT, TOP, BOTTOM);

        assertEquals(304f / 460f, placed.scale(), 0.001f);
        assertTrue(placed.x() + Math.round(460 * placed.scale()) <= LEFT - VisitorShoppingHud.GAP, "the right edge is in front of the window");
        assertTrue(placed.x() >= VisitorShoppingHud.MARGIN);
    }

    @Test
    void aListBesideTheWindowStaysAsSet() {
        Placement placed = VisitorShoppingHud.place(10, 30, 1.0f, 200, 120, LEFT, TOP, BOTTOM);

        assertEquals(new Placement(10, 1.0f), placed);
    }

    @Test
    void aListAboveOrBelowTheWindowStaysAsSet() {
        assertEquals(new Placement(300, 1.0f), VisitorShoppingHud.place(300, 0, 1.0f, 200, 18, LEFT, TOP, BOTTOM));
        assertEquals(new Placement(300, 1.0f), VisitorShoppingHud.place(300, 190, 1.0f, 200, 50, LEFT, TOP, BOTTOM));
    }

    @Test
    void aListRightOfTheWindowStaysAsSet() {
        assertEquals(new Placement(LEFT + 176, 1.0f), VisitorShoppingHud.place(LEFT + 176, 30, 1.0f, 100, 100, LEFT, TOP, BOTTOM));
    }

    @Test
    void aShortListThatOnlyReachesIntoTheWindowKeepsItsSize() {
        // 100 wide from 320: reaches 72 pixels into it, but has enough space on the left
        Placement placed = VisitorShoppingHud.place(320, 30, 1.0f, 100, 100, LEFT, TOP, BOTTOM);

        assertEquals(1.0f, placed.scale());
        assertEquals(LEFT - 100 - VisitorShoppingHud.GAP, placed.x());
    }

    @Test
    void neverSmallerThanTheFloor() {
        // Too little space on the left: 100 - 44 = 56 pixels for 460 - the size stays at the lower limit
        Placement placed = VisitorShoppingHud.place(0, 30, 1.0f, 460, 120, 100, TOP, BOTTOM);

        assertEquals(VisitorShoppingHud.MIN_FIT, placed.scale());
        assertEquals(VisitorShoppingHud.MARGIN, placed.x());
    }

    @Test
    void neverLargerThanChosen() {
        Placement placed = VisitorShoppingHud.place(300, 30, 0.8f, 100, 100, LEFT, TOP, BOTTOM);

        assertEquals(0.8f, placed.scale());
    }
}
