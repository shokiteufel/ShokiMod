package com.shokiteufel.shokimod.sprung;

/**
 * The colours of the boxes in the Leap Menu, after {@code LeapMenuRenderer.leapBoxColor} from NoammAddons (CC0). Pure calculation on integers (ARGB).
 */
final class SprungFarben {

    static final int KASTEN = 0xFF212121;
    static final int KASTEN_ZEIGER = 0xFF434343;
    static final int OEFFNER = 0xFF878787;
    static final int OEFFNER_ZEIGER = 0xFFFFFFFF;
    static final int IM_KERN = 0xFF007800;

    private static final float FAKTOR = 0.7f;

    private SprungFarben() {
    }

    /**
     * The colour of a box, in Noamm's order: the last door opener, a dead player, one in the core, otherwise the ordinary one (lighter when
     * the pointer is over it).
     */
    static int kasten(boolean zeiger, boolean oeffnerMarkieren, boolean istOeffner, boolean totFaerben, boolean tot, boolean kernMarkieren,
                      boolean kernOffen, boolean imKern) {
        if (oeffnerMarkieren && istOeffner) return zeiger ? OEFFNER_ZEIGER : OEFFNER;
        if (totFaerben && tot) {
            int c = mischen(KASTEN, 0xFFFF0000, 0.2f);
            return zeiger ? heller(c) : c;
        }
        if (kernMarkieren && kernOffen && imKern) return IM_KERN;
        return zeiger ? KASTEN_ZEIGER : KASTEN;
    }

    /** From {@code a} towards {@code b} by the fraction {@code t}, per channel; the opacity stays that of {@code a} */
    static int mischen(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) * (1f - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1f - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1f - t) + (b & 0xFF) * t);
        return (a & 0xFF000000) | (r << 16) | (g << 8) | bl;
    }

    /** Like {@code java.awt.Color.brighter()}: each channel divided by 0.7, at most 255; pure black becomes dark grey */
    static int heller(int c) {
        int r = (c >> 16) & 0xFF;
        int g = (c >> 8) & 0xFF;
        int b = c & 0xFF;
        int i = (int) (1.0 / (1.0 - FAKTOR));
        if (r == 0 && g == 0 && b == 0) return (c & 0xFF000000) | (i << 16) | (i << 8) | i;
        if (r > 0 && r < i) r = i;
        if (g > 0 && g < i) g = i;
        if (b > 0 && b < i) b = i;
        return (c & 0xFF000000) | (Math.min((int) (r / FAKTOR), 255) << 16) | (Math.min((int) (g / FAKTOR), 255) << 8)
                | Math.min((int) (b / FAKTOR), 255);
    }

    /** Like {@code java.awt.Color.darker()}: each channel times 0.7 */
    static int dunkler(int c) {
        int r = Math.max((int) (((c >> 16) & 0xFF) * FAKTOR), 0);
        int g = Math.max((int) (((c >> 8) & 0xFF) * FAKTOR), 0);
        int b = Math.max((int) ((c & 0xFF) * FAKTOR), 0);
        return (c & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /** The same colour with a different opacity (0 to 255) */
    static int mitDeckkraft(int c, int alpha) {
        return (alpha << 24) | (c & 0xFFFFFF);
    }
}
