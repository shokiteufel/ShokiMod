package com.shokiteufel.shokimod.fishingprofit;

import java.util.List;

/** The eight stats that matter for fishing, by number: the character builder adds them up */
public final class Stat {

    public static final int FS = 0, SCC = 1, DHC = 2, TPC = 3, TRC = 4, MF = 5, TRACK = 6, HF = 7, COUNT = 8;

    /** As the game's menus write them */
    public static final List<String> NAMES = List.of("Fishing Speed", "Sea Creature Chance", "Double Hook Chance", "Trophy Chance", "Treasure Chance",
            "Magic Find", "Tracking", "Hunting Fortune");
    public static final List<String> SHORT = List.of("FS", "SCC", "DHC", "Trophy", "Treasure", "MF", "Tracking", "HF");
    public static final List<String> GROUPS = List.of("Fishing stats", "Magic Find", "Tracking", "Hunting Fortune");

    /** One colour per stat, used for every name and number of it */
    private static final int[] COLOURS = {0xFF5FD7FF, 0xFF46CDA5, 0xFF829BFF, 0xFFFFA04B, 0xFFFAD75A, 0xFFCD96FF, 0xFFFF7D96, 0xFF8CDC64};

    private Stat() {
    }

    public static int colour(int stat) {
        return COLOURS[stat];
    }

    public static int groupOf(int stat) {
        return stat < MF ? 0 : stat - MF + 1;
    }

    /** The five fishing stats are the ones Bobbin' Time raises by percent */
    public static boolean percent(int stat) {
        return stat < MF;
    }
}
