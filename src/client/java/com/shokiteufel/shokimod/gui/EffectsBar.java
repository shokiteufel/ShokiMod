package com.shokiteufel.shokimod.gui;

/**
 * The button bar at the bottom of the /shoki effects window: Open /effects, Enabled, Show panel, Sound - and on the right Done. Pure: only the widths, so that they can be tested without Minecraft.
 *
 * <p>Request from the user (7.12., screenshot of the window): "at the bottom, between Enabled and Sound, there should be another button for 'Show Panel', so that you can turn that on and off via the command too".
 */
final class EffectsBar {

    /** Open /effects, Enabled, Show panel, Sound, Done */
    static final int OPEN = 0;
    static final int ENABLED = 1;
    static final int PANEL = 2;
    static final int SOUND = 3;
    static final int DONE = 4;

    private static final int[] WANT_WIDE = {110, 90, 80, 70, 80};
    private static final int[] WANT_NARROW = {92, 76, 62, 52, 56};
    /** This narrow each may become: "Open /effects", "Enabled ☑", "Panel ☑", "Sound ♪", "Done" still fit in */
    private static final int[] MIN = {78, 62, 50, 40, 44};
    /** In this order the buttons give way when the space is not enough */
    private static final int[] GIVE_WAY = {OPEN, ENABLED, SOUND, PANEL, DONE};

    private EffectsBar() {
    }

    /** The spacing between two buttons */
    static int gap(boolean narrow) {
        return narrow ? 4 : 6;
    }

    /**
     * Pure: the widths of the five buttons with {@code avail} pixels of space (the width of the list). First the preferred widths; if the space is not enough (narrow window), the following give way in turn:
     * Open /effects, Enabled, Sound, Show panel and Done, each down to its minimum size. Between them are four gaps ({@link #gap}). If it gets too tight even then, the minimum sizes remain.
     */
    static int[] widths(int avail, boolean narrow) {
        int[] width = (narrow ? WANT_NARROW : WANT_WIDE).clone();
        int excess = 4 * gap(narrow) - avail;
        for (int w : width) excess += w;
        for (int index : GIVE_WAY) {
            if (excess <= 0) break;
            int cut = Math.min(excess, width[index] - MIN[index]);
            width[index] -= cut;
            excess -= cut;
        }
        return width;
    }

    /** Pure: the label of "Show panel": the long name as long as the width suffices, otherwise "Panel" - with the tick after it */
    static String panelLabel(int width, boolean on) {
        return (width >= 72 ? "Show panel" : "Panel") + (on ? " ☑" : " ☐");
    }
}
