package com.shokiteufel.shokimod.render.hud;

/**
 * The text colors of the displays - Minecraft's own palette.
 *
 * Hypixel writes its sidebar with the standard color codes, and these look
 * stronger than self-mixed tones. The reason is the saturation: 55FF55 has
 * a deep floor and a full peak, whereas a lightened 7CFF7C pulls toward
 * white and turns dull in the process. Whoever stands next to it sees the difference immediately.
 *
 * That is why the same values as the game are used, so that the own panels do not look weaker next to Hypixel's
 * displays.
 */
public final class HudColours {

    public static final int WHITE = 0xFFFFFFFF;         // §f
    public static final int GRAY = 0xFFAAAAAA;          // §7
    public static final int DARK_GRAY = 0xFF555555;     // §8
    public static final int GREEN = 0xFF55FF55;         // §a
    public static final int AQUA = 0xFF55FFFF;          // §b
    public static final int YELLOW = 0xFFFFFF55;        // §e
    public static final int GOLD = 0xFFFFAA00;          // §6
    public static final int LIGHT_PURPLE = 0xFFFF55FF;  // §d
    public static final int RED = 0xFFFF5555;           // §c
    public static final int DARK_AQUA = 0xFF00AAAA;     // §3 - the color of "Sea Creature Chance"
    public static final int DOUBLE_HOOK = 0xFF459BFF;   // the blue of "Double Hook Chance"

    private HudColours() {
    }
}
