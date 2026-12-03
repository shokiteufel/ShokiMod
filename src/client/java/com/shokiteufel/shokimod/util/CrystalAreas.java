package com.shokiteufel.shokimod.util;

/**
 * Die fuenf Gebiete der Crystal Hollows auf der Karte (Mining > Map, seit 2.9.5): vier Viertel um die Mitte und der Kreis der Nucleus in der Mitte.
 *
 * <p>Wunsch des Users (3.12., Bild von Skyblockers Karte neben der eigenen): "die 2. Map ist die von Shoki, da fehlt gewaltig was, bitte die 5 Areas einfuegen, mit den gleichen
 * Farben". Skyblocker legt ein Bild der Gebiete unter die Karte ({@code crystals_map.png}, 621 mal 621 Punkte - ein Punkt je Block der Welt von 202 bis 823). Dieses Bild ist nicht
 * uebernommen; hier sind die Gebiete Flaechen und ein Kreis, die die Karte selbst zeichnet. Aus dem Bild stammen nur Werte, die sich messen lassen: die Farben der fuenf
 * Gebiete, die Mitte der Teilung (X und Z = 512, wo die Nucleus liegt) und der Halbmesser des Kreises (58,5 Bloecke). Welches Viertel wo liegt, stimmt mit den vier Eingaengen der
 * Nucleus ueberein, die Skyblocker kennt (sie liegen selbst schon im Kreis): Goblin Holdout bei (475, 551) liegt westlich und suedlich der Mitte, Precursor Remnants bei (551, 551)
 * oestlich und suedlich, Mithril Deposits bei (551, 475) oestlich und noerdlich; Jungle bleibt nordwestlich. Norden ist oben (wie bei der Karte selbst).
 *
 * <p>Alles hier ist rein gerechnet, ohne das Spiel: die Gebiete, ihre Farben, die Teilung und der Kreis in Punkten einer Karte beliebiger Groesse. Gezeichnet wird in
 * {@code CrystalMapPanel}.
 */
public final class CrystalAreas {

    /** Die fuenf Gebiete mit dem Namen, wie ihn das Spiel schreibt, und ihrer Farbe (RGB, ohne Deckkraft) - am Bild von Skyblocker gemessen */
    public enum Area {
        /** Nordwesten: niedriges X, niedriges Z */
        JUNGLE("Jungle", 0x2BB673),
        /** Nordosten: hohes X, niedriges Z */
        MITHRIL_DEPOSITS("Mithril Deposits", 0x25AAE1),
        /** Suedwesten: niedriges X, hohes Z */
        GOBLIN_HOLDOUT("Goblin Holdout", 0x764C29),
        /** Suedosten: hohes X, hohes Z */
        PRECURSOR_REMNANTS("Precursor Remnants", 0x6D6E71),
        /** Der Kreis in der Mitte */
        NUCLEUS("Nucleus", 0x662D91);

        public final String label;
        public final int rgb;

        Area(String label, int rgb) {
            this.label = label;
            this.rgb = rgb;
        }

        /** Ein Viertel (alles ausser dem Kreis in der Mitte) */
        public boolean isQuadrant() {
            return this != NUCLEUS;
        }
    }

    /** Die Mitte der Welt in X und Z: hier teilen sich die Viertel, hier liegt die Nucleus */
    public static final int CENTER = 512;
    /** Der Halbmesser des Kreises der Nucleus in Bloecken (am Bild gemessen: 117 Punkte breit) */
    public static final double NUCLEUS_RADIUS = 58.5;

    private CrystalAreas() {
    }

    /** In welchem Gebiet liegt diese Stelle der Welt? Innerhalb des Kreises die Nucleus, sonst das Viertel */
    public static Area areaAt(double x, double z) {
        double dx = x - CENTER;
        double dz = z - CENTER;
        if (dx * dx + dz * dz <= NUCLEUS_RADIUS * NUCLEUS_RADIUS) return Area.NUCLEUS;
        return quadrantAt(x, z);
    }

    /** In welchem Viertel liegt diese Stelle der Welt - ohne den Kreis der Nucleus, der ueber den Vierteln liegt (westlich und noerdlich: Jungle ...) */
    public static Area quadrantAt(double x, double z) {
        if (x < CENTER) return z < CENTER ? Area.JUNGLE : Area.GOBLIN_HOLDOUT;
        return z < CENTER ? Area.MITHRIL_DEPOSITS : Area.PRECURSOR_REMNANTS;
    }

    /** Die Stelle der Teilung auf einer Karte der Kantenlaenge {@code size} (X wie Z): die Mitte der Welt, gerundet - bei 100 Punkten genau 50 */
    public static int splitAt(int size) {
        return (int) Math.round((CENTER - CrystalPlaces.MIN_XZ) / (double) CrystalPlaces.SPAN * size);
    }

    /** Der Halbmesser des Kreises der Nucleus auf einer Karte der Kantenlaenge {@code size}, gerundet - bei 100 Punkten 9 */
    public static int nucleusRadius(int size) {
        return (int) Math.round(NUCLEUS_RADIUS / CrystalPlaces.SPAN * size);
    }

    /**
     * Die Grenzen eines Viertels auf einer Karte der Kantenlaenge {@code size}: links, oben, rechts, unten (rechts und unten nicht eingeschlossen). Fuer den Kreis der Nucleus gibt
     * es keine Grenzen (null).
     */
    public static int[] quadrantBounds(Area area, int size) {
        int split = splitAt(size);
        return switch (area) {
            case JUNGLE -> new int[] {0, 0, split, split};
            case MITHRIL_DEPOSITS -> new int[] {split, 0, size, split};
            case GOBLIN_HOLDOUT -> new int[] {0, split, split, size};
            case PRECURSOR_REMNANTS -> new int[] {split, split, size, size};
            case NUCLEUS -> null;
        };
    }

    /**
     * Wie weit ein Kreis vom Halbmesser {@code radius} in jeder Zeile von seiner Mitte nach links und rechts reicht: Zeile {@code dy} (von {@code -radius} bis {@code +radius}) steht an
     * der Stelle {@code dy + radius} des Feldes. Die Breite einer Zeile ist {@code 2 * halbeBreite + 1}.
     */
    public static int[] halfWidths(int radius) {
        int[] out = new int[2 * radius + 1];
        double edge = radius + 0.5;
        for (int dy = -radius; dy <= radius; dy++) {
            out[dy + radius] = (int) Math.floor(Math.sqrt(edge * edge - (double) dy * dy));
        }
        return out;
    }

    /** Die Schrift auf einem Grund dieser Farbe: schwarz auf hellem Grund, weiss auf dunklem (nach der Helligkeit des Grundes), als ARGB */
    public static int labelColour(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int brightness = (299 * r + 587 * g + 114 * b) / 1000;
        return brightness > 128 ? 0xFF000000 : 0xFFFFFFFF;
    }

    /** Der Name des Gebiets in Zeilen: je Wort eine ("Mithril Deposits" -> "Mithril", "Deposits"), damit er in ein Viertel passt */
    public static String[] lines(Area area) {
        return area.label.split(" ");
    }
}
