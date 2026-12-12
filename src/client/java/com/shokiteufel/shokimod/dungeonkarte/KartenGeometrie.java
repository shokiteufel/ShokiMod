package com.shokiteufel.shokimod.dungeonkarte;

/**
 * Where a grid slot lies on the 128 x 128 point canvas of the map. The dimensions are those of the Hypixel map: rooms of 16 points,
 * with gaps of 4 between them (a room including gap occupies 20 points, six rooms 116). Pure computation, without Minecraft.
 */
public final class KartenGeometrie {

    public static final int LEINWAND = 128;
    public static final int RAUM = 16;
    public static final int FUGE = 4;
    public static final int SCHRITT = RAUM + FUGE;
    /** Width of a door that is narrower than the gap between two rooms is long */
    public static final int TUER = 6;

    private KartenGeometrie() {
    }

    /**
     * The rectangle {x, y, width, height} of a grid slot, without offset.
     *
     * @param tuer whether the slot is a door (narrower and placed in the middle of the gap)
     */
    public static int[] rechteck(int zeile, int spalte, boolean tuer) {
        return rechteck(zeile, spalte, tuer, TUER);
    }

    /** Like {@link #rechteck(int, int, boolean)}, with a door width of choice ("Door Width" in Noamm: 6 to 10) */
    public static int[] rechteck(int zeile, int spalte, boolean tuer, int tuerBreite) {
        boolean zeileGerade = (zeile & 1) == 0;
        boolean spalteGerade = (spalte & 1) == 0;
        if (zeileGerade && spalteGerade) {
            return new int[] {(spalte / 2) * SCHRITT, (zeile / 2) * SCHRITT, RAUM, RAUM};
        }
        if (zeileGerade) {
            // between two rooms side by side
            int x = ((spalte - 1) / 2) * SCHRITT + RAUM;
            int y = (zeile / 2) * SCHRITT;
            return tuer ? new int[] {x, y + (RAUM - tuerBreite) / 2, FUGE, tuerBreite} : new int[] {x, y, FUGE, RAUM};
        }
        if (spalteGerade) {
            // between two rooms one above the other
            int x = (spalte / 2) * SCHRITT;
            int y = ((zeile - 1) / 2) * SCHRITT + RAUM;
            return tuer ? new int[] {x + (RAUM - tuerBreite) / 2, y, tuerBreite, FUGE} : new int[] {x, y, RAUM, FUGE};
        }
        // the crossing of four rooms
        return new int[] {((spalte - 1) / 2) * SCHRITT + RAUM, ((zeile - 1) / 2) * SCHRITT + RAUM, FUGE, FUGE};
    }

    /** The bounding rectangle {left, top, right, bottom} of all occupied slots; without slots the whole 6 x 6 grid */
    public static int[] begrenzung(Raster raster) {
        int links = Integer.MAX_VALUE;
        int oben = Integer.MAX_VALUE;
        int rechts = Integer.MIN_VALUE;
        int unten = Integer.MIN_VALUE;
        for (int i = 0; i < Raster.PLAETZE; i++) {
            Kachel k = raster.get(i);
            if (k == null) continue;
            int[] r = rechteck(i / Raster.KANTE, i % Raster.KANTE, k.art == Kachel.Art.TUER);
            links = Math.min(links, r[0]);
            oben = Math.min(oben, r[1]);
            rechts = Math.max(rechts, r[0] + r[2]);
            unten = Math.max(unten, r[1] + r[3]);
        }
        if (links == Integer.MAX_VALUE) return new int[] {0, 0, 6 * RAUM + 5 * FUGE, 6 * RAUM + 5 * FUGE};
        return new int[] {links, oben, rechts, unten};
    }

    /** How far the map is shifted right and down so that the occupied part is in the middle of the canvas: {x, y} */
    public static int[] verschiebung(int[] begrenzung) {
        int breite = begrenzung[2] - begrenzung[0];
        int hoehe = begrenzung[3] - begrenzung[1];
        return new int[] {(LEINWAND - breite) / 2 - begrenzung[0], (LEINWAND - hoehe) / 2 - begrenzung[1]};
    }

    /**
     * The corner at which Noamm lets the grid begin: the start from Hypixel's map, only a 5 becomes a 6 (its initial value before
     * calibration is 5 and counts as 6: this way a full grid of 116 points lies centered within the 128).
     */
    public static int noammEcke(int anfang) {
        return anfang == 5 ? 6 : anfang;
    }

    /** The canvas position of a world coordinate (block) in one direction, without offset; the first room begins at START - 16 */
    public static float weltZuLeinwand(double welt) {
        return (float) ((welt - (Raster.START - RAUM)) * SCHRITT / Raster.RAUM);
    }
}
