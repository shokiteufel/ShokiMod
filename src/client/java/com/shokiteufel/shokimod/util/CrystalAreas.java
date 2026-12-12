package com.shokiteufel.shokimod.util;

/**
 * The five areas of the Crystal Hollows on the map (Mining > Map, since 2.9.5): four quarters around the center and the circle of the Nucleus in the center.
 *
 * <p>User request (3.12., picture of Skyblocker's map next to their own): "the 2nd map is the one from Shoki, there's a huge amount missing, please add the 5 areas, with the same
 * colors". Skyblocker puts a picture of the areas under the map ({@code crystals_map.png}, 621 by 621 pixels - one pixel per block of the world from 202 to 823). This picture was not
 * adopted; here the areas are rectangles and a circle that the map draws itself. Only values that can be measured come from the picture: the colors of the five
 * areas, the center of the division (X and Z = 512, where the Nucleus is) and the radius of the circle (58.5 blocks). Which quarter is where matches the four entrances of the
 * Nucleus that Skyblocker knows (they are themselves already inside the circle): Goblin Holdout at (475, 551) is west and south of the center, Precursor Remnants at (551, 551)
 * east and south, Mithril Deposits at (551, 475) east and north; Jungle remains northwest. North is up (as with the map itself).
 *
 * <p>Everything here is pure calculation, without the game: the areas, their colors, the division and the circle in pixels of a map of any size. Drawing happens in
 * {@code CrystalMapPanel}.
 */
public final class CrystalAreas {

    /** The five areas with the name as the game writes it, and their color (RGB, without opacity) - measured on Skyblocker's picture */
    public enum Area {
        /** Northwest: low X, low Z */
        JUNGLE("Jungle", 0x2BB673),
        /** Northeast: high X, low Z */
        MITHRIL_DEPOSITS("Mithril Deposits", 0x25AAE1),
        /** Southwest: low X, high Z */
        GOBLIN_HOLDOUT("Goblin Holdout", 0x764C29),
        /** Southeast: high X, high Z */
        PRECURSOR_REMNANTS("Precursor Remnants", 0x6D6E71),
        /** The circle in the center */
        NUCLEUS("Nucleus", 0x662D91);

        public final String label;
        public final int rgb;

        Area(String label, int rgb) {
            this.label = label;
            this.rgb = rgb;
        }

        /** A quarter (everything except the circle in the center) */
        public boolean isQuadrant() {
            return this != NUCLEUS;
        }
    }

    /** The center of the world in X and Z: this is where the quarters divide, this is where the Nucleus is */
    public static final int CENTER = 512;
    /** The radius of the Nucleus circle in blocks (measured on the picture: 117 pixels wide) */
    public static final double NUCLEUS_RADIUS = 58.5;

    private CrystalAreas() {
    }

    /** In which area is this spot of the world? Inside the circle the Nucleus, otherwise the quarter */
    public static Area areaAt(double x, double z) {
        double dx = x - CENTER;
        double dz = z - CENTER;
        if (dx * dx + dz * dz <= NUCLEUS_RADIUS * NUCLEUS_RADIUS) return Area.NUCLEUS;
        return quadrantAt(x, z);
    }

    /** In which quarter is this spot of the world - without the Nucleus circle, which lies over the quarters (west and north: Jungle ...) */
    public static Area quadrantAt(double x, double z) {
        if (x < CENTER) return z < CENTER ? Area.JUNGLE : Area.GOBLIN_HOLDOUT;
        return z < CENTER ? Area.MITHRIL_DEPOSITS : Area.PRECURSOR_REMNANTS;
    }

    /** The position of the division on a map with edge length {@code size} (X as well as Z): the center of the world, rounded - exactly 50 at 100 pixels */
    public static int splitAt(int size) {
        return (int) Math.round((CENTER - CrystalPlaces.MIN_XZ) / (double) CrystalPlaces.SPAN * size);
    }

    /** The radius of the Nucleus circle on a map with edge length {@code size}, rounded - 9 at 100 pixels */
    public static int nucleusRadius(int size) {
        return (int) Math.round(NUCLEUS_RADIUS / CrystalPlaces.SPAN * size);
    }

    /**
     * The bounds of a quarter on a map with edge length {@code size}: left, top, right, bottom (right and bottom not included). For the Nucleus circle there
     * are no bounds (null).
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
     * How far a circle with radius {@code radius} reaches to the left and right of its center in each row: row {@code dy} (from {@code -radius} to {@code +radius}) is at
     * position {@code dy + radius} of the array. The width of a row is {@code 2 * halbeBreite + 1}.
     */
    public static int[] halfWidths(int radius) {
        int[] out = new int[2 * radius + 1];
        double edge = radius + 0.5;
        for (int dy = -radius; dy <= radius; dy++) {
            out[dy + radius] = (int) Math.floor(Math.sqrt(edge * edge - (double) dy * dy));
        }
        return out;
    }

    /** The text on a background of this color: black on a light background, white on a dark one (by the brightness of the background), as ARGB */
    public static int labelColour(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int brightness = (299 * r + 587 * g + 114 * b) / 1000;
        return brightness > 128 ? 0xFF000000 : 0xFFFFFFFF;
    }

    /** The name of the area in lines: one per word ("Mithril Deposits" -> "Mithril", "Deposits"), so that it fits into a quarter */
    public static String[] lines(Area area) {
        return area.label.split(" ");
    }
}
