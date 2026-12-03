package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.CrystalAreas.Area;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Die fuenf Gebiete der Crystal-Hollows-Karte (2.9.5, Wunsch des Users: "bitte die 5 Areas einfuegen, mit den gleichen Farben"): Farben, Lage der Viertel, Teilung und Kreis
 * der Nucleus. Die Farben sind an Skyblockers Kartenbild gemessen (621 mal 621 Punkte, ein Punkt je Block).
 */
class CrystalAreasTest {

    // ------------------------------------------------------------------ die Gebiete und ihre Farben

    @Test
    void thereAreFiveAreasWithTheNamesOfTheGame() {
        assertEquals(5, Area.values().length);
        assertEquals("Jungle", Area.JUNGLE.label);
        assertEquals("Mithril Deposits", Area.MITHRIL_DEPOSITS.label);
        assertEquals("Goblin Holdout", Area.GOBLIN_HOLDOUT.label);
        assertEquals("Precursor Remnants", Area.PRECURSOR_REMNANTS.label);
        assertEquals("Nucleus", Area.NUCLEUS.label);
    }

    @Test
    void theColoursAreTheOnesMeasuredInSkyblockersMapImage() {
        assertEquals(0x2BB673, Area.JUNGLE.rgb);
        assertEquals(0x25AAE1, Area.MITHRIL_DEPOSITS.rgb);
        assertEquals(0x764C29, Area.GOBLIN_HOLDOUT.rgb);
        assertEquals(0x6D6E71, Area.PRECURSOR_REMNANTS.rgb);
        assertEquals(0x662D91, Area.NUCLEUS.rgb);
    }

    @Test
    void noTwoAreasShareAColourAndNoneCarriesAnAlphaByte() {
        Set<Integer> seen = new HashSet<>();
        for (Area area : Area.values()) {
            assertTrue(seen.add(area.rgb), area + " hat eine Farbe, die schon ein anderes Gebiet hat");
            assertEquals(0, area.rgb >>> 24, area + ": RGB, ohne Deckkraft");
        }
    }

    @Test
    void onlyTheNucleusIsNotAQuadrant() {
        for (Area area : Area.values()) {
            assertEquals(area != Area.NUCLEUS, area.isQuadrant(), area.name());
        }
    }

    // ------------------------------------------------------------------ welches Gebiet wo liegt

    @Test
    void theQuadrantsLieWhereSkyblockersEntrancesOfTheNucleusSay() {
        // Die Eingaenge der Nucleus bei Skyblocker: Precursor Remnants (551, 551), Mithril Deposits (551, 475), Goblin Holdout (475, 551)
        assertEquals(Area.PRECURSOR_REMNANTS, CrystalAreas.quadrantAt(551, 551));
        assertEquals(Area.MITHRIL_DEPOSITS, CrystalAreas.quadrantAt(551, 475));
        assertEquals(Area.GOBLIN_HOLDOUT, CrystalAreas.quadrantAt(475, 551));
        assertEquals(Area.JUNGLE, CrystalAreas.quadrantAt(475, 475));
    }

    @Test
    void thoseEntrancesLieInsideTheCircleOfTheNucleusItself() {
        // Sie liegen 52 bis 55 Bloecke von der Mitte entfernt, der Kreis reicht 58,5 weit: dort gilt das Gebiet "Nucleus"
        assertEquals(Area.NUCLEUS, CrystalAreas.areaAt(551, 551));
        assertEquals(Area.NUCLEUS, CrystalAreas.areaAt(551, 475));
        assertEquals(Area.NUCLEUS, CrystalAreas.areaAt(475, 551));
        assertEquals(Area.NUCLEUS, CrystalAreas.areaAt(475, 475));
    }

    @Test
    void aQuadrantIsAlwaysOneOfTheFourAndNeverTheNucleus() {
        for (int x = CrystalPlaces.MIN_XZ; x <= CrystalPlaces.MAX_XZ; x += 31) {
            for (int z = CrystalPlaces.MIN_XZ; z <= CrystalPlaces.MAX_XZ; z += 31) {
                assertTrue(CrystalAreas.quadrantAt(x, z).isQuadrant(), x + "/" + z);
                Area area = CrystalAreas.areaAt(x, z);
                if (area != Area.NUCLEUS) assertEquals(CrystalAreas.quadrantAt(x, z), area, "ausserhalb des Kreises dasselbe: " + x + "/" + z);
            }
        }
    }

