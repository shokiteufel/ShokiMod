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
 * Die Symbole der Plots aus dem Fenster Configure Plots (28.11.2026): wo im Fenster welcher Plot liegt, wann das Fenster gilt, und das Merken der Kennungen. Das Lesen der
 * Stapel selbst und das Bauen eines Stapels aus einer Kennung brauchen das Spiel.
 */
class PlotIconsTest {

    @AfterEach
    void reset() {
        ModConfig.INSTANCE = new ModConfig();
    }

    // ------------------------------------------------------------------ die Plaetze des Fensters

    @Test
    void theGridSitsInTheFirstFiveRowsAndColumnsTwoToSixOfTheWindow() {
        // Aus dem Bild des Fensters: fuenf Spalten ab der dritten, die ersten fuenf von sechs Reihen
        assertEquals(2, PlotIcons.slotOf(0, 0));
        assertEquals(6, PlotIcons.slotOf(0, 4));
        assertEquals(11, PlotIcons.slotOf(1, 0));
        assertEquals(22, PlotIcons.slotOf(2, 2), "die Mitte: die Scheune");
        assertEquals(38, PlotIcons.slotOf(4, 0));
        assertEquals(42, PlotIcons.slotOf(4, 4));
    }

    @Test
    void everySlotOfTheGridBelongsToTheRightPlot() {
        assertEquals(21, PlotIcons.plotOfSlot(2), "oben links: Plot 21");
        assertEquals(22, PlotIcons.plotOfSlot(6), "oben rechts: Plot 22");
        assertEquals(PlotGrid.BARN, PlotIcons.plotOfSlot(22), "die Mitte ist die Scheune");
        assertEquals(24, PlotIcons.plotOfSlot(42), "unten rechts: Plot 24");
        for (int row = 0; row < PlotGrid.SIZE; row++) {
            for (int column = 0; column < PlotGrid.SIZE; column++) {
                assertEquals(PlotGrid.MAP[row][column], PlotIcons.plotOfSlot(PlotIcons.slotOf(row, column)), "Reihe " + row + ", Spalte " + column);
            }
        }
    }

    @Test
    void everyPlotHasExactlyOneSlot() {
        Set<Integer> plots = new HashSet<>();
        for (int slot = 0; slot < 54; slot++) {
            int plot = PlotIcons.plotOfSlot(slot);
            if (plot >= 0) assertTrue(plots.add(plot), "Plot " + plot + " doppelt");
        }
        assertEquals(PlotIcons.PLOTS, plots.size(), "die Scheune und 24 Plots");
    }

    @Test
    void slotsOutsideTheGridBelongToNoPlot() {
        assertEquals(-1, PlotIcons.plotOfSlot(0), "Spalte 0");
        assertEquals(-1, PlotIcons.plotOfSlot(1), "Spalte 1");
        assertEquals(-1, PlotIcons.plotOfSlot(7), "Spalte 7");
        assertEquals(-1, PlotIcons.plotOfSlot(8), "Spalte 8");
        assertEquals(-1, PlotIcons.plotOfSlot(47), "die sechste Reihe: Zurueck, Schliessen");
        assertEquals(-1, PlotIcons.plotOfSlot(49));
        assertEquals(-1, PlotIcons.plotOfSlot(-1));
    }

    // ------------------------------------------------------------------ das Fenster

    @Test
    void onlyTheWindowConfigurePlotsCounts() {
        assertTrue(PlotIcons.isWindow("Configure Plots"));
        assertTrue(PlotIcons.isWindow("Configure Plots "), "ein Leerzeichen am Ende schadet nicht");
        assertFalse(PlotIcons.isWindow("Garden Plots"));
        assertFalse(PlotIcons.isWindow("Configure"));
        assertFalse(PlotIcons.isWindow(""));
        assertFalse(PlotIcons.isWindow(null));
    }

    // ------------------------------------------------------------------ Lesen und Merken

    @Test
    void theIdsAreReadPerPlotNotPerSlot() {
        // Eine Reihe Melonen (Reihe 1 des Rasters: die Plots 15, 5, 1, 6, 16), sonst nichts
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
        assertTrue(PlotIcons.filled(ids) < PlotIcons.MIN_FILLED, "ein Fenster, dessen Stapel noch nicht angekommen sind, wird nicht gemerkt");
    }

    @Test
    void mergingWritesTheNewIdsAndReportsTheChange() {
        String[] stored = new String[25];
        String[] read = new String[25];
        read[3] = "minecraft:emerald";
        assertTrue(PlotIcons.merge(stored, read));
        assertEquals("minecraft:emerald", stored[3]);
        assertFalse(PlotIcons.merge(stored, read), "dasselbe noch einmal: nichts zu speichern");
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

    // ------------------------------------------------------------------ Fragen der Karte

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
