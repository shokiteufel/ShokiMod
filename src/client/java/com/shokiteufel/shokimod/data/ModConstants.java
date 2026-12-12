package com.shokiteufel.shokimod.data;

/** Fixed strings from Hypixel and a few comparison helpers. */
public class ModConstants {

    // A name tag text that is already fully colored and should not be read as a number
    public static final String RAW_HEALTH_PREFIX = "RAW:";

    // ---- Location detection ----
    public static final String GAME_TYPE_SKYBLOCK = "SKYBLOCK";
    public static final String MAP_SAFARI = "Safari";
    public static final String MAP_MOONGLADE_MARSH = "Moonglade Marsh";
    public static final String MAP_JERRYS_WORKSHOP = "Jerry's Workshop";
    public static final String MAP_TORRHUS_CANYON = "Torrhus Canyon";
    public static final String MAP_GLACITE_MINESHAFTS = "Glacite Mineshafts";
    public static final String MAP_CRYSTAL_HOLLOWS = "Crystal Hollows";

    // Lines of the tab list from which area and server come
    public static final String TAB_AREA_PREFIX = "Area:";
    public static final String TAB_SERVER_PREFIX = "Server:";

    // Title of the sidebar by which SkyBlock can be recognized
    public static final String SIDEBAR_SKYBLOCK_TITLE = "SKYBLOCK";

    public static boolean containsIgnoreCase(String source, String target) {
        return source != null && target != null
                && source.toLowerCase(java.util.Locale.ROOT).contains(target.toLowerCase(java.util.Locale.ROOT));
    }

    public static boolean startsWithIgnoreCase(String source, String prefix) {
        return source != null && prefix != null
                && source.toLowerCase(java.util.Locale.ROOT).startsWith(prefix.toLowerCase(java.util.Locale.ROOT));
    }
}