    @Test
    void theCornersBelongToTheirQuadrants() {
        assertEquals(Area.JUNGLE, CrystalAreas.areaAt(CrystalPlaces.MIN_XZ, CrystalPlaces.MIN_XZ));
        assertEquals(Area.MITHRIL_DEPOSITS, CrystalAreas.areaAt(CrystalPlaces.MAX_XZ, CrystalPlaces.MIN_XZ));
        assertEquals(Area.GOBLIN_HOLDOUT, CrystalAreas.areaAt(CrystalPlaces.MIN_XZ, CrystalPlaces.MAX_XZ));
        assertEquals(Area.PRECURSOR_REMNANTS, CrystalAreas.areaAt(CrystalPlaces.MAX_XZ, CrystalPlaces.MAX_XZ));
    }

    @Test
    void theMiddleIsTheNucleusAndItsCircleEndsAtTheRadius() {
        assertEquals(Area.NUCLEUS, CrystalAreas.areaAt(CrystalAreas.CENTER, CrystalAreas.CENTER));
        assertEquals(Area.NUCLEUS, CrystalAreas.areaAt(CrystalAreas.CENTER + 58, CrystalAreas.CENTER));
        assertEquals(Area.NUCLEUS, CrystalAreas.areaAt(CrystalAreas.CENTER, CrystalAreas.CENTER - 58));
        assertEquals(Area.PRECURSOR_REMNANTS, CrystalAreas.areaAt(CrystalAreas.CENTER + 59, CrystalAreas.CENTER), "knapp ausserhalb: ein Viertel");
        assertEquals(Area.JUNGLE, CrystalAreas.areaAt(CrystalAreas.CENTER - 59, CrystalAreas.CENTER - 1));
        // Auf der Diagonale reicht der Kreis nur bis 58,5 / wurzel(2) = 41 Bloecke
        assertEquals(Area.NUCLEUS, CrystalAreas.areaAt(CrystalAreas.CENTER + 41, CrystalAreas.CENTER + 41));
        assertEquals(Area.PRECURSOR_REMNANTS, CrystalAreas.areaAt(CrystalAreas.CENTER + 42, CrystalAreas.CENTER + 42));
    }

    // ------------------------------------------------------------------ Teilung, Kreis, Grenzen auf einer Karte

    @Test
    void theMapOfAHundredPointsIsSplitInTheMiddleWithACircleOfNine() {
        assertEquals(50, CrystalAreas.splitAt(100));
        assertEquals(9, CrystalAreas.nucleusRadius(100));
    }

    @Test
    void theSplitIsTheMiddleOfTheWorldOnAnySize() {
        // Bei der Groesse des Bildes von Skyblocker (621): die Mitte bei 310, wie dort
        assertEquals(310, CrystalAreas.splitAt(CrystalPlaces.SPAN));
        for (int size : new int[] {50, 80, 100, 128, 200, 621}) {
            int split = CrystalAreas.splitAt(size);
            assertTrue(Math.abs(split - size / 2.0) <= 1.0, "Teilung bei Groesse " + size + ": " + split);
            assertTrue(CrystalAreas.nucleusRadius(size) < split, "der Kreis liegt in der Mitte, nicht ueber den Rand: " + size);
        }
    }

    @Test
    void theFourQuadrantsCoverTheWholeMapExactlyOnce() {
        for (int size : new int[] {50, 100, 128}) {
            int[][] cover = new int[size][size];
            for (Area area : Area.values()) {
                if (!area.isQuadrant()) continue;
                int[] b = CrystalAreas.quadrantBounds(area, size);
                assertEquals(4, b.length);
                assertTrue(b[0] < b[2] && b[1] < b[3], area + " hat eine Flaeche");
                for (int x = b[0]; x < b[2]; x++) {
                    for (int y = b[1]; y < b[3]; y++) cover[x][y]++;
                }
            }
            for (int x = 0; x < size; x++) {
                for (int y = 0; y < size; y++) assertEquals(1, cover[x][y], "Punkt " + x + "/" + y + " bei Groesse " + size);
            }
        }
    }

    @Test
    void theQuadrantsAreInTheDirectionsTheNamesSay() {
        int size = 100;
        int[] jungle = CrystalAreas.quadrantBounds(Area.JUNGLE, size);
        int[] mithril = CrystalAreas.quadrantBounds(Area.MITHRIL_DEPOSITS, size);
        int[] goblin = CrystalAreas.quadrantBounds(Area.GOBLIN_HOLDOUT, size);
        int[] precursor = CrystalAreas.quadrantBounds(Area.PRECURSOR_REMNANTS, size);
        assertArrayEquals(new int[] {0, 0, 50, 50}, jungle, "oben links");
        assertArrayEquals(new int[] {50, 0, 100, 50}, mithril, "oben rechts");
        assertArrayEquals(new int[] {0, 50, 50, 100}, goblin, "unten links");
        assertArrayEquals(new int[] {50, 50, 100, 100}, precursor, "unten rechts");
    }

