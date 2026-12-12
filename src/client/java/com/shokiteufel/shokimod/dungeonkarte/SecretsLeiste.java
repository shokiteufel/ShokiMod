package com.shokiteufel.shokimod.dungeonkarte;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The secrets of the room one is standing in: Hypixel shows them in the action bar in the dungeon as "0/1 Secrets" ("§70/1 Secrets" in grey,
 * recording 09.11., 17:05). First number: already found, second: in the room. Only there does it say how many one already has - the map of the rooms
 * only knows the total number.
 */
public final class SecretsLeiste {
    private SecretsLeiste() {
    }

    /** Found and in the room in total */
    public record Stand(int gefunden, int gesamt) {
    }

    /** Not the tail of a longer number: before it there is "127/127", the health numbers of the same bar */
    private static final Pattern SECRETS = Pattern.compile("(?<![\\d,])(\\d+)\\s*/\\s*(\\d+)\\s+Secrets?\\b");

    /** Read the state from the text of the action bar (without color codes); null if the bar does not state one */
    public static Stand lesen(String leiste) {
        if (leiste == null) {
            return null;
        }
        Matcher m = SECRETS.matcher(leiste);
        if (!m.find()) {
            return null;
        }
        try {
            int gefunden = Integer.parseInt(m.group(1));
            int gesamt = Integer.parseInt(m.group(2));
            return gesamt > 0 && gefunden >= 0 && gefunden <= gesamt ? new Stand(gefunden, gesamt) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * On which grid slot (row * 11 + column, always a room center: even row, even column) does a world position lie? -1 outside
     * the grid (boss room, anteroom). The first room is centered on {@link Raster#START}, a room is {@link Raster#RAUM} blocks large.
     */
    public static int platz(double weltX, double weltZ) {
        int spalte = raum(weltX);
        int zeile = raum(weltZ);
        if (spalte < 0 || zeile < 0) {
            return -1;
        }
        return (2 * zeile) * Raster.KANTE + 2 * spalte;
    }

    /** The room (0 to 5) of a world coordinate in one direction, -1 outside */
    static int raum(double welt) {
        int r = (int) Math.floor((welt - Raster.START + Raster.RAUM / 2.0) / Raster.RAUM);
        return r >= 0 && r <= (Raster.KANTE - 1) / 2 ? r : -1;
    }
}
