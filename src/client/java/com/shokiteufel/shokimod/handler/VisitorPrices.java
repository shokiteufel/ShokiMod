package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.BazaarIds;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ItemValue.BazaarPrice;

import java.util.List;

/**
 * The prices the visitor features in the Garden calculate with.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code VisitorPriceCalculator}). The rule comes from there: a demanded item costs what you pay for it (the price to
 * buy), and one Copper is worth as much as Green Thumb I divided by 1500. The implementation is own work: Java, the prices come from the lists the mod
 * fetches anyway ({@link ItemValue}); the name of the item is turned into the Bazaar IDs via {@link BazaarIds} (including books and shards), the buy price is the cheapest
 * offer in the Bazaar - if that is missing, the instant sell - then the lowest price from the Auction House. An item without a price is unknown (a number below zero), not zero coins.
 */
public final class VisitorPrices {

    /** The Bazaar lists Green Thumb I under this ID (GREEN_THUMB;1 in SkyHanni) */
    static final String GREEN_THUMB = "ENCHANTMENT_GREEN_THUMB_1";
    /** This many Copper Green Thumb I yields */
    static final double COPPER_PER_GREEN_THUMB = 1500.0;

    private VisitorPrices() {
    }

    /** The buy price of an item by name, or a number below zero if no list knows it */
    public static double buyPrice(String name) {
        return buyPrice(BazaarIds.candidates(name));
    }

    /** The buy price of the first candidate the Bazaar or the Auction House knows */
    static double buyPrice(List<String> candidates) {
        for (String id : candidates) {
            if (id == null || id.isBlank()) continue;
            BazaarPrice bazaar = ItemValue.bazaarPrice(id);
            if (bazaar != null) {
                double price = bazaar.cheapestOffer() > 0 ? bazaar.cheapestOffer() : bazaar.instantSell();
                if (price > 0) return price;
            }
            Double bin = ItemValue.LOWEST_BIN.get(id);
            if (bin != null && bin > 0) return bin;
        }
        return -1.0;
    }

    /** What one Copper is worth in coins, or a number below zero if the price of Green Thumb I is not known */
    public static double copperValue() {
        double price = buyPrice(List.of(GREEN_THUMB));
        return price > 0 ? price / COPPER_PER_GREEN_THUMB : -1.0;
    }
}
