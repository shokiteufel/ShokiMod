package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fishing > Lava fishing > Water to Lava (29.11.2026): wann ein Modell getauscht wird, wann der Tick neu bauen laesst und welches Quadrat neu gebaut wird */
class LavaFishingTest {

    // ------------------------------------------------------------------ was getauscht wird

    @Test
    void waterIsReplacedOnlyWithTheFunctionOn() {
        assertTrue(LavaFishing.shouldReplace(true, true));
        assertFalse(LavaFishing.shouldReplace(false, true), "ohne Funktion bleibt Wasser Wasser");
    }

    @Test
    void lavaAndEverythingElseIsNeverReplaced() {
        assertFalse(LavaFishing.shouldReplace(true, false), "Lava und leere Fluessigkeit bleiben, wie sie sind");
        assertFalse(LavaFishing.shouldReplace(false, false));
    }

    // ------------------------------------------------------------------ der Tick

    @Test
    void theRebuildComesOnlyWhenTheSwitchChanged() {
        assertTrue(LavaFishing.changed(true, false), "eingeschaltet");
        assertTrue(LavaFishing.changed(false, true), "ausgeschaltet");
        assertFalse(LavaFishing.changed(true, true), "unveraendert an: nichts neu bauen");
        assertFalse(LavaFishing.changed(false, false), "unveraendert aus: nichts neu bauen");
    }

    // ------------------------------------------------------------------ das Quadrat

    @Test
    void theAreaIsASquareAroundThePlayerAsWideAsTheRenderDistancePlusOne() {
        // Spieler bei Block (0, 0): Abschnitt (0, 0); Sichtweite 12 -> Radius 13
        assertArrayEquals(new int[] {-13, -13, 13, 13}, LavaFishing.area(0, 0, 12));
    }

    @Test
    void theAreaUsesSectionCoordinatesOfTheBlockPosition() {
        // Block 40 liegt im Abschnitt 2 (40 >> 4), Block -1 im Abschnitt -1
        assertArrayEquals(new int[] {2 - 3, -1 - 3, 2 + 3, -1 + 3}, LavaFishing.area(40, -1, 2));
    }

    @Test
    void theAreaForANegativeBlockRoundsDownLikeMinecraft() {
        // -17 >> 4 = -2 (nicht -1): Der Abschnitt liegt links von 0, wie in der Welt
        assertEquals(-2 - 2, LavaFishing.area(-17, 0, 1)[0]);
        assertEquals(-2 + 2, LavaFishing.area(-17, 0, 1)[2]);
    }

    @Test
    void aNegativeRenderDistanceStillGivesTheSectionOfThePlayerWithItsBorder() {
        assertArrayEquals(new int[] {-1, -1, 1, 1}, LavaFishing.area(0, 0, -5));
    }

    @Test
    void theAreaIsSymmetricAroundThePlayer() {
        int[] a = LavaFishing.area(100, 200, 8);
        assertEquals(a[2] - (100 >> 4), (100 >> 4) - a[0]);
        assertEquals(a[3] - (200 >> 4), (200 >> 4) - a[1]);
    }
}
