package com.shokiteufel.shokimod.sprung;

import com.shokiteufel.shokimod.data.ModConfig.LeapCustomType;
import com.shokiteufel.shokimod.data.ModConfig.LeapOrder;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shapes of the Leap Menu: colors of the boxes, quarters of the grid, pieces of the wheel, ring made of rows */
class SprungMenueFormenTest {

    private static SprungSpieler s(String name, SprungKlasse klasse) {
        return new SprungSpieler(name, klasse, false);
    }

    // ------------------------------------------------------------------ Colors

    @Test
    void anOrdinaryBoxIsDarkAndBrighterUnderThePointer() {
        assertEquals(SprungFarben.KASTEN, SprungFarben.kasten(false, true, false, true, false, true, false, false));
        assertEquals(SprungFarben.KASTEN_ZEIGER, SprungFarben.kasten(true, true, false, true, false, true, false, false));
    }

    @Test
    void theLastDoorOpenerComesBeforeEverythingElse() {
        assertEquals(SprungFarben.OEFFNER, SprungFarben.kasten(false, true, true, true, true, true, true, true));
        assertEquals(SprungFarben.OEFFNER_ZEIGER, SprungFarben.kasten(true, true, true, true, true, true, true, true));
        // without the setting it does not count
        assertEquals(SprungFarben.KASTEN, SprungFarben.kasten(false, false, true, true, false, true, false, false));
    }

    @Test
    void aDeadPlayerIsTintedRedAndInTheCoreOnlyAfterItOpened() {
        int tot = SprungFarben.kasten(false, false, false, true, true, true, false, false);
        assertNotEquals(SprungFarben.KASTEN, tot);
        // 20 % red in 0x212121: 0x4D (77), 0x1A (26), 0x1A
        assertEquals(0xFF4D1A1A, tot);
        assertEquals(SprungFarben.heller(tot), SprungFarben.kasten(true, false, false, true, true, true, false, false));
        // green in the core, but only with the setting and only when the core is open
        assertEquals(SprungFarben.IM_KERN, SprungFarben.kasten(false, false, false, true, false, true, true, true));
        assertEquals(SprungFarben.KASTEN, SprungFarben.kasten(false, false, false, true, false, true, false, true));
        assertEquals(SprungFarben.KASTEN, SprungFarben.kasten(false, false, false, true, false, false, true, true));
        // a dead player in the core stays red: Noamm's order of precedence
        assertEquals(tot, SprungFarben.kasten(false, false, false, true, true, true, true, true));
    }

    @Test
    void brighterAndDarkerFollowJavaAwtColor() {
        assertEquals(0xFF2F2F2F, SprungFarben.heller(0xFF212121));    // 33 / 0,7 = 47
        assertEquals(0xFF171717, SprungFarben.dunkler(0xFF212121));   // 33 * 0,7 = 23
        assertEquals(0xFF030303, SprungFarben.heller(0xFF000000));    // pure black becomes dark gray
        assertEquals(0xFFFFFFFF, SprungFarben.heller(0xFFFFFFFF));    // at most 255
        assertEquals(0xBEFF8800 & 0xFF000000, SprungFarben.heller(0xBEFF8800) & 0xFF000000, "the opacity stays");
        assertEquals(0xBE212121, SprungFarben.mitDeckkraft(0xFF212121, 190));
    }

    // ------------------------------------------------------------------ Grid

    @Test
    void theGridHasTheQuarterOfTheWindowUnderThePointer() {
        assertEquals(0, SprungGitter.viertel(100, 100, 800, 600));
        assertEquals(1, SprungGitter.viertel(700, 100, 800, 600));
        assertEquals(2, SprungGitter.viertel(100, 500, 800, 600));
        assertEquals(3, SprungGitter.viertel(700, 500, 800, 600));
        assertNull(SprungGitter.viertel(400, 100, 800, 600), "nothing on the center line");
        assertNull(SprungGitter.viertel(100, 300, 800, 600));
    }

    // ------------------------------------------------------------------ Wheel

    @Test
    void theWheelHasFivePiecesAndADeadZoneInTheMiddle() {
        assertNull(SprungRad.platz(0, 0));
        assertNull(SprungRad.platz(3, 3), "within 5 units");
        assertEquals(0, SprungRad.platz(0, -50), "oben");
        assertEquals(1, SprungRad.platz(50, -15), "top right, clockwise");
        assertEquals(2, SprungRad.platz(30, 50), "bottom right");
        assertEquals(3, SprungRad.platz(-30, 50), "bottom left");
        assertEquals(4, SprungRad.platz(-50, -15), "top left");
    }