    @Test
    void aPointInTheMapIsInTheQuadrantTheWorldSaysItIs() {
        // Dieselbe Umrechnung wie die Karte (CrystalPlaces.mapPos): ein Ort liegt im Viertel seines Gebiets
        int size = 100;
        double[][] samples = {{300, 300}, {700, 300}, {300, 700}, {700, 700}, {250, 450}, {800, 600}};
        for (double[] sample : samples) {
            Area area = CrystalAreas.areaAt(sample[0], sample[1]);
            int px = CrystalPlaces.mapPos(sample[0], size);
            int py = CrystalPlaces.mapPos(sample[1], size);
            int[] b = CrystalAreas.quadrantBounds(area, size);
            assertTrue(px >= b[0] && px < b[2] && py >= b[1] && py < b[3], area + " bei " + sample[0] + "/" + sample[1] + " -> Punkt " + px + "/" + py);
        }
    }

    @Test
    void theNucleusHasNoBoundsOfAQuadrant() {
        assertNull(CrystalAreas.quadrantBounds(Area.NUCLEUS, 100));
    }

    // ------------------------------------------------------------------ der Kreis, Zeile fuer Zeile

    @Test
    void theCircleOfNineIsNineteenWideInTheMiddleAndRoundAtTheEnds() {
        int[] rows = CrystalAreas.halfWidths(9);
        assertEquals(19, rows.length);
        assertEquals(9, rows[9], "die Mitte reicht bis zum Halbmesser");
        assertEquals(3, rows[0], "oben und unten ein kurzes Stueck");
        assertEquals(3, rows[18]);
    }

    @Test
    void theCircleIsSymmetricAndNeverNarrowsTowardsTheMiddle() {
        for (int radius : new int[] {1, 2, 5, 9, 10, 20}) {
            int[] rows = CrystalAreas.halfWidths(radius);
            assertEquals(2 * radius + 1, rows.length);
            for (int i = 0; i < rows.length; i++) {
                assertEquals(rows[i], rows[rows.length - 1 - i], "Halbmesser " + radius + " Zeile " + i);
                assertTrue(rows[i] >= 0 && rows[i] <= radius, "Halbmesser " + radius + " Zeile " + i);
            }
            for (int i = 1; i <= radius; i++) {
                assertTrue(rows[i] >= rows[i - 1], "von oben zur Mitte wird es breiter: Halbmesser " + radius);
            }
            assertEquals(radius, rows[radius]);
        }
    }

    @Test
    void theOuterRingIsAlwaysAtLeastAsWideAsTheCircleItFrames() {
        int[] inner = CrystalAreas.halfWidths(9);
        int[] outer = CrystalAreas.halfWidths(10);
        for (int dy = -9; dy <= 9; dy++) {
            assertTrue(outer[dy + 10] >= inner[dy + 9], "Zeile " + dy);
        }
        assertEquals(10, outer[10]);
    }

    @Test
    void aCircleOfZeroIsASinglePoint() {
        assertArrayEquals(new int[] {0}, CrystalAreas.halfWidths(0));
    }

    // ------------------------------------------------------------------ Schrift

    @Test
    void theTextIsDarkOnLightGroundAndLightOnDarkGround() {
        assertEquals(0xFF000000, CrystalAreas.labelColour(Area.JUNGLE.rgb), "schwarz auf Gruen");
        assertEquals(0xFF000000, CrystalAreas.labelColour(Area.MITHRIL_DEPOSITS.rgb), "schwarz auf Blau");
        assertEquals(0xFFFFFFFF, CrystalAreas.labelColour(Area.GOBLIN_HOLDOUT.rgb), "weiss auf Braun");
        assertEquals(0xFFFFFFFF, CrystalAreas.labelColour(Area.PRECURSOR_REMNANTS.rgb), "weiss auf Grau");
        assertEquals(0xFFFFFFFF, CrystalAreas.labelColour(Area.NUCLEUS.rgb), "weiss auf Violett");
        assertEquals(0xFF000000, CrystalAreas.labelColour(0xFFFFFF));
        assertEquals(0xFFFFFFFF, CrystalAreas.labelColour(0x000000));
    }

    @Test
    void theNamesAreSplitIntoOneWordPerLine() {
        assertArrayEquals(new String[] {"Jungle"}, CrystalAreas.lines(Area.JUNGLE));
        assertArrayEquals(new String[] {"Mithril", "Deposits"}, CrystalAreas.lines(Area.MITHRIL_DEPOSITS));
        assertArrayEquals(new String[] {"Goblin", "Holdout"}, CrystalAreas.lines(Area.GOBLIN_HOLDOUT));
        assertArrayEquals(new String[] {"Precursor", "Remnants"}, CrystalAreas.lines(Area.PRECURSOR_REMNANTS));
        for (Area area : Area.values()) {
            for (String line : CrystalAreas.lines(area)) assertFalse(line.isEmpty() || line.contains(" "), area + ": " + line);
        }
    }
}
