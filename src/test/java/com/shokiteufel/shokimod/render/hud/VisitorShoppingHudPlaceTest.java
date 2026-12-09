package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.render.hud.VisitorShoppingHud.Placement;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Die Einkaufsliste der Besucher ragt bei offenem Fenster nicht auf das Fenster (Bild des Users, 09.12.) */
class VisitorShoppingHudPlaceTest {

    // Ein Inventar: links bei 348, 176 breit, von 20 bis 186
    private static final int LEFT = 348;
    private static final int TOP = 20;
    private static final int BOTTOM = 186;

    @Test
    void aListOnTheWindowMovesBesideItAndShrinks() {
        // 460 breit bei Größe 1: ragt über das Fenster; links bleiben 348 - 42 - 2 = 304 Punkte
        Placement placed = VisitorShoppingHud.place(20, 30, 1.0f, 460, 120, LEFT, TOP, BOTTOM);

        assertEquals(304f / 460f, placed.scale(), 0.001f);
        assertTrue(placed.x() + Math.round(460 * placed.scale()) <= LEFT - VisitorShoppingHud.GAP, "der rechte Rand liegt vor dem Fenster");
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
        // 100 breit ab 320: ragt 72 Punkte hinein, hat aber links Platz genug
        Placement placed = VisitorShoppingHud.place(320, 30, 1.0f, 100, 100, LEFT, TOP, BOTTOM);

        assertEquals(1.0f, placed.scale());
        assertEquals(LEFT - 100 - VisitorShoppingHud.GAP, placed.x());
    }

    @Test
    void neverSmallerThanTheFloor() {
        // Zu wenig Platz links: 100 - 44 = 56 Punkte für 460 - die Größe bleibt bei der Untergrenze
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
