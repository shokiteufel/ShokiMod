package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The map of the plots as a grid (28.11.2026, "more like the Configure Plots window"): dimensions, click on a field, frame, background and the line below the grid */
class GardenPlotsPanelTest {

    // ------------------------------------------------------------------ Dimensions

    @Test
    void theGridIsFiveFieldsWideAndHigh() {
        assertEquals(22, GardenPlotsPanel.CELL);
        assertEquals(110, GardenPlotsPanel.GRID);
    }

    @Test
    void theBoxIsAsWideAsTheGridPlusTheMargin() {
        assertEquals(110 + 8, GardenPlotsPanel.widthFor(60), "the heading is narrower than the grid");
        assertEquals(150 + 8, GardenPlotsPanel.widthFor(150), "a wider heading makes the box wider");
        assertEquals(4 + 10 + 3 + 110 + 3 + 10 + 4, GardenPlotsPanel.heightFor(), "border, heading, grid, line below, border");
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
        assertEquals(quiet.height(), busy.height(), "otherwise the box would jump when pointing at a field or during an infestation");
        assertFalse(quiet.isEmpty());
    }

    // ------------------------------------------------------------------ Click

    @Test
    void aPointInAFieldGivesThatPlot() {
        int left = GardenPlotsPanel.gridLeft(60);
        int top = GardenPlotsPanel.gridTop();
        int cell = GardenPlotsPanel.CELL;
        assertEquals(21, GardenPlotsPanel.plotAt(left + cell / 2.0, top + cell / 2.0, left), "top left");
        assertEquals(22, GardenPlotsPanel.plotAt(left + 4 * cell + cell / 2.0, top + cell / 2.0, left), "top right");
        assertEquals(0, GardenPlotsPanel.plotAt(left + 2 * cell + cell / 2.0, top + 2 * cell + cell / 2.0, left), "the middle is the barn");
        assertEquals(24, GardenPlotsPanel.plotAt(left + 4 * cell + cell / 2.0, top + 4 * cell + cell / 2.0, left), "bottom right");
        assertEquals(12, GardenPlotsPanel.plotAt(left + 2 * cell + 1, top + 4 * cell + 1, left), "unten Mitte");
    }

    @Test
    void theFieldsHaveNoGapBetweenThem() {
        int left = GardenPlotsPanel.gridLeft(60);
        int top = GardenPlotsPanel.gridTop();
        int cell = GardenPlotsPanel.CELL;
        assertEquals(21, GardenPlotsPanel.plotAt(left + cell - 0.1, top + 1, left), "the last pixel of the first field");
        assertEquals(13, GardenPlotsPanel.plotAt(left + cell, top + 1, left), "the first pixel of the second");
    }

    @Test
    void aPointOutsideTheGridGivesNoPlot() {
        int left = GardenPlotsPanel.gridLeft(60);
        int top = GardenPlotsPanel.gridTop();
        assertEquals(-1, GardenPlotsPanel.plotAt(left - 0.1, top + 5, left), "left of it");
        assertEquals(-1, GardenPlotsPanel.plotAt(left + 5, top - 0.1, left), "above it, in the heading");
        assertEquals(-1, GardenPlotsPanel.plotAt(left + GardenPlotsPanel.GRID, top + 5, left), "right of it");
        assertEquals(-1, GardenPlotsPanel.plotAt(left + 5, top + GardenPlotsPanel.GRID, left), "below it, in the line");
        assertEquals(-1, GardenPlotsPanel.plotAt(-50, -50, left));
    }

    @Test
    void theBarnIsAValidPlotNotTheNoAnswer() {
        int left = GardenPlotsPanel.gridLeft(60);
        int top = GardenPlotsPanel.gridTop();
        int barn = GardenPlotsPanel.plotAt(left + 2 * GardenPlotsPanel.CELL + 5, top + 2 * GardenPlotsPanel.CELL + 5, left);
        assertEquals(0, barn);
        assertTrue(barn >= 0, "the barn (0) must not be confused with 'no plot' (-1): /plottp barn");
    }

    // ------------------------------------------------------------------ State

    @Test
    void theFramesFollowTheState() {
        assertArrayEquals(new int[] {0, 0}, GardenPlotsPanel.frame(false, false), "an ordinary plot has no frame");
        assertArrayEquals(new int[] {HudColours.RED, HudColours.RED}, GardenPlotsPanel.frame(true, false), "infested: red");
        assertArrayEquals(new int[] {HudColours.GREEN, HudColours.GREEN}, GardenPlotsPanel.frame(false, true), "here: green");
        assertArrayEquals(new int[] {HudColours.RED, HudColours.GREEN}, GardenPlotsPanel.frame(true, true), "both: red outside, green inside");
    }

    @Test
    void theBackgroundIsTintedByTheStateAndBrightUnderThePointer() {
        int plain = GardenPlotsPanel.background(false, false, false);
        int bad = GardenPlotsPanel.background(false, true, false);
        int here = GardenPlotsPanel.background(false, false, true);
        int hover = GardenPlotsPanel.background(true, false, false);
        assertEquals(4, Set.of(plain, bad, here, hover).size(), "four different backgrounds");
        assertEquals(bad, GardenPlotsPanel.background(false, true, true), "infested takes priority over 'here'");
        assertEquals(hover, GardenPlotsPanel.background(true, true, true), "under the pointer takes priority over everything");
    }

    // ------------------------------------------------------------------ Line below the grid

    @Test
    void pointingAtAFieldShowsItsNumber() {
        assertEquals("§7Plot 12", GardenPlotsPanel.caption(12, false, 0, true));
        assertEquals("§7Plot 7", GardenPlotsPanel.caption(7, false, 3, true), "the pointer takes priority over the number of infested ones");
        assertEquals("§7Barn", GardenPlotsPanel.caption(0, false, 0, true), "the barn has no number");
        assertEquals("§7Plot 4 §c(infested)", GardenPlotsPanel.caption(4, true, 1, true));
    }

    @Test
    void withoutThePointerTheLineCountsTheInfestedPlots() {
        assertEquals("§c3 infested", GardenPlotsPanel.caption(-1, false, 3, true));
        assertEquals("§c1 infested", GardenPlotsPanel.caption(-1, false, 1, false), "the infestation takes priority over the hint about the symbols");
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
