package com.shokiteufel.shokimod.garden;

import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The plot icons from the Configure Plots window (28.11.2026): which plot is where in the window, when the window counts, and remembering the IDs. Reading the
 * stacks themselves and building a stack from an ID need the game.
 */
class PlotIconsTest {

    @AfterEach
    void reset() {
        ModConfig.INSTANCE = new ModConfig();
    }

    // ------------------------------------------------------------------ the slots of the window

    @Test
    void theGridSitsInTheFirstFiveRowsAndColumnsTwoToSixOfTheWindow() {
        // From the picture of the window: five columns starting at the third, the first five of six rows
        assertEquals(2, PlotIcons.slotOf(0, 0));
        assertEquals(6, PlotIcons.slotOf(0, 4));
        assertEquals(11, PlotIcons.slotOf(1, 0));
        assertEquals(22, PlotIcons.slotOf(2, 2), "the middle: the barn");
        assertEquals(38, PlotIcons.slotOf(4, 0));
        assertEquals(42, PlotIcons.slotOf(4, 4));
    }

    @Test
    void everySlotOfTheGridBelongsToTheRightPlot() {
        assertEquals(21, PlotIcons.plotOfSlot(2), "top left: plot 21");
        assertEquals(22, PlotIcons.plotOfSlot(6), "top right: plot 22");
        assertEquals(PlotGrid.BARN, PlotIcons.plotOfSlot(22), "the middle is the barn");
        assertEquals(24, PlotIcons.plotOfSlot(42), "bottom right: plot 24");
        for (int row = 0; row < PlotGrid.SIZE; row++) {
            for (int column = 0; column < PlotGrid.SIZE; column++) {
                assertEquals(PlotGrid.MAP[row][column], PlotIcons.plotOfSlot(PlotIcons.slotOf(row, column)), "Row " + row + ", column " + column);
            }
        }
    }

    @Test
    void everyPlotHasExactlyOneSlot() {
        Set<Integer> plots = new HashSet<>();
        for (int slot = 0; slot < 54; slot++) {
            int plot = PlotIcons.plotOfSlot(slot);
            if (plot >= 0) assertTrue(plots.add(plot), "Plot " + plot + " duplicated");
        }
        assertEquals(PlotIcons.PLOTS, plots.size(), "the barn and 24 plots");
    }

    @Test
    void slotsOutsideTheGridBelongToNoPlot() {
        assertEquals(-1, PlotIcons.plotOfSlot(0), "column 0");
        assertEquals(-1, PlotIcons.plotOfSlot(1), "column 1");
        assertEquals(-1, PlotIcons.plotOfSlot(7), "column 7");
        assertEquals(-1, PlotIcons.plotOfSlot(8), "column 8");
        assertEquals(-1, PlotIcons.plotOfSlot(47), "the sixth row: Back, Close");
        assertEquals(-1, PlotIcons.plotOfSlot(49));
        assertEquals(-1, PlotIcons.plotOfSlot(-1));
    }

    // ------------------------------------------------------------------ the window

    @Test
    void onlyTheWindowConfigurePlotsCounts() {
        assertTrue(PlotIcons.isWindow("Configure Plots"));
        assertTrue(PlotIcons.isWindow("Configure Plots "), "a space at the end does no harm");
        assertFalse(PlotIcons.isWindow("Garden Plots"));
        assertFalse(PlotIcons.isWindow("Configure"));
        assertFalse(PlotIcons.isWindow(""));
        assertFalse(PlotIcons.isWindow(null));
    }

    // ------------------------------------------------------------------ reading and remembering

    @Test
    void theIdsAreReadPerPlotNotPerSlot() {
        // One row of melons (row 1 of the grid: plots 15, 5, 1, 6, 16), nothing else
        String[] ids = PlotIcons.idsFrom(slot -> slot >= 11 && slot <= 15 ? "minecraft:melon_slice" : null);
        for (int plot : new int[] {15, 5, 1, 6, 16}) assertEquals("minecraft:melon_slice", ids[plot], "Plot " + plot);
        assertEquals(5, PlotIcons.filled(ids));
        assertNull(ids[21]);
        assertNull(ids[PlotGrid.BARN]);
    }

    @Test
    void aFullWindowFillsAllTwentyFivePlots() {
        String[] ids = PlotIcons.idsFrom(slot -> PlotIcons.plotOfSlot(slot) >= 0 ? "minecraft:dirt" : null);
        assertEquals(25, PlotIcons.filled(ids));
        assertTrue(PlotIcons.filled(ids) >= PlotIcons.MIN_FILLED);
    }

    @Test
    void anEmptyWindowIsNotRead() {
        String[] ids = PlotIcons.idsFrom(slot -> null);
        assertEquals(0, PlotIcons.filled(ids));
        assertTrue(PlotIcons.filled(ids) < PlotIcons.MIN_FILLED, "a window whose stacks have not arrived yet is not remembered");
    }

    @Test
    void mergingWritesTheNewIdsAndReportsTheChange() {
        String[] stored = new String[25];
        String[] read = new String[25];
        read[3] = "minecraft:emerald";
        assertTrue(PlotIcons.merge(stored, read));
        assertEquals("minecraft:emerald", stored[3]);
        assertFalse(PlotIcons.merge(stored, read), "the same once more: nothing to save");
    }

    @Test
    void anEmptySlotKeepsTheSavedIcon() {
        String[] stored = new String[25];
        stored[7] = "minecraft:oak_log";
        assertFalse(PlotIcons.merge(stored, new String[25]));
        assertEquals("minecraft:oak_log", stored[7]);
    }

    @Test
    void aChangedIconReplacesTheSavedOne() {
        String[] stored = new String[25];
        stored[2] = "minecraft:dirt";
        String[] read = new String[25];
        read[2] = "minecraft:melon_slice";
        assertTrue(PlotIcons.merge(stored, read));
        assertEquals("minecraft:melon_slice", stored[2]);
    }

    @Test
    void mergingToleratesListsOfOtherLengths() {
        String[] stored = new String[3];
        String[] read = new String[25];
        read[1] = "minecraft:dirt";
        read[20] = "minecraft:coal_block";
        assertTrue(PlotIcons.merge(stored, read));
        assertArrayEquals(new String[] {null, "minecraft:dirt", null}, stored);
    }

    // ------------------------------------------------------------------ queries of the map

    @Test
    void withNothingSavedNoPlotHasAnIcon() {
        ModConfig.INSTANCE = new ModConfig();
        assertNull(PlotIcons.of(3));
        assertNull(PlotIcons.of(0));
        assertFalse(PlotIcons.anyKnown());
    }

    @Test
    void aPlotOutsideTheGridHasNoIcon() {
        assertNull(PlotIcons.of(-1));
        assertNull(PlotIcons.of(25));
        assertNull(PlotIcons.of(100));
    }

    @Test
    void aMissingOrShortListOfSavedIconsDoesNotBreakTheQuestion() {
        ModConfig.INSTANCE = new ModConfig();
        ModConfig.INSTANCE.garden.plots.icons = null;
        assertNull(PlotIcons.of(5));
        ModConfig.INSTANCE.garden.plots.icons = new String[3];
        assertNull(PlotIcons.of(5));
    }
}
