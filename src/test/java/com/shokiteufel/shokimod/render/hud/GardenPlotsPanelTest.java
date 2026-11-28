package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Die Karte der Plots als Raster (28.11.2026, "eher wie das Fenster Configure Plots"): Mass, Klick auf ein Feld, Rahmen, Grund und die Zeile unter dem Raster */
class GardenPlotsPanelTest {

    // ------------------------------------------------------------------ Mass

    @Test
    void theGridIsFiveFieldsWideAndHigh() {
        assertEquals(22, GardenPlotsPanel.CELL);
        assertEquals(110, GardenPlotsPanel.GRID);
    }

    @Test
    void theBoxIsAsWideAsTheGridPlusTheMargin() {
        assertEquals(110 + 8, GardenPlotsPanel.widthFor(60), "die Ueberschrift ist schmaler als das Raster");
        assertEquals(150 + 8, GardenPlotsPanel.widthFor(150), "eine breitere Ueberschrift macht den Kasten breiter");
        assertEquals(4 + 10 + 3 + 110 + 3 + 10 + 4, GardenPlotsPanel.heightFor(), "Rand, Ueberschrift, Raster, Zeile darunter, Rand");
    }

    @Test
    void theGridIsCentredUnderAWiderTitle() {
        assertEquals(4, GardenPlotsPanel.gridLeft(60));
        assertEquals(4 + (150 - 110) / 2, GardenPlotsPanel.gridLeft(150));
        assertEquals(4 + 10 + 3, GardenPlotsPanel.gridTop());
    }

    @Test
    void theBoxDoesNotChangeItsSizeWithTheContent() {
        Set<Integer> none = Set.of();
        Set<Integer> many = Set.of(1, 2, 3, 4, 5, 6, 7, 8);
        GardenPlotsPanel quiet = new GardenPlotsPanel(none, -1, plot -> null, false);
        GardenPlotsPanel busy = new GardenPlotsPanel(many, 5, plot -> null, true);
        assertEquals(quiet.height(), busy.height(), "sonst spraengen der Kasten beim Zeigen auf ein Feld oder bei einem Befall");
        assertFalse(quiet.isEmpty());
    }

    // ------------------------------------------------------------------ Klick

    @Test
    void aPointInAFieldGivesThatPlot() {
        int left = GardenPlotsPanel.gridLeft(60);
        int top = GardenPlotsPanel.gridTop();
        int cell = GardenPlotsPanel.CELL;
        assertEquals(21, GardenPlotsPanel.plotAt(left + cell / 2.0, top + cell / 2.0, left), "oben links");
        assertEquals(22, GardenPlotsPanel.plotAt(left + 4 * cell + cell / 2.0, top + cell / 2.0, left), "oben rechts");
        assertEquals(0, GardenPlotsPanel.plotAt(left + 2 * cell + cell / 2.0, top + 2 * cell + cell / 2.0, left), "die Mitte ist die Scheune");
        assertEquals(24, GardenPlotsPanel.plotAt(left + 4 * cell + cell / 2.0, top + 4 * cell + cell / 2.0, left), "unten rechts");
        assertEquals(12, GardenPlotsPanel.plotAt(left + 2 * cell + 1, top + 4 * cell + 1, left), "unten Mitte");
    }

    @Test
    void theFieldsHaveNoGapBetweenThem() {
        int left = GardenPlotsPanel.gridLeft(60);
        int top = GardenPlotsPanel.gridTop();
        int cell = GardenPlotsPanel.CELL;
        assertEquals(21, GardenPlotsPanel.plotAt(left + cell - 0.1, top + 1, left), "der letzte Punkt des ersten Felds");
        assertEquals(13, GardenPlotsPanel.plotAt(left + cell, top + 1, left), "der erste Punkt des zweiten");
    }

