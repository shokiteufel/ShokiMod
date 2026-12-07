package com.shokiteufel.shokimod.render.hud;

/**
 * Wohin der dunkle Umriss der leuchtenden HUD-Schrift gezeichnet wird, gemessen in Bildpunkten von der Schrift aus.
 *
 * Bis 2.4.8 waren es acht Versätze (alle Nachbarn). Jeder Versatz ist ein voller Durchgang durch das Schriftsystem - mit acht Versätzen und der
 * Füllung kostete jede Zeile neun Durchgänge, und ein großes Panel (der Profit Tracker) fraß in einem Mitschnitt die Hälfte der Spielzeit
 * (126 statt etwa 230 FPS). Seit 2.4.9 sind es vier: oben, unten, links, rechts. Die Ecken des Umrisses fehlen dann, bei der kleinen Schrift sieht
 * man das kaum, und die Kosten halbieren sich.
 */
final class GlowOffsets {

    /** {dx, dy} je Durchgang */
    static final int[][] OFFSETS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    private GlowOffsets() {
    }
}
