package com.shokiteufel.shokimod.chat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.util.RemoteMap;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The players whose island you can visit to collect cake souls - the suggestions behind {@code /visit} (Chat > Tab Complete > VIP Visits).
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code PlayerTabComplete}, {@code VipVisitsJson}). SkyHanni reads the names from its repo data
 * ({@code constants/VipVisits.json}, key {@code vipVisits}); they change when someone hands out the souls. The implementation is original work: Java.
 *
 * <p>Two sources, as with {@link SackItems}: the bundled names (as of 28 November 2026), so that something is there right the first time, and the same file from the network,
 * refreshed once a day ({@link RemoteMap}); both together, without duplicates, the spelling stays as it is there ("PortalHub"). If the network part fails,
 * the bundled ones apply alone.
 */
public final class VipVisits {

    /** As of 28 November 2026, from {@code constants/VipVisits.json} in the SkyHanni-REPO */
    static final List<String> BUNDLED = List.of("prtlhub", "PortalHub", "cake_hub", "Hubportal", "MelonKingDe", "Minikloon");

    private static final String SKYHANNI_REPO = "https://raw.githubusercontent.com/hannibal002/SkyHanni-REPO/main/constants/VipVisits.json";

    /** The names from the network (only the keys count); the last state stays on disk */
    static final RemoteMap<Boolean> FEED = new RemoteMap<>("vip visits", SKYHANNI_REPO, "vip-visits.json", 24 * 60 * 60 * 1000L, VipVisits::parse);

    private static boolean warned = false;

    private VipVisits() {
    }

    /** The names from the response ({@code {"vipVisits": ["prtlhub", ...]}}) */
    static Map<String, Boolean> parse(JsonObject root) {
        Map<String, Boolean> out = new HashMap<>();
        JsonElement names = root.get("vipVisits");
        if (names == null || !names.isJsonArray()) return out;
        for (JsonElement name : names.getAsJsonArray()) {
            if (name.isJsonPrimitive() && !name.getAsString().isBlank()) out.put(name.getAsString().trim(), Boolean.TRUE);
        }
        return out;
    }

    /** The names now: first the bundled ones in their order, then whatever else the network names, alphabetically; without duplicates (upper and lower case count as equal) */
    public static List<String> names() {
        Set<String> all = new LinkedHashSet<>(BUNDLED);
        try {
            FEED.prefetch();
            Set<String> extra = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            extra.addAll(FEED.keys());
            for (String name : BUNDLED) extra.remove(name);
            all.addAll(extra);
        } catch (RuntimeException e) {
            // The suggestions must never depend on what is loaded later
            if (!warned) {
                warned = true;
                ShokiMod.LOGGER.warn("[Chat] /visit suggestions go on without the downloaded VIP list: {}", e.toString());
            }
        }
        return List.copyOf(all);
    }
}
