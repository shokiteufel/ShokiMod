package com.shokiteufel.shokimod.garden;

import java.util.List;
import java.util.Set;

/**
 * Which plots in the Garden are currently infested - the state for the "Garden Plots Widget".
 *
 * Origin of the idea: Skyblocker (LGPL-3.0, {@code GardenPlotsWidget.updateInfestedFromTab}). From there comes the source: the widget "Pests" of the tab list with the line
 * "Plots: 4, 12, 13". The implementation is original work: Java, the state is updated on every change of the tab list (not read every three seconds); if the
 * widget is not in the list, the last state remains. The reading itself is in {@link PlotGrid#parseInfested}.
 */
public final class PlotsState {

    private static Set<Integer> infested = Set.of();
    private static boolean known = false;

    private PlotsState() {
    }

    /** Read the tab list (without color codes) and update the state */
    public static void onTabList(List<String> lines) {
        PlotGrid.Infested read = PlotGrid.parseInfested(lines);
        if (!read.known()) return;
        infested = Set.copyOf(read.plots());
        known = true;
    }

    /** The infested plots - read only */
    public static Set<Integer> infested() {
        return infested;
    }

    /** Has the tab list ever shown the widget "Pests"? */
    public static boolean known() {
        return known;
    }

    public static void reset() {
        infested = Set.of();
        known = false;
    }
}
