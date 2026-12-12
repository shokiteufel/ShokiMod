package com.shokiteufel.shokimod.dungeonkarte;

import static com.shokiteufel.shokimod.dungeonkarte.KartenOption.BACKGROUND;
import static com.shokiteufel.shokimod.dungeonkarte.KartenOption.BORDER_COLOR;
import static com.shokiteufel.shokimod.dungeonkarte.KartenOption.BORDER_WIDTH;
import static com.shokiteufel.shokimod.dungeonkarte.KartenOption.DOOR_WIDTH;

/**
 * Paints the part of the Funny Map that only changes on a change - background, border, rooms and doors - once into a pixel buffer
 * (ARGB, 128 points wide). The image then goes to the screen as a texture: one draw call instead of up to 121 rectangles in every frame.
 * Pure calculation without Minecraft, therefore testable.
 *
 * <p>Painting follows the same rules as before with direct drawing: a rectangle lies over the previous ones (alpha blending), and the
 * texture then lies over the world - the result looks like the individual rectangles.
 */
final class KartenMaler {

    static final int BREITE = KartenGeometrie.LEINWAND;
    /** With the line below the map ("Show Extra Info Under Map") the canvas is 140 points high */
    static final int HOEHE_MAX = 140;

    private KartenMaler() {
    }

    /**
     * @param px     {@code BREITE * HOEHE_MAX} points, gets completely overwritten
     * @param hoehe  128 or 140, the height of the canvas (the rest of the buffer stays transparent)
     * @param versch offset of the grid on the canvas
     */
    static void malen(int[] px, int hoehe, Raster raster, int[] versch, KartenEinstellungen e) {
        java.util.Arrays.fill(px, 0);
        int rand = e.farbe(BORDER_COLOR);
        int dicke = Math.max(1, e.ganz(BORDER_WIDTH));
        flaeche(px, hoehe, 0, 0, BREITE, hoehe, e.farbe(BACKGROUND));
        flaeche(px, hoehe, 0, 0, BREITE, dicke, rand);
        flaeche(px, hoehe, 0, hoehe - dicke, BREITE, hoehe, rand);
        flaeche(px, hoehe, 0, 0, dicke, hoehe, rand);
        flaeche(px, hoehe, BREITE - dicke, 0, BREITE, hoehe, rand);

        int tuerBreite = e.ganz(DOOR_WIDTH);
        for (int i = 0; i < Raster.PLAETZE; i++) {
            Kachel k = raster.get(i);
            if (k == null) continue;
            boolean tuer = k.art == Kachel.Art.TUER;
            int[] r = KartenGeometrie.rechteck(i / Raster.KANTE, i % Raster.KANTE, tuer, tuerBreite);
            int farbe = tuer ? KartenFarben.tuer(raster, i, k, e) : KartenFarben.kachel(k, e);
            flaeche(px, hoehe, versch[0] + r[0], versch[1] + r[1], versch[0] + r[0] + r[2], versch[1] + r[1] + r[3], farbe);
        }
    }

    /** A rectangle from (x0, y0) up to but excluding (x1, y1) into the buffer, clipped to the canvas, blended with what is already there */
    static void flaeche(int[] px, int hoehe, int x0, int y0, int x1, int y1, int farbe) {
        int von = Math.max(0, x0);
        int bis = Math.min(BREITE, x1);
        int oben = Math.max(0, y0);
        int unten = Math.min(hoehe, y1);
        if (von >= bis || oben >= unten) return;
        int alpha = farbe >>> 24;
        if (alpha == 0) return;
        for (int y = oben; y < unten; y++) {
            int zeile = y * BREITE;
            if (alpha == 255) {
                java.util.Arrays.fill(px, zeile + von, zeile + bis, farbe);
            } else {
                for (int x = von; x < bis; x++) px[zeile + x] = ueber(px[zeile + x], farbe);
            }
        }
    }

    /** {@code oben} over {@code unten} (ARGB, not premultiplied) - the same blending as when drawing rectangles on top of each other */
    static int ueber(int unten, int oben) {
        int ao = oben >>> 24;
        if (ao == 255) return oben;
        if (ao == 0) return unten;
        int au = unten >>> 24;
        if (au == 0) return oben;
        float fo = ao / 255f;
        float fu = au / 255f * (1f - fo);
        float a = fo + fu;
        int r = kanal((oben >> 16) & 0xFF, (unten >> 16) & 0xFF, fo, fu, a);
        int g = kanal((oben >> 8) & 0xFF, (unten >> 8) & 0xFF, fo, fu, a);
        int b = kanal(oben & 0xFF, unten & 0xFF, fo, fu, a);
        return (Math.round(a * 255f) << 24) | (r << 16) | (g << 8) | b;
    }

    private static int kanal(int o, int u, float fo, float fu, float a) {
        return Math.min(255, Math.round((o * fo + u * fu) / a));
    }
}
