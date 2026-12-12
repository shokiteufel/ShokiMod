package com.shokiteufel.shokimod.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The tables that Estimated Item Value calculates with: reforges, star costs, gemstone slot costs and the rules for books.
 *
 * Origin: the tables of NotEnoughUpdates (reforge stones, essence costs, gemstone slots; NEU-REPO) and SkyHanni (Items.json, Enchants.json,
 * SkyHanni-Repo). They are facts about the game; like the item names they are fetched from the network ({@link RemoteMap}: only when someone asks, the
 * latest state on disk) and not written into the mod, so that a new game update does not make them outdated.
 */
public final class EivData {

    private static final String NEU = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/";
    private static final String SKYHANNI = "https://raw.githubusercontent.com/hannibal002/SkyHanni-Repo/main/constants/";
    private static final long DAY = 24L * 60 * 60 * 1000;

    /** A reforge stone: the name of the reforge, its ID in the item, the stone and what applying it costs per rarity */
    public record Reforge(String name, String modifier, String stone, Map<String, Long> costs) {
    }

    /** What one tier (or several together) cost in essence, coins and items */
    public record Upgrade(String essenceType, int essence, long coins, Map<String, Integer> items) {

        public Upgrade plus(Upgrade other) {
            Map<String, Integer> sum = new LinkedHashMap<>(items);
            other.items.forEach((id, amount) -> sum.merge(id, amount, Integer::sum));
            return new Upgrade(essenceType, essence + other.essence, coins + other.coins, sum);
        }
    }

    /** An enchantment ultimate: from this level on an item is added */
    public record Endcap(int requiredLevel, String item) {
    }

    /** An enchantment that an item has by itself (not counted) */
    public record AlwaysActive(int level, Set<String> items) {
    }

    /** The rules for the value of enchantments and other numbers from SkyHanni's Items.json */
    public record ValueData(Map<String, AlwaysActive> alwaysActive, Set<String> onlyTierOne, Set<String> onlyTierFive,
                            Map<String, List<Endcap>> endcaps, Map<String, Integer> bookBundleAmount,
                            Map<String, Map<String, Integer>> crimsonPrestige, Set<String> legacyGemSlots) {
    }

    public static final RemoteMap<Reforge> REFORGES = new RemoteMap<>(
            "reforge stones", NEU + "reforgestones.json", "eiv-reforgestones.json", DAY, EivData::parseReforges);
    public static final RemoteMap<Map<Integer, Upgrade>> ESSENCE = new RemoteMap<>(
            "essence costs", NEU + "essencecosts.json", "eiv-essencecosts.json", DAY, EivData::parseEssence);
    public static final RemoteMap<Map<String, List<String>>> GEM_SLOTS = new RemoteMap<>(
            "gemstone slots", NEU + "gemstonecosts.json", "eiv-gemstonecosts.json", DAY, EivData::parseGemSlots);
    public static final RemoteMap<ValueData> VALUES = new RemoteMap<>(
            "item value rules", SKYHANNI + "Items.json", "eiv-items.json", DAY, EivData::parseValues);
    public static final RemoteMap<Boolean> STACKING = new RemoteMap<>(
            "stacking enchants", SKYHANNI + "Enchants.json", "eiv-enchants.json", DAY, EivData::parseStacking);

    private EivData() {
    }

    /** Trigger everything that is needed (fetches in the background; does nothing as long as the data is fresh) */
    public static void prefetch() {
        REFORGES.prefetch();
        ESSENCE.prefetch();
        GEM_SLOTS.prefetch();
        VALUES.prefetch();
        STACKING.prefetch();
    }

    /** One line per table for the diagnostic report */
    public static String status() {
        return REFORGES.status() + "\n" + ESSENCE.status() + "\n" + GEM_SLOTS.status() + "\n" + VALUES.status() + "\n" + STACKING.status();
    }

    // ------------------------------------------------------------------ Reading (pure, for the tests)

    private static String text(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    private static long number(JsonObject o, String key) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonPrimitive()) return 0L;
        try {
            return e.getAsLong();
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    /** The ID of the reforge in the item: the field "nbtModifier" or the name in lowercase, without special characters, spaces and dashes as underscores */
    static String modifierOf(String reforgeName, String rawModifier) {
        if (rawModifier != null && !rawModifier.isBlank()) return rawModifier;
        String s = reforgeName == null ? "" : reforgeName.toLowerCase(Locale.ROOT);
        s = s.replaceAll("[^a-z0-9\\s_-]", "");
        return s.replaceAll("[\\s-]", "_");
    }

    /** reforgestones.json: reforge ID -> reforge. Entries without a stone do not count */
    static Map<String, Reforge> parseReforges(JsonObject root) {
        Map<String, Reforge> out = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject o = entry.getValue().getAsJsonObject();
            String stone = text(o, "internalName");
            String name = text(o, "reforgeName");
            if (stone == null || stone.isBlank() || name == null) continue;
            Map<String, Long> costs = new HashMap<>();
            if (o.has("reforgeCosts") && o.get("reforgeCosts").isJsonObject()) {
                for (Map.Entry<String, JsonElement> cost : o.getAsJsonObject("reforgeCosts").entrySet()) {
                    if (cost.getValue().isJsonPrimitive()) costs.put(cost.getKey().toUpperCase(Locale.ROOT), cost.getValue().getAsLong());
                }
            }
            String modifier = modifierOf(name, text(o, "nbtModifier"));
            out.put(modifier, new Reforge(name, modifier, stone, costs));
        }
        return out;
    }

