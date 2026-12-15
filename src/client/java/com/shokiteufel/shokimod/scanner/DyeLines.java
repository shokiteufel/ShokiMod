package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.data.RareLootParser;
import com.shokiteufel.shokimod.data.RareLootParser.Drop;

/**
 * Which dye lines mean a dye for this player. No Minecraft types.
 *
 * <p>A dye has no "RARE DROP!" line: "WOW! [MVP+] Name found a Periwinkle Dye!" goes to the whole server, so only the own name counts. A dye
 * shared by somebody else is proven by the line "LOOT SHARE! Iceberg Dye", which only the receiver gets. The profit tracker knew neither
 * line, and the inventory does not reliably show the dye as loot: a find worth 239M was missing (user, 15.12.).
 */
final class DyeLines {

    /** Announcement and receipt of the same dye come right after one another */
    private static final long SAME_DYE_NANOS = 20_000_000_000L;

    private String lastDye;
    private long lastNanos;

    /**
     * @param clean   the trimmed line without colours
     * @param ownName the name of the player, or null if unknown
     * @return the dye this player got, or null (no dye line, somebody else's dye, or the second line about the same dye)
     */
    Drop read(String clean, String ownName, long nanos) {
        RareLootParser.DyeFind find = RareLootParser.parseDye(clean);
        Drop drop;
        boolean mayRepeat;
        if (find != null) {
            if (ownName == null || !ownName.equalsIgnoreCase(find.player())) {
                return null;
            }
            drop = find.drop();
            mayRepeat = find.shared();
        } else {
            drop = RareLootParser.parseDyeShare(clean);
            if (drop == null) {
                return null;
            }
            mayRepeat = true;
        }
        boolean seen = drop.displayName().equalsIgnoreCase(lastDye) && nanos - lastNanos <= SAME_DYE_NANOS;
        if (mayRepeat && seen) {
            return null;
        }
        lastDye = drop.displayName();
        lastNanos = nanos;
        return drop;
    }

    /** A dye is destroyed by no deletor and goes into no sack: a sack message that does not name it says nothing about it */
    static boolean isDye(java.util.List<String> ids) {
        for (String id : ids) {
            if (id.startsWith("DYE_")) {
                return true;
            }
        }
        return false;
    }

    void clear() {
        lastDye = null;
    }
}
