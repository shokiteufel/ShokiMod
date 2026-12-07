package com.shokiteufel.shokimod.render.hud;

/**
 * Die Schriftfarben der Anzeigen - Minecrafts eigene Palette.
 *
 * Hypixel schreibt seine Seitenleiste mit den Standard-Farbcodes, und die wirken
 * kräftiger als selbst gemischte Töne. Der Grund ist die Sättigung: 55FF55 hat
 * einen tiefen Boden und volle Spitze, während ein aufgehelltes 7CFF7C Richtung
 * Weiß zieht und dabei matt wird. Wer daneben steht, sieht den Unterschied sofort.
 *
 * Deshalb dieselben Werte wie das Spiel, damit die eigenen Kästen neben Hypixels
 * Anzeigen nicht abfallen.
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
    public static final int DARK_AQUA = 0xFF00AAAA;     // §3 - die Farbe von "Sea Creature Chance"
    public static final int DOUBLE_HOOK = 0xFF459BFF;   // das Blau von "Double Hook Chance"

    private HudColours() {
    }
}