    @Test
    void theWheelPutsEveryClassOnItsOwnPiece() {
        List<SprungSpieler> team = List.of(
                s("Tank1", SprungKlasse.TANK), s("Mage1", SprungKlasse.MAGE), s("Arch1", SprungKlasse.ARCHER), s("Heal1", SprungKlasse.HEALER),
                s("Bers1", SprungKlasse.BERSERK));
        SprungSpieler[] p = SprungRad.plaetze(team, LeapOrder.CLASS, null, new SprungMenue.Sortierdaten(LeapCustomType.NAME, List.of()));
        assertEquals("Arch1", p[0].name);
        assertEquals("Bers1", p[1].name);
        assertEquals("Heal1", p[2].name);
        assertEquals("Mage1", p[3].name);
        assertEquals("Tank1", p[4].name);
    }

    @Test
    void theWheelFillsAFreePieceWithTheSecondOfAClass() {
        List<SprungSpieler> team = List.of(
                s("Mage2", SprungKlasse.MAGE), s("Mage1", SprungKlasse.MAGE), s("Arch1", SprungKlasse.ARCHER), s("Tank1", SprungKlasse.TANK));
        SprungSpieler[] p = SprungRad.plaetze(team, LeapOrder.CLASS, null, new SprungMenue.Sortierdaten(LeapCustomType.NAME, List.of()));
        // by name: Arch1, Mage1, Mage2, Tank1 - Mage2 finds its piece occupied and moves into the first free one (Berserk)
        assertEquals("Arch1", p[0].name);
        assertEquals("Mage2", p[1].name);
        assertNull(p[2]);
        assertEquals("Mage1", p[3].name);
        assertEquals("Tank1", p[4].name);
    }

    @Test
    void withAnotherOrderTheWheelTakesTheFirstFiveOfTheMenuOrder() {
        List<SprungSpieler> team = List.of(s("Zed", SprungKlasse.TANK), s("Anna", SprungKlasse.MAGE), s("Bert", SprungKlasse.ARCHER));
        SprungSpieler[] p = SprungRad.plaetze(team, LeapOrder.NAME, null, new SprungMenue.Sortierdaten(LeapCustomType.NAME, List.of()));
        assertEquals("Anna", p[0].name);
        assertEquals("Bert", p[1].name);
        assertEquals("Zed", p[2].name);
        assertNull(p[3]);
    }

    // ------------------------------------------------------------------ Ring made of rows

    @Test
    void fiveRingPiecesTileTheRingWithoutGapsOrOverlap() {
        float mx = 100f;
        float my = 100f;
        float innen = 58.5f;
        float aussen = 130f;
        double stueck = Math.PI * 2.0 / 5;
        // All points of the doubled grid that a piece covers, in one set: no point may occur twice
        java.util.Set<Long> gedeckt = new java.util.HashSet<>();
        long summe = 0;
        for (int i = 0; i < 5; i++) {
            double winkel = -Math.PI / 2.0 + i * stueck;
            int[] aus = new int[SprungZeichnen.ringPlatz(aussen)];
            int n = SprungZeichnen.ringZeilen(mx, my, innen, aussen, winkel - stueck / 2.0, winkel + stueck / 2.0, aus);
            for (int k = 0; k < n; k += 3) {
                for (int x = aus[k]; x < aus[k + 1]; x++) {
                    assertTrue(gedeckt.add(((long) x << 32) | (aus[k + 2] & 0xFFFFFFFFL)), "point covered twice: " + x + "," + aus[k + 2]);
                    summe++;
                }
            }
        }
        // The area of the ring in doubled coordinates: pi * (R^2 - r^2) with R = 260, r = 117
        double soll = Math.PI * (260.0 * 260.0 - 117.0 * 117.0);
        assertEquals(soll, (double) summe, soll * 0.01, "the five pieces cover the ring to within one percent");
    }

    @Test
    void aSingleRingPieceStaysInsideItsWedge() {
        float mx = 0f;
        float my = 0f;
        // The piece at the top: from -126 to -54 degrees (center -90, so above the middle)
        double stueck = Math.PI * 2.0 / 5;
        int[] aus = new int[SprungZeichnen.ringPlatz(130f)];
        int n = SprungZeichnen.ringZeilen(mx, my, 58.5f, 130f, -Math.PI / 2.0 - stueck / 2.0, -Math.PI / 2.0 + stueck / 2.0, aus);
        assertTrue(n > 0);
        for (int k = 0; k < n; k += 3) {
            assertTrue(aus[k + 2] < 0, "the upper piece lies entirely above the middle");
        }
    }
}
