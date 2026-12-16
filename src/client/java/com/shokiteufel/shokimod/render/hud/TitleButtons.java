package com.shokiteufel.shokimod.render.hud;

import net.minecraft.client.gui.Font;

/**
 * The buttons in the heading of a tracker: [Reset], and while a clock runs [Pause]. The pause only stands there with the inventory open, because only there can it be clicked. There is no
 * button to go on: the clock does that by itself with the next find, and until then "(paused)" stands in its place (the user's request, 16.12.).
 */
final class TitleButtons {

    static final String RESET = "§c[Reset]";
    private static final String PAUSE = "§e[Pause]";
    static final String GAP = "  ";

    private TitleButtons() {
    }

    /** The pause button with its gap in front, empty while nothing can be clicked or no clock runs */
    static String pause(boolean running) {
        return pause(running, NearbyOverlay.interactive());
    }

    static String pause(boolean running, boolean clickable) {
        return running && clickable ? GAP + PAUSE : "";
    }

    /** What stands behind the buttons while the clock is stopped */
    static String stopped(boolean paused) {
        return paused ? " §c(paused)" : "";
    }

    /**
     * Is a click on this button?
     *
     * @param before everything in the heading in front of it
     * @param localX distance from the left edge of the text, in the dimensions of the box
     */
    static boolean at(Font font, String before, String button, double localX) {
        if (button.isEmpty()) return false;
        int start = font.width(before);
        return localX >= start && localX < start + font.width(button);
    }
}
