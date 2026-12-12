package com.shokiteufel.shokimod.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The experience tables of the pets: what a level costs and where it ends.
 *
 * The numbers are in the NotEnoughUpdates repository, from which the mod already
 * fetches item names anyway. Here they are used to answer the three questions that the box on
 * the screen asks: how high does this pet go? How much experience lies up to there?
 * And what does the last level cost - because the overflow is measured against that.
 *
 * <p><b>Overflow levels:</b> Hypixel does not show them, they are a calculation of the
 * mods. Whoever has reached the max level keeps collecting experience; for every full cost
 * of the last level, one level above it counts. Verified on a Golden Dragon
 * with 627,958,704.5 overflow experience: divided by 1,886,700 gives 332.8 -
 * and the game showed [332].
 */
public final class PetLevels {

    private static final String ENDPOINT =
            "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/pets.json";
    /** The tables almost never change - checking once a day is enough */
    private static final long REFRESH_MILLIS = 24 * 60 * 60 * 1000L;
    private static final int DEFAULT_MAX_LEVEL = 100;

    /** Everything a pet needs for the calculation */
    public record Table(List<Integer> steps, int offset, int maxLevel) {

        /** Experience that must have been collected in total up to this level */
        public double totalTo(int level) {
            int bis = offset + Math.max(1, Math.min(level, maxLevel)) - 1;
            double sum = 0;
            for (int i = offset; i < bis && i < steps.size(); i++) sum += steps.get(i);
            return sum;
        }

        /** What the last regular level costs - the measure for the overflow */
        public int lastStep() {
            int index = Math.min(offset + maxLevel - 2, steps.size() - 1);
            return index >= 0 && index < steps.size() ? steps.get(index) : 0;
        }
    }

    private static final RemoteMap<JsonElement> SOURCE = new RemoteMap<>(
            "pet levels", ENDPOINT, "pet-levels.json", REFRESH_MILLIS, PetLevels::parse);

    /** Prepared, so that the response is not walked through anew on every frame */
    private static final Map<String, Table> cache = new ConcurrentHashMap<>();

    private PetLevels() {
    }

    private static Map<String, JsonElement> parse(JsonObject root) {
        Map<String, JsonElement> out = new ConcurrentHashMap<>();
        for (String key : List.of("pet_levels", "pet_rarity_offset", "custom_pet_leveling")) {
            JsonElement value = root.get(key);
            if (value != null && !value.isJsonNull()) out.put(key, value);
        }
        // New data invalidates the prepared tables
        if (!out.isEmpty()) cache.clear();
        return out;
    }

    public static boolean ready() {
        SOURCE.prefetch();
        return SOURCE.get("pet_levels") != null;
    }

    public static String status() {
        return SOURCE.status();
    }

    /**
     * The table for this pet, or null as long as the numbers are not there yet.
     *
     * @param petId    ID like GOLDEN_DRAGON - formed from the name
     * @param rarity   COMMON to MYTHIC
     */
    public static Table tableFor(String petId, String rarity) {
        SOURCE.prefetch();
        String key = petId + "|" + rarity;
        Table fertig = cache.get(key);
        if (fertig != null) return fertig;

        JsonElement basis = SOURCE.get("pet_levels");
        if (basis == null || !basis.isJsonArray()) return null;

        List<Integer> steps = toList(basis.getAsJsonArray());
        int offset = offsetFor(rarity, null);
        int maxLevel = DEFAULT_MAX_LEVEL;

        JsonElement custom = SOURCE.get("custom_pet_leveling");
        if (custom != null && custom.isJsonObject()) {
            JsonElement eigen = custom.getAsJsonObject().get(petId);
            if (eigen != null && eigen.isJsonObject()) {
                JsonObject o = eigen.getAsJsonObject();
                if (o.has("rarity_offset")) offset = offsetFor(rarity, o.getAsJsonObject("rarity_offset"));
                if (o.has("max_level")) maxLevel = o.get("max_level").getAsInt();
                if (o.has("pet_levels") && o.get("pet_levels").isJsonArray()) {
                    // The custom table CONTINUES THE BASE, it does not replace it: the
                    // dragons level up to 100 like any pet of their rarity, only
                    // above that do their own costs apply. Whoever replaces it calculates with
                    // a basis of five million instead of two hundred and fourteen - and
                    // turns 332 overflow levels into the 2179 of 10.09.
                    List<Integer> fortsetzung = toList(o.getAsJsonArray("pet_levels"));
                    List<Integer> zusammen = new ArrayList<>(
                            steps.subList(Math.min(offset, steps.size()), steps.size()));
                    zusammen.addAll(fortsetzung);
                    steps = zusammen;
                    offset = 0;   // the offset is already in the slice
                }
            }
        }
        if (steps.isEmpty()) return null;

        Table table = new Table(List.copyOf(steps), Math.max(0, offset), Math.max(1, maxLevel));
        cache.put(key, table);
        return table;
    }

    private static int offsetFor(String rarity, JsonObject eigene) {
        String key = rarity == null ? "" : rarity.toUpperCase(Locale.ROOT);
        if (eigene != null && eigene.has(key)) return eigene.get(key).getAsInt();
        JsonElement offsets = SOURCE.get("pet_rarity_offset");
        if (offsets != null && offsets.isJsonObject() && offsets.getAsJsonObject().has(key)) {
            return offsets.getAsJsonObject().get(key).getAsInt();
        }
        return 0;
    }

    private static List<Integer> toList(JsonArray array) {
        List<Integer> out = new ArrayList<>(array.size());
        for (JsonElement e : array) {
            try {
                out.add(e.getAsInt());
            } catch (RuntimeException ignored) {
                // one broken number does not make the rest of the table unusable
            }
        }
        return out;
    }

    /**
     * "Golden Dragon" becomes GOLDEN_DRAGON - that is what it is called in the tables.
     * The appended "Egg" of the auction names is dropped.
     */
    public static String idFor(String displayName) {
        String name = displayName == null ? "" : displayName.trim();
        name = name.replaceAll("(?i)\\s+Egg$", "");
        return name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
    }
}
