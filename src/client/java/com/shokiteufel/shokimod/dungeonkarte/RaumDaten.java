package com.shokiteufel.shokimod.dungeonkarte;

/**
 * An entry of the room table: name, kind, how many tiles the room occupies, the core hashes (one per tile) and what is in it.
 *
 * @param kacheln how many grid slots the room occupies (1x1 = 1, 1x2 = 2, L = 3, 2x2 = 4 ...); 0 = unknown
 */
public record RaumDaten(String name, RaumTyp typ, int kacheln, int[] kerne, int geheimnisse, int crypts) {

    /** A room whose hash the table does not know (or that only the Hypixel map shows): only the kind is known */
    public static RaumDaten unbekannt(RaumTyp typ) {
        return new RaumDaten("Unknown", typ, 0, new int[0], 0, 0);
    }

    public boolean istUnbekannt() {
        return "Unknown".equals(name) && kacheln == 0;
    }
}
