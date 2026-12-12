package com.shokiteufel.shokimod.dungeonkarte;

/**
 * The kind of a dungeon room. The color numbers are those of the Hypixel map (entrance 30, blood 18, fairy 82, rare 34,
 * miniboss 74, puzzle 66, trap 62, normal 63), this is how the {@link KartenLeser} reads them off.
 */
public enum RaumTyp {
    BLUT, FAIRY, SELTEN, MINIBOSS, PUZZLE, FALLE, NORMAL, EINGANG;

    /** The type for a color of the Hypixel map; null if the color does not mean a room */
    public static RaumTyp vonKartenfarbe(int farbe) {
        return switch (farbe) {
            case 18 -> BLUT;
            case 82 -> FAIRY;
            case 34 -> SELTEN;
            case 74 -> MINIBOSS;
            case 66 -> PUZZLE;
            case 62 -> FALLE;
            case 63, 85 -> NORMAL;
            case 30 -> EINGANG;
            default -> null;
        };
    }

    /** The type from the room table (BLOOD, FAIRY, RARE, CHAMPION, PUZZLE, TRAP, NORMAL, ENTRANCE); unknown names count as normal */
    static RaumTyp vonTabelle(String name) {
        if (name == null) return NORMAL;
        return switch (name) {
            case "BLOOD" -> BLUT;
            case "FAIRY" -> FAIRY;
            case "RARE" -> SELTEN;
            case "CHAMPION" -> MINIBOSS;
            case "PUZZLE" -> PUZZLE;
            case "TRAP" -> FALLE;
            case "ENTRANCE" -> EINGANG;
            default -> NORMAL;
        };
    }
}
