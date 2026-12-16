package com.shokiteufel.shokimod.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * From the display name to the ID, according to Hypixel's own list.
 *
 * The chat says "Ghostly Boots", the price lists only know GHOST_BOOTS. This cannot
 * be guessed from the name - hence the official item list, which nine
 * mods of this profile fetch anyway. It rarely changes and is fetched once a
 * day.
 *
 * Some names appear in it several times, for instance "Adaptive Boots" as a regular and
 * as a STARRED version. Then all IDs are returned; whoever looks for the price
 * takes the first one that a list knows.
 */
public final class ItemNames {

    private static final Pattern COLOUR_CODE = Pattern.compile("§.");

    /** What else the list knows per ID - for the image of an item */
    public record Info(String material, String skin, String color, String itemModel) {
    }

    private static final Map<String, Info> byId = new ConcurrentHashMap<>();
    /** What an NPC pays for one piece. Is in the same list and costs no second request */
    private static final Map<String, Double> npcSell = new ConcurrentHashMap<>();
    /** The way back: ID to the name, the way the game writes it */
    private static final Map<String, String> nameById = new ConcurrentHashMap<>();
    /** The rarity of an ID: COMMON, UNCOMMON, RARE, EPIC, LEGENDARY, MYTHIC, ... */
    private static final Map<String, String> tierById = new ConcurrentHashMap<>();
    /** The IDs nobody can put into the Auction House: soulbound ones and those Hypixel blocks there */
    private static final java.util.Set<String> notAuctionable = ConcurrentHashMap.newKeySet();

    /** Material, skin, color and model reference of an ID, or null if the list does not know it */
    public static Info info(String itemId) {
        if (itemId == null) return null;
        FEED.prefetch();
        return byId.get(itemId);
    }

    public static final RemoteMap<List<String>> FEED = new RemoteMap<>(
            "item names",
            "https://api.hypixel.net/v2/resources/skyblock/items",
            "item-names.json",
            24 * 60 * 60 * 1000L,
            ItemNames::parse);

    private ItemNames() {
    }

    /**
     * The name for a box: short enough for one line.
     *
     * From the list, otherwise from the ID - and without the "Gemstone" at the end: in a
     * line that already says "Fine Peridot", it adds nothing and only pushes
     * the number next to it out of the picture.
     */
    public static String shortName(String itemId) {
        String name = displayName(itemId);
        if (name == null || name.isBlank()) return SkyBlockItems.readableName(itemId);
        return name.endsWith(" Gemstone")
                ? name.substring(0, name.length() - " Gemstone".length())
                : name;
    }

    /** All IDs the list knows - for suggestions. Unmodifiable */
    public static java.util.Set<String> allIds() {
        FEED.prefetch();
        return java.util.Collections.unmodifiableSet(byId.keySet());
    }

    /** Can this item be put into the Auction House? Only false if the list says it is soulbound or blocked there */
    public static boolean auctionable(String itemId) {
        return itemId != null && !notAuctionable.contains(itemId);
    }

    /** Pure: the same for an entry of Hypixel's list ("soulbound": "SOLO" or "COOP", "can_auction": false) */
    static boolean auctionable(JsonObject item) {
        return text(item, "soulbound") == null && !"false".equals(text(item, "can_auction"));
    }

    /** All IDs for a display name. Empty if the list does not know it */
    public static List<String> idsFor(String displayName) {
        List<String> ids = FEED.get(normalize(displayName));
        return ids == null ? List.of() : ids;
    }

    public static void prefetch() {
        FEED.prefetch();
    }

    /**
     * What the NPC merchant pays per piece, or -1 if the list says nothing about it.
     *
     * For everything the Bazaar does not trade and nobody in the Auction House is
     * interested in, this is the only price there is at all - Enchanted
     * Pumpkin, for instance.
     */
    /** The display name for an ID, or null if the list does not know it */
    public static String displayName(String itemId) {
        if (itemId == null) return null;
        FEED.prefetch();
        String name = nameById.get(itemId);
        if (name != null) return name;
        // Pets and books carry their level after a semicolon; the list only knows the stem
        int semicolon = itemId.indexOf(';');
        return semicolon > 0 ? nameById.get(itemId.substring(0, semicolon)) : null;
    }

    /**
     * The rarity of an ID, or null.
     *
     * Is in the same list as name and NPC price. For 4,782 of the 5,655 items it is
     * set; whatever has none is ordinary Minecraft stuff and thus COMMON.
     */
    public static String tier(String itemId) {
        if (itemId == null) return null;
        FEED.prefetch();
        String tier = tierById.get(itemId);
        if (tier != null) return tier;
        int semicolon = itemId.indexOf(';');
        return semicolon > 0 ? tierById.get(itemId.substring(0, semicolon)) : null;
    }

    public static double npcSellPrice(String itemId) {
        if (itemId == null) return -1;
        FEED.prefetch();
        Double price = npcSell.get(itemId);
        return price == null ? -1 : price;
    }

    /** Without color codes, without upper/lower case, without margins - this way two spellings become one */
    static String normalize(String displayName) {
        if (displayName == null) return "";
        String name = COLOUR_CODE.matcher(displayName).replaceAll("").trim();
        // What stands before the name does not belong to it. Hypixel puts a symbol in front of
        // gemstones - "⛚ Flawed Citrine Gemstone" - and the item list has
        // the bare name. Without this, the craft message did not find its goods and
        // everything built ended up in the box as a find
        name = SYMBOL_PREFIX.matcher(name).replaceAll("");
        return name.trim().toLowerCase(Locale.ROOT);
    }

    /** Everything before the first letter or the first digit */
    private static final Pattern SYMBOL_PREFIX = Pattern.compile("^[^\\p{L}\\p{N}]+");

    private static String text(JsonObject item, String key) {
        JsonElement value = item.get(key);
        return value == null || !value.isJsonPrimitive() ? null : value.getAsString();
    }

    /** Hypixel stores the head texture as an object with "value", occasionally directly as text */
    private static String skinOf(JsonObject item) {
        JsonElement skin = item.get("skin");
        if (skin == null) return null;
        if (skin.isJsonPrimitive()) return skin.getAsString();
        if (skin.isJsonObject() && skin.getAsJsonObject().has("value")) {
            return skin.getAsJsonObject().get("value").getAsString();
        }
        return null;
    }

    private static Map<String, List<String>> parse(JsonObject root) {
        Map<String, List<String>> out = new HashMap<>();
        if (!root.has("items") || !root.get("items").isJsonArray()) return out;

        JsonArray items = root.getAsJsonArray("items");
        for (JsonElement element : items) {
            if (!element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject();
            if (!item.has("id") || !item.has("name")) continue;

            String id = item.get("id").getAsString();
            String raw = item.get("name").getAsString();
            String name = normalize(raw);
            if (id.isBlank() || name.isBlank()) continue;
            nameById.put(id, COLOUR_CODE.matcher(raw).replaceAll("").trim());

            // Before byId: whoever sees the ID there already has to know this too
            if (auctionable(item)) notAuctionable.remove(id);
            else notAuctionable.add(id);

            out.computeIfAbsent(name, key -> new ArrayList<>(1)).add(id);
            byId.put(id, new Info(text(item, "material"), skinOf(item), text(item, "color"),
                    text(item, "item_model")));

            String tier = text(item, "tier");
            if (tier != null && !tier.isBlank()) tierById.put(id, tier);

            JsonElement npc = item.get("npc_sell_price");
            if (npc != null && npc.isJsonPrimitive()) {
                double coins = npc.getAsDouble();
                if (coins > 0) npcSell.put(id, coins);
            }
        }
        return out;
    }
}
