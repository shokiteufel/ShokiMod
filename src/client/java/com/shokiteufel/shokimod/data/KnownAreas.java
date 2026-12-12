package com.shokiteufel.shokimod.data;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Selection list of the areas for the location filter of chat rules.
 *
 * The base set comes from Skyblocker's Location enum (LGPL-3.0) and covers the
 * known islands. Because the tab list subdivides more finely than this enum -
 * "Critter Safari Entrance" instead of just "Safari" - and Hypixel keeps adding
 * areas, the list grows during operation: every area entered that is not yet
 * known is added and saved in the config.
 */
public final class KnownAreas {

    /** Known islands as a starting point, so that the selection does not begin empty */
    private static final List<String> SEED = List.of(
            "Private Island", "Garden", "Hub", "The Farming Islands", "The Park",
            "Spider's Den", "The End", "Crimson Isle", "Gold Mine", "Deep Caverns",
            "Dwarven Mines", "Backwater Bayou", "Dungeon Hub", "Jerry's Workshop",
            "The Rift", "Dark Auction", "Crystal Hollows", "Dungeons", "Kuudra's Hollow",
            "Glacite Mineshafts", "Moonglade Marsh", "Torrhus Canyon", "Safari", "Lotus Atoll"
    );

    private KnownAreas() {
    }

    /**
     * Remembers an entered area if it is new.
     * Is called on every tab list pass, so it has to stay cheap.
     */
    public static void observe(String area) {
        if (!isUsable(area)) return;

        List<String> discovered = ModConfig.INSTANCE.chat.discoveredAreas;
        if (discovered == null) return;
        if (SEED.contains(area) || discovered.contains(area)) return;

        discovered.add(area);
        ModConfig.INSTANCE.saveNow();
    }

    /** Base set and self-discovered areas, without duplicates, in a stable order */
    public static List<String> all() {
        Set<String> merged = new LinkedHashSet<>(SEED);
        List<String> discovered = ModConfig.INSTANCE.chat.discoveredAreas;
        if (discovered != null) {
            for (String area : discovered) {
                if (isUsable(area)) merged.add(area);
            }
        }
        return new ArrayList<>(merged);
    }

    /** Only the self-discovered ones - for showing how many have been added */
    public static int discoveredCount() {
        List<String> discovered = ModConfig.INSTANCE.chat.discoveredAreas;
        return discovered == null ? 0 : discovered.size();
    }

    public static boolean isSeeded(String area) {
        return SEED.contains(area);
    }

    private static boolean isUsable(String area) {
        return area != null && !area.isBlank() && !"Unknown".equals(area);
    }
}
