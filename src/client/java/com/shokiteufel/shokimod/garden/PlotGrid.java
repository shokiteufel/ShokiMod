package com.shokiteufel.shokimod.garden;

import com.shokiteufel.shokimod.data.PestTarget;
import com.shokiteufel.shokimod.scanner.TabText;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The map of the plots in the Garden for the "Garden Plots Widget".
 *
 * Origin of the idea: Skyblocker (LGPL-3.0, {@code GardenPlotsWidget}, {@code GardenPlots}); the arrangement of the numbers comes from SkyHanni's {@code GardenPlotApi}
 * (LGPL-2.1) and matches the table in Skyblocker's widget. From there comes the rule: the garden is a grid of five by five plots of 96 blocks each;
 * in the middle is the barn (Plot 0, "The Barn"), the others carry the numbers 1 to 24, and the order in the grid is fixed (see {@link #MAP}). Which plots
 * are infested is named by the widget "Pests" of the tab list with the line "Plots: 4, 12, 13". A click on a plot sends {@code /plottp <Nummer>}, on the barn
 * {@code /plottp barn}. The implementation is original work: Java, the map is not a separate window next to the inventory, but a box of the HUD editor (since 2.7.12 a
 * grid of square cells like in the "Configure Plots" window, with the icons from {@link PlotIcons}; without icons the two-digit numbers are in them); everything
 * here is pure.
 */
public final class PlotGrid {

    /** The numbers of the plots, row by row from north to south and column by column from west to east (x grows eastward, z southward) */
    public static final int[][] MAP = {
            {21, 13, 9, 14, 22},
            {15, 5, 1, 6, 16},
            {10, 2, 0, 3, 11},
            {17, 7, 4, 8, 18},
            {23, 19, 12, 20, 24},
    };
    /** The number of the barn */
    public static final int BARN = 0;
    public static final int SIZE = 5;

    /** The green, red and grey of the cells */
    static final String CURRENT = "§a";
    static final String INFESTED = "§c";
    static final String NORMAL = "§7";
    static final String BARN_COLOUR = "§e";

    /**
     * What the tab list says about the infested plots.
     *
     * @param known whether the widget "Pests" is in the list (otherwise nothing is known and the last state is kept)
     * @param plots the numbers of the infested plots
     */
    public record Infested(boolean known, Set<Integer> plots) {
    }

    private PlotGrid() {
    }

    /** The number of the plot on which this position lies, or -1 outside the grid */
    public static int plotAt(double x, double z) {
        int column = PestTarget.plotCell(x);
        int row = PestTarget.plotCell(z);
        if (column < 0 || row < 0) return -1;
        return MAP[row][column];
    }

    /** Is one standing on the plot of the barn - the middle? */
    public static boolean onBarnPlot(double x, double z) {
        return plotAt(x, z) == BARN;
    }

    /** The command that leads to a plot (without slash) */
    public static String teleportCommand(int plot) {
        return plot == BARN ? "plottp barn" : "plottp " + plot;
    }

    /** The text of a cell: the number with two digits ("07"), the barn as "Ba" */
    public static String cellText(int plot) {
        if (plot == BARN) return "Ba";
        return plot < 10 ? "0" + plot : Integer.toString(plot);
    }

    /** The color codes of a cell: infested red, here green, both red and underlined, otherwise grey (the barn yellow) */
    public static String colourOf(int plot, Set<Integer> infested, int current) {
        boolean bad = infested != null && infested.contains(plot);
        boolean here = plot == current;
        if (bad && here) return INFESTED + "§n";
        if (bad) return INFESTED;
        if (here) return CURRENT;
        return plot == BARN ? BARN_COLOUR : NORMAL;
    }

    /** The number of the plot in a row and column of the grid, or -1 */
    public static int plotInCell(int row, int column) {
        if (row < 0 || row >= SIZE || column < 0 || column >= SIZE) return -1;
        return MAP[row][column];
    }

    /** The number of an entry of the list "Plots: 4, 12, 13" ("Plots: " cut off at the front); unreadable ones are missing */
    static Set<Integer> numbers(String list) {
        Set<Integer> out = new LinkedHashSet<>();
        for (String part : list.split(",")) {
            String text = part.trim();
            if (text.isEmpty()) continue;
            try {
                int number = Integer.parseInt(text);
                if (number >= 0 && number < SIZE * SIZE) out.add(number);
            } catch (NumberFormatException e) {
                // not a number: does not belong to the plots
            }
        }
        return out;
    }

    /**
     * The infested plots from the lines of the tab list (without color codes).
     *
     * If the line "Plots: ..." is there, it is these; if there is only the widget "Pests:" without it, no plot is infested; if both are missing, nothing is known.
     */
    public static Infested parseInfested(List<String> lines) {
        boolean sawPests = false;
        if (lines != null) {
            for (String raw : lines) {
                String line = TabText.tidy(raw);
                if (line.startsWith("Plots:")) return new Infested(true, numbers(line.substring("Plots:".length())));
                if (line.startsWith("Pests:")) sawPests = true;
            }
        }
        return new Infested(sawPests, new LinkedHashSet<>());
    }
}
