package com.shokiteufel.shokimod.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The SkyBlock year for a point in time - and who governs it.
 *
 * A year lasts 124 hours of real time: twelve months of 31 days each, one day twenty
 * minutes. The calculation starts from the beginning of the first year, and that is fixed; Hypixel
 * does not shift it. Cross-checked on 03.10.2026 with the election API: the
 * formula gives year 517, and there is a mayor there who was elected in year 516
 * - the election is held in late summer, and office is taken the year after. Both fit.
 *
 * Who is currently governing is in a list that can be retrieved without a key. It does not
 * keep past mayors; that is why the mod records them itself at the change of day,
 * as long as it is running.
 */
public final class SkyBlockYear {

    /** Start of the first SkyBlock year, in milliseconds */
    private static final long EPOCH = 1_560_275_700_000L;
    /** One year: 124 hours */
    private static final long YEAR_MILLIS = 446_400_000L;

    public static final RemoteMap<String> ELECTION = new RemoteMap<>(
            "mayor",
            "https://api.hypixel.net/v2/resources/skyblock/election",
            "mayor.json",
            20 * 60 * 1000L,
            SkyBlockYear::parse);

    private SkyBlockYear() {
    }

    /** The year for a point in time. Before the start there is no year, then this is 0 */
    public static int yearOf(long millis) {
        if (millis < EPOCH) return 0;
        return (int) ((millis - EPOCH) / YEAR_MILLIS) + 1;
    }

    /** When a year started */
    public static long startOf(int year) {
        return EPOCH + (long) (year - 1) * YEAR_MILLIS;
    }

    /** The mayor who is currently governing - or "" */
    public static String mayor() {
        String name = ELECTION.get("mayor");
        return name == null ? "" : name;
    }

    /** The perks of the current mayor, separated by commas - or "" */
    public static String perks() {
        String perks = ELECTION.get("perks");
        return perks == null ? "" : perks;
    }

    /** The one perk the minister brings along - or "" */
    public static String ministerPerk() {
        String perk = ELECTION.get("ministerPerk");
        return perk == null ? "" : perk;
    }

    /**
     * Does this perk currently apply - as a perk of the mayor or as that of the minister? The name is compared without regard to upper and lower case ("Pest Eradicator").
     * As long as the election API has not been loaded, none applies.
     */
    public static boolean hasPerk(String name) {
        ELECTION.prefetch();
        return perkIn(perks(), ELECTION.get("ministerPerk"), name);
    }

    /** Pure: is the perk in the mayor's list (separated by commas), or is it the minister's? */
    static boolean perkIn(String mayorPerks, String ministerPerk, String name) {
        if (name == null || name.isBlank()) return false;
        String wanted = name.trim();
        if (ministerPerk != null && ministerPerk.trim().equalsIgnoreCase(wanted)) return true;
        if (mayorPerks == null || mayorPerks.isBlank()) return false;
        for (String perk : mayorPerks.split(",")) {
            if (perk.trim().equalsIgnoreCase(wanted)) return true;
        }
        return false;
    }

    public static boolean ready() {
        ELECTION.prefetch();
        return ELECTION.ready();
    }

    static Map<String, String> parse(JsonObject root) {
        Map<String, String> out = new LinkedHashMap<>();
        JsonObject mayor = root.getAsJsonObject("mayor");
        if (mayor == null) return out;

        if (mayor.has("name")) out.put("mayor", mayor.get("name").getAsString());
        if (mayor.has("key")) out.put("key", mayor.get("key").getAsString());

        JsonObject election = mayor.getAsJsonObject("election");
        if (election != null && election.has("year")) {
            // The election is held in late summer, the governing happens the year after
            out.put("year", String.valueOf(election.get("year").getAsInt() + 1));
        }

        StringBuilder perks = new StringBuilder();
        JsonElement liste = mayor.get("perks");
        if (liste != null && liste.isJsonArray()) {
            for (JsonElement perk : liste.getAsJsonArray()) {
                if (!perk.isJsonObject()) continue;
                JsonObject p = perk.getAsJsonObject();
                if (!p.has("name")) continue;
                if (!perks.isEmpty()) perks.append(", ");
                perks.append(p.get("name").getAsString());
            }
        }
        if (!perks.isEmpty()) out.put("perks", perks.toString());

        // The minister (the runner-up of the election) brings a perk along: "minister": {"name": "Finnegan", "perk": {"name": "Pest Eradicator", ...}}
        JsonElement minister = mayor.get("minister");
        if (minister != null && minister.isJsonObject()) {
            JsonElement perk = minister.getAsJsonObject().get("perk");
            if (perk != null && perk.isJsonObject() && perk.getAsJsonObject().has("name")) {
                out.put("ministerPerk", perk.getAsJsonObject().get("name").getAsString());
            }
        }
        return out;
    }
}