    @Test
    void aPointOutsideTheGridGivesNoPlot() {
        int left = GardenPlotsPanel.gridLeft(60);
        int top = GardenPlotsPanel.gridTop();
        assertEquals(-1, GardenPlotsPanel.plotAt(left - 0.1, top + 5, left), "links davon");
        assertEquals(-1, GardenPlotsPanel.plotAt(left + 5, top - 0.1, left), "darueber, in der Ueberschrift");
        assertEquals(-1, GardenPlotsPanel.plotAt(left + GardenPlotsPanel.GRID, top + 5, left), "rechts davon");
        assertEquals(-1, GardenPlotsPanel.plotAt(left + 5, top + GardenPlotsPanel.GRID, left), "darunter, in der Zeile");
        assertEquals(-1, GardenPlotsPanel.plotAt(-50, -50, left));
    }

    @Test
    void theBarnIsAValidPlotNotTheNoAnswer() {
        int left = GardenPlotsPanel.gridLeft(60);
        int top = GardenPlotsPanel.gridTop();
        int barn = GardenPlotsPanel.plotAt(left + 2 * GardenPlotsPanel.CELL + 5, top + 2 * GardenPlotsPanel.CELL + 5, left);
        assertEquals(0, barn);
        assertTrue(barn >= 0, "die Scheune (0) darf nicht mit 'kein Plot' (-1) verwechselt werden: /plottp barn");
    }

    // ------------------------------------------------------------------ Zustand

    @Test
    void theFramesFollowTheState() {
        assertArrayEquals(new int[] {0, 0}, GardenPlotsPanel.frame(false, false), "ein gewoehnlicher Plot hat keinen Rahmen");
        assertArrayEquals(new int[] {HudColours.RED, HudColours.RED}, GardenPlotsPanel.frame(true, false), "befallen: rot");
        assertArrayEquals(new int[] {HudColours.GREEN, HudColours.GREEN}, GardenPlotsPanel.frame(false, true), "hier: gruen");
        assertArrayEquals(new int[] {HudColours.RED, HudColours.GREEN}, GardenPlotsPanel.frame(true, true), "beides: rot aussen, gruen innen");
    }

    @Test
    void theBackgroundIsTintedByTheStateAndBrightUnderThePointer() {
        int plain = GardenPlotsPanel.background(false, false, false);
        int bad = GardenPlotsPanel.background(false, true, false);
        int here = GardenPlotsPanel.background(false, false, true);
        int hover = GardenPlotsPanel.background(true, false, false);
        assertEquals(4, Set.of(plain, bad, here, hover).size(), "vier verschiedene Gruende");
        assertEquals(bad, GardenPlotsPanel.background(false, true, true), "befallen geht vor 'hier'");
        assertEquals(hover, GardenPlotsPanel.background(true, true, true), "unter dem Zeiger geht allem vor");
    }

    // ------------------------------------------------------------------ Zeile unter dem Raster

    @Test
    void pointingAtAFieldShowsItsNumber() {
        assertEquals("§7Plot 12", GardenPlotsPanel.caption(12, false, 0, true));
        assertEquals("§7Plot 7", GardenPlotsPanel.caption(7, false, 3, true), "der Zeiger geht vor der Zahl der befallenen");
        assertEquals("§7Barn", GardenPlotsPanel.caption(0, false, 0, true), "die Scheune hat keine Nummer");
        assertEquals("§7Plot 4 §c(infested)", GardenPlotsPanel.caption(4, true, 1, true));
    }

    @Test
    void withoutThePointerTheLineCountsTheInfestedPlots() {
        assertEquals("§c3 infested", GardenPlotsPanel.caption(-1, false, 3, true));
        assertEquals("§c1 infested", GardenPlotsPanel.caption(-1, false, 1, false), "der Befall geht vor dem Hinweis auf die Symbole");
    }

    @Test
    void withoutIconsAndWithoutPestsTheLineSaysHowToGetTheIcons() {
        assertEquals("§8Open Configure Plots for icons", GardenPlotsPanel.caption(-1, false, 0, false));
    }

    @Test
    void withIconsAndNothingElseTheLineIsEmpty() {
        assertEquals("", GardenPlotsPanel.caption(-1, false, 0, true));
    }
}
