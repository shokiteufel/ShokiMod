package com.shokiteufel.shokimod.util;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Inventory > Bazaar > Custom icons: the rules for which button in the Bazaar screen gets a different picture - pure, without Minecraft types.
 *
 * <p>User request (Dec 5, two pictures: a product page "Shards -> Abyssal Miner Shard" and the category "Bazaar -> Farming"): the two buttons to the right of the product - on the left
 * "Create Buy Order" (a filled map), on the right "Create Sell Offer" (an empty map) - should be a slip of paper with "Buy" and a slip of paper with "Sell", "so that you can tell them apart better",
 * on every product; and the map in the bottom row to the left of the torch should get a more fitting picture for "history".
 *
 * <p>The names "Create Buy Order" and "Create Sell Offer" appear this way in Skyblocker ({@code BazaarOrderTracker}). What the map next to the torch is called is not documented (not
 * seen in the game): it is recognized by its name if it contains "History", otherwise by its position - a map that has a torch after it in the same row.
 */
public final class BazaarIconRules {

    /** Which picture a slot gets */
    public enum Kind {
        /** Nothing changes */
        NONE,
        /** Create Buy Order: a slip of paper with "Buy" */
        BUY,
        /** Create Sell Offer: a slip of paper with "Sell" */
        SELL,
        /** The map next to the torch: a picture for the history */
        HISTORY
    }

    /** An occupied slot of the screen, the way the search needs it: number, is it a map?, is it a torch?, name (with color codes) */
    public record Info(int index, boolean map, boolean torch, String name) {
    }

    static final String BUY_NAME = "Create Buy Order";
    static final String SELL_NAME = "Create Sell Offer";
    private static final int COLUMNS = 9;

    private BazaarIconRules() {
    }

    /** A name without color codes and without margin */
    static String clean(String name) {
        return name == null ? "" : TextCodes.strip(name).trim();
    }

    /**
     * Is this a Bazaar screen? All its pages carry " ➜ " in the title (the category "Bazaar -> Farming", the product page "Shards -> Abyssal Miner Shard"); the main page
     * is called "Bazaar". The order list ("Your Bazaar Orders") contains the word too.
     */
    public static boolean isBazaarTitle(String title) {
        String clean = clean(title);
        return clean.contains(" ➜ ") || clean.contains("Bazaar");
    }

    /** What the name alone says: "Create Buy Order" is BUY, "Create Sell Offer" SELL, a name with "History" HISTORY; otherwise NONE */
    public static Kind kindOfName(String name) {
        String clean = clean(name);
        if (clean.equalsIgnoreCase(BUY_NAME)) return Kind.BUY;
        if (clean.equalsIgnoreCase(SELL_NAME)) return Kind.SELL;
        if (clean.toLowerCase(Locale.ROOT).contains("history")) return Kind.HISTORY;
        return Kind.NONE;
    }

    /**
     * Which slot gets which picture? The name comes first; if it has nothing to say, a map that has a torch after it in the same row counts as history (the map to the left of the
     * torch in the bottom row). A map at the end of a row has no more slot to its right.
     *
     * @param slots the occupied slots of the screen (without the player's inventory)
     * @return slot number -> picture; only slots that get a different picture
     */
    public static Map<Integer, Kind> kinds(List<Info> slots) {
        Map<Integer, Kind> out = new HashMap<>();
        if (slots == null) return out;
        Set<Integer> torches = new HashSet<>();
        for (Info slot : slots) if (slot != null && slot.torch()) torches.add(slot.index());
        for (Info slot : slots) {
            if (slot == null) continue;
            Kind byName = kindOfName(slot.name());
            if (byName != Kind.NONE) {
                out.put(slot.index(), byName);
            } else if (slot.map() && (slot.index() + 1) % COLUMNS != 0 && torches.contains(slot.index() + 1)) {
                out.put(slot.index(), Kind.HISTORY);
            }
        }
        return out;
    }
}