    /**
     * essencecosts.json: item ID -> star -> cost of this one star. "type" is the essence, "1" to "15" the amount per star, and under
     * "items" there are further ingredients per star as "KENNUNG:Anzahl" (SKYBLOCK_COIN are coins).
     */
    static Map<String, Map<Integer, Upgrade>> parseEssence(JsonObject root) {
        Map<String, Map<Integer, Upgrade>> out = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject o = entry.getValue().getAsJsonObject();
            String type = text(o, "type");
            if (type == null) continue;
            Map<Integer, Upgrade> tiers = new TreeMap<>();
            for (int star = 1; star <= 15; star++) {
                JsonElement amount = o.get(Integer.toString(star));
                if (amount == null || !amount.isJsonPrimitive()) continue;
                long coins = 0L;
                Map<String, Integer> items = new LinkedHashMap<>();
                if (o.has("items") && o.get("items").isJsonObject()) {
                    JsonElement extra = o.getAsJsonObject("items").get(Integer.toString(star));
                    if (extra != null && extra.isJsonArray()) {
                        for (JsonElement raw : (JsonArray) extra) {
                            String[] parts = raw.getAsString().split(":");
                            if (parts.length != 2) continue;
                            try {
                                long count = Long.parseLong(parts[1]);
                                if (parts[0].equals("SKYBLOCK_COIN")) coins += count;
                                else items.merge(parts[0], (int) count, Integer::sum);
                            } catch (NumberFormatException e) {
                                // a broken line does not count
                            }
                        }
                    }
                }
                tiers.put(star, new Upgrade(type, amount.getAsInt(), coins, items));
            }
            if (!tiers.isEmpty()) out.put(entry.getKey(), tiers);
        }
        return out;
    }

    /** gemstonecosts.json: ID -> slot ("SAPPHIRE_1") -> ingredients "KENNUNG:Anzahl" */
    static Map<String, Map<String, List<String>>> parseGemSlots(JsonObject root) {
        Map<String, Map<String, List<String>>> out = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            Map<String, List<String>> slots = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> slot : entry.getValue().getAsJsonObject().entrySet()) {
                if (!slot.getValue().isJsonArray()) continue;
                List<String> ingredients = new ArrayList<>();
                for (JsonElement raw : slot.getValue().getAsJsonArray()) ingredients.add(raw.getAsString());
                slots.put(slot.getKey(), ingredients);
            }
            out.put(entry.getKey(), slots);
        }
        return out;
    }

    private static Set<String> stringSet(JsonObject o, String key) {
        Set<String> out = new HashSet<>();
        if (o.has(key) && o.get(key).isJsonArray()) {
            for (JsonElement e : o.getAsJsonArray(key)) out.add(e.getAsString());
        }
        return out;
    }

    /** Items.json (only what is needed), under the key "data" */
    static Map<String, ValueData> parseValues(JsonObject root) {
        if (!root.has("value_calculation_data") || !root.get("value_calculation_data").isJsonObject()) return Map.of();
        JsonObject calc = root.getAsJsonObject("value_calculation_data");

        Map<String, AlwaysActive> alwaysActive = new HashMap<>();
        if (calc.has("always_active_enchants") && calc.get("always_active_enchants").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : calc.getAsJsonObject("always_active_enchants").entrySet()) {
                if (!e.getValue().isJsonObject()) continue;
                JsonObject o = e.getValue().getAsJsonObject();
                alwaysActive.put(e.getKey(), new AlwaysActive((int) number(o, "level"), stringSet(o, "items")));
            }
        }
        Map<String, List<Endcap>> endcaps = new HashMap<>();
        if (calc.has("endcap_enchants_new") && calc.get("endcap_enchants_new").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : calc.getAsJsonObject("endcap_enchants_new").entrySet()) {
                if (!e.getValue().isJsonArray()) continue;
                List<Endcap> list = new ArrayList<>();
                for (JsonElement raw : e.getValue().getAsJsonArray()) {
                    if (!raw.isJsonObject()) continue;
                    JsonObject o = raw.getAsJsonObject();
                    String item = text(o, "endcap_item");
                    if (item != null) list.add(new Endcap((int) number(o, "required_level"), item));
                }
                if (!list.isEmpty()) endcaps.put(e.getKey(), list);
            }
        }
        Map<String, Integer> bundles = new HashMap<>();
        if (root.has("book_bundle_amount") && root.get("book_bundle_amount").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("book_bundle_amount").entrySet()) {
                if (e.getValue().isJsonPrimitive()) bundles.put(e.getKey(), e.getValue().getAsInt());
            }
        }
        Map<String, Map<String, Integer>> prestige = new HashMap<>();
        if (root.has("crimson_prestige_costs") && root.get("crimson_prestige_costs").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("crimson_prestige_costs").entrySet()) {
                if (!e.getValue().isJsonObject()) continue;
                Map<String, Integer> costs = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> c : e.getValue().getAsJsonObject().entrySet()) {
                    if (c.getValue().isJsonPrimitive()) costs.put(c.getKey(), c.getValue().getAsInt());
                }
                prestige.put(e.getKey(), costs);
            }
        }
        ValueData data = new ValueData(alwaysActive, stringSet(calc, "only_tier_one_prices"), stringSet(calc, "only_tier_five_prices"),
                endcaps, bundles, prestige, stringSet(root, "has_legacy_gemstone_slots"));
        return Map.of("data", data);
    }

    /** Enchants.json: the enchantments under "STACKING" - for them only the first level counts */
    static Map<String, Boolean> parseStacking(JsonObject root) {
        Map<String, Boolean> out = new HashMap<>();
        if (root.has("STACKING") && root.get("STACKING").isJsonObject()) {
            for (String key : root.getAsJsonObject("STACKING").keySet()) out.put(key, Boolean.TRUE);
        }
        return out;
    }
}
