package com.shokiteufel.shokimod.render.hud;

/**
 * Where the dark outline of the glowing HUD text is drawn, measured in pixels from the text.
 *
 * Up to 2.4.8 there were eight offsets (all neighbors). Each offset is a full pass through the font system - with eight offsets and the
 * fill each line cost nine passes, and a large panel (the Profit Tracker) ate half of the frame rate in one recording
 * (126 instead of about 230 FPS). Since 2.4.9 there are four: top, bottom, left, right. The corners of the outline are then missing, with the small font you
 * hardly see that, and the cost is halved.
 */
final class GlowOffsets {

    /** {dx, dy} per pass */
    static final int[][] OFFSETS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    private GlowOffsets() {
    }
}
