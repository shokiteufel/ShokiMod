package com.shokiteufel.shokimod.util;

import java.util.Locale;
import java.util.Set;

/**
 * The special items of the Safari: Critter Capsule, Gems, Shining Coin and so on.
 *
 * They are in no price list (no Bazaar, no auction, no merchant) and appeared in the profit tracker as rows with "?" - half a dozen of them
 * every Safari round, without contributing anything to the profit. They do not belong in the tracker (user, 11.11.: "all the items with ?
 * are special items for the safari, these should not show up in the tracker").
 *
 * Two ways to recognize them, both only for goods WITHOUT a price - whoever enters a price for a product themselves wants it in the tracker:
 * <ul>
 *   <li>the name is in the list below (from the user's box: eight items) - applies on every island, even if they arrive after the
 *       round (for example from a sack);</li>
 *   <li>the island is the Safari: there every product without a price is a special item, even one that is not in the list yet. This only applies
 *       once the price lists are loaded - before that every product would have "no price", including the essence.</li>
 * </ul>
 * A pet is excluded from both ways: its prices come from other lists, and a drop pet is real loot. Likewise shards and essence:
 * a caught shard (from the Safari line) is the find one is looking for there, even if the Bazaar does not carry it.
 */
public final class SafariSpecials {

    /** Names in lowercase; read off the user's profit tracker (box from 11.11.2026) */
    private static final Set<String> NAMEN = Set.of(
            "critter capsule",
            "masterful critter capsule",
            "icebreaker",
            "lime gem",
            "orange gem",
            "purple gem",
            "shining coin",
            "soothing incense");

    private SafariSpecials() {
    }

    /**
     * Whether a product is a Safari special item and therefore does not belong in the tracker.
     *
     * @param id            the ID of the product
     * @param name          its name as the tracker shows it (may be missing)
     * @param inSafari      whether one is currently on the Safari island
     * @param hatPreis      whether the product has a price (market, merchant or entered manually)
     * @param preiseGeladen whether the price lists are already there
     */
    public static boolean keinFund(String id, String name, boolean inSafari, boolean hatPreis, boolean preiseGeladen) {
        if (id == null || hatPreis || id.indexOf(';') >= 0) return false;
        // Shards and essence are real finds, even without a price: a Safari catch brings shards (user, 11.11.: "they should go into the Profit Tracker"),
        // and the Safari Essence is the currency of the round. Without a price they are shown with "?" in the box, but they are shown
        if (id.contains("SHARD") || id.startsWith("ESSENCE_")) return false;
        if (name != null && NAMEN.contains(name.trim().toLowerCase(Locale.ROOT))) return true;
        return inSafari && preiseGeladen;
    }
}
