package com.shokiteufel.shokimod.gui;

/**
 * Die Knopfleiste unten im Fenster /shoki effects: Open /effects, Enabled, Show panel, Sound - und rechts Done. Rein: nur die Breiten, damit sie sich ohne Minecraft pruefen lassen.
 *
 * <p>Wunsch des Users (7.12., Bild des Fensters): "unten zwischen Enabled und Sound soll noch ein Button sein fuer 'Show Panel', damit man das auch ueber den Command an und aus machen kann".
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
    /** So schmal darf jeder werden: "Open /effects", "Enabled ☑", "Panel ☑", "Sound ♪", "Done" passen noch hinein */
    private static final int[] MIN = {78, 62, 50, 40, 44};
    /** In dieser Reihenfolge geben die Knoepfe nach, wenn der Platz nicht reicht */
    private static final int[] GIVE_WAY = {OPEN, ENABLED, SOUND, PANEL, DONE};

    private EffectsBar() {
    }

    /** Der Abstand zwischen zwei Knoepfen */
    static int gap(boolean narrow) {
        return narrow ? 4 : 6;
    }

    /**
     * Rein: Die Breiten der fuenf Knoepfe bei {@code avail} Pixeln Platz (die Breite der Liste). Zuerst die Wunschbreiten; reicht der Platz nicht (schmales Fenster), geben der Reihe nach
     * Open /effects, Enabled, Sound, Show panel und Done nach, jeder bis zu seinem Mindestmass. Dazwischen liegen vier Luecken ({@link #gap}). Wird es auch dann zu eng, bleiben die Mindestmasse.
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

    /** Rein: Die Beschriftung von "Show panel": der lange Name, solange die Breite reicht, sonst "Panel" - mit dem Haken dahinter */
    static String panelLabel(int width, boolean on) {
        return (width >= 72 ? "Show panel" : "Panel") + (on ? " ☑" : " ☐");
    }
}
