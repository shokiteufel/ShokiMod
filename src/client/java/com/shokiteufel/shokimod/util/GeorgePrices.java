package com.shokiteufel.shokimod.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What George pays for a pet.
 *
 * George stands in the Hub and buys pets at fixed prices - a Baby Yeti brings in a
 * million there, no matter what is currently in the Auction House. So this is not a market price but
 * a floor: a pet is never worth less than that, because you can always hand it in to him.
 *
 * The list comes from the NEU repo, which maintains it from the wiki - 309 entries, per pet
 * and rarity ({@code BABY_YETI;0} is common, {@code ;4} legendary, {@code ;5}
 * mythic). It is fetched at runtime and then stored in the config folder: that way
 * new pets are added by themselves, and no third-party data is shipped.
 */
public final class GeorgePrices {

    public static final RemoteMap<Double> FEED = new RemoteMap<>(
            "George prices",
            "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/george.json",
            "george-prices.json",
            24 * 60 * 60 * 1000L,
            GeorgePrices::parse);

    private GeorgePrices() {
    }

    /**
     * What George pays, or -1.
     *
     * Minus one means "not a pet he buys" - that is something different from zero coins.
     */
    public static double of(String itemId) {
        if (itemId == null || itemId.indexOf(';') < 0) return -1;
        Double preis = FEED.get(itemId);
        return preis == null || preis <= 0 ? -1 : preis;
    }

    public static boolean ready() {
        return FEED.ready();
    }

    private static Map<String, Double> parse(JsonObject root) {
        Map<String, Double> out = new LinkedHashMap<>();
        JsonObject prices = root.getAsJsonObject("prices");
        if (prices == null) return out;

        for (Map.Entry<String, JsonElement> entry : prices.entrySet()) {
            if (!entry.getValue().isJsonPrimitive()) continue;
            try {
                double preis = entry.getValue().getAsDouble();
                if (preis > 0) out.put(entry.getKey(), preis);
            } catch (NumberFormatException e) {
                // What is not a number is not a price
            }
        }
        return out;
    }
}
