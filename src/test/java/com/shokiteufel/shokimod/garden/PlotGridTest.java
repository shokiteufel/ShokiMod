package com.shokiteufel.shokimod.garden;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The plot map: the grid, the plot under a position, the lines of the map with colors, the infested plots from the tab list and the column under a click.
 */
class PlotGridTest {

    @AfterEach
    void reset() {
        PlotsState.reset();
    }

    @Test
    void theGridHoldsTheNumbersZeroToTwentyFourOnce() {
        Set<Integer> seen = new TreeSet<>();
        for (int[] row : PlotGrid.MAP) {
            assertEquals(5, row.length);
            for (int plot : row) assertTrue(seen.add(plot), "duplicate: " + plot);
        }
        assertEquals(25, seen.size());
        assertEquals(0, (int) ((TreeSet<Integer>) seen).first());
        assertEquals(24, (int) ((TreeSet<Integer>) seen).last());
        assertEquals(0, PlotGrid.MAP[2][2], "the barn is in the middle");
    }

    @Test
    void theNumbersSitWhereSkyblockerAndSkyHanniPutThem() {
        // Skyblocker's table: plot 1 is in slot 7 of the grid (row 1, column 2), plot 12 in slot 22 (row 4, column 2), plot 21 in slot 0
        assertEquals(1, PlotGrid.plotInCell(1, 2));
        assertEquals(12, PlotGrid.plotInCell(4, 2));
        assertEquals(21, PlotGrid.plotInCell(0, 0));
        assertEquals(24, PlotGrid.plotInCell(4, 4));
        assertEquals(4, PlotGrid.plotInCell(3, 2));
        assertEquals(2, PlotGrid.plotInCell(2, 1));
        assertEquals(-1, PlotGrid.plotInCell(5, 0));
        assertEquals(-1, PlotGrid.plotInCell(0, -1));
    }

    @Test
    void thePlotUnderAPlace() {
        assertEquals(0, PlotGrid.plotAt(0, 0));
        assertEquals(0, PlotGrid.plotAt(-47.9, 47.9));
        assertEquals(5, PlotGrid.plotAt(-100, -100), "one column and one row left of and above the middle");
        assertEquals(3, PlotGrid.plotAt(60, 0), "east of the barn");
        assertEquals(1, PlotGrid.plotAt(0, -60), "north (z grows toward the south)");
        assertEquals(12, PlotGrid.plotAt(0, 200));
        assertEquals(21, PlotGrid.plotAt(-240, -240));
        assertEquals(24, PlotGrid.plotAt(240, 240), "the edge still belongs to the last plot");
        assertEquals(-1, PlotGrid.plotAt(241, 0));
        assertEquals(-1, PlotGrid.plotAt(0, -300));
    }

    @Test
    void onlyTheMiddlePlotIsTheBarn() {
        assertTrue(PlotGrid.onBarnPlot(0, 0));
        assertTrue(PlotGrid.onBarnPlot(47.9, -47.9));
        assertFalse(PlotGrid.onBarnPlot(48, 0));
        assertFalse(PlotGrid.onBarnPlot(0, 400));
    }

    @Test
    void theTeleportCommandNamesThePlot() {
        assertEquals("plottp barn", PlotGrid.teleportCommand(0));
        assertEquals("plottp 12", PlotGrid.teleportCommand(12));
        assertEquals("plottp 7", PlotGrid.teleportCommand(7));
    }

    @Test
    void aCellIsTwoCharactersWide() {
        assertEquals("Ba", PlotGrid.cellText(0));
        assertEquals("07", PlotGrid.cellText(7));
        assertEquals("24", PlotGrid.cellText(24));
        for (int plot = 0; plot <= 24; plot++) assertEquals(2, PlotGrid.cellText(plot).length(), "Plot " + plot);
    }

    @Test
    void anOrdinaryPlotIsGreyAndTheBarnIsYellow() {
        assertEquals("§7", PlotGrid.colourOf(21, Set.of(), -1));
        assertEquals("§e", PlotGrid.colourOf(0, Set.of(), -1), "the barn in yellow");
    }

    @Test
    void infestedPlotsAreRedAndYourPlotIsGreen() {
        assertEquals("§a", PlotGrid.colourOf(5, Set.of(4, 12), 5), "plot 5 is green");
        assertEquals("§c", PlotGrid.colourOf(4, Set.of(4, 12), 5), "plot 4 is infested");
        assertEquals("§c", PlotGrid.colourOf(12, Set.of(4, 12), 5));
        assertEquals("§7", PlotGrid.colourOf(1, Set.of(4, 12), 5), "all others gray");
    }

    @Test
    void anInfestedPlotYouStandOnIsRedAndUnderlined() {
        assertEquals("§c§n", PlotGrid.colourOf(4, Set.of(4), 4));
    }

    @Test
    void theInfestedPlotsAreReadFromThePestsWidget() {
        // SkyHanni's REGEX-TEST: " Plots: 4, 12, 13, 18, 20"
        PlotGrid.Infested read = PlotGrid.parseInfested(java.util.List.of("Pests: (5)", " Alive: 5", " Plots: 4, 12, 13, 18, 20", " Spray: None"));
        assertTrue(read.known());
        assertEquals(Set.of(4, 12, 13, 18, 20), read.plots());
    }

    @Test
    void aLineWithOddSpacesIsReadToo() {
        PlotGrid.Infested read = PlotGrid.parseInfested(java.util.List.of(" Plots: 3 "));
        assertTrue(read.known());
        assertEquals(Set.of(3), read.plots());
    }

    @Test
    void thePestsWidgetWithoutPlotsMeansNoneIsInfested() {
        PlotGrid.Infested read = PlotGrid.parseInfested(java.util.List.of("Pests: (0)", " Alive: 0", " Spray: None"));
        assertTrue(read.known());
        assertTrue(read.plots().isEmpty());
    }

    @Test
    void withoutThePestsWidgetNothingIsKnown() {
        assertFalse(PlotGrid.parseInfested(java.util.List.of("Area: Garden", "Visitors: (1)")).known());
        assertFalse(PlotGrid.parseInfested(null).known());
    }

    @Test
    void unreadableOrImpossibleNumbersAreLeftOut() {
        PlotGrid.Infested read = PlotGrid.parseInfested(java.util.List.of(" Plots: 4, x, 99, -1, , 7"));
        assertEquals(Set.of(4, 7), read.plots());
    }

    @Test
    void theStateFollowsTheTabListAndKeepsTheLastWhenTheWidgetIsGone() {
        assertFalse(PlotsState.known());
        PlotsState.onTabList(java.util.List.of(" Plots: 4, 12"));
        assertTrue(PlotsState.known());
        assertEquals(Set.of(4, 12), PlotsState.infested());
        // The widget is briefly missing: the state stays
        PlotsState.onTabList(java.util.List.of("Area: Garden"));
        assertEquals(Set.of(4, 12), PlotsState.infested());
        // The widget arrives without plots: none is infested anymore
        PlotsState.onTabList(java.util.List.of("Pests: (0)"));
        assertTrue(PlotsState.infested().isEmpty());
        assertTrue(PlotsState.known());
        PlotsState.reset();
        assertFalse(PlotsState.known());
    }
}
