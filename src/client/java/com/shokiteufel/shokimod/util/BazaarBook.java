package com.shokiteufel.shokimod.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The open buy orders of a product (Hypixel's {@code sell_summary}, highest price first, at most 30 rows) and what instant selling against them brings for a given amount.
 *
 * <p>Up to 2.13.16, {@code quick_status.sellPrice} stood there as the instant sell price. That is not a price you actually get, but an average over a fixed share of the total demanded
 * amount: if a large cheap order lies below a few expensive ones, it drags the average far down. For the Packmaster Shard it was 235,381, while the top orders stood at
 * 4,330,852 (user report Dec 8: "it doesn't pick up the price correctly"). Selling goes from top to bottom through the orders - that is exactly how it is calculated here. The top price
 * alone would be the other extreme: whoever has a thousand items only gets it for the first ones.
 */
public final class BazaarBook {

    private final double[] prices;
    private final long[] amounts;
    /** Price for the items that go beyond the delivered rows */
    private final double beyond;

    private BazaarBook(double[] prices, long[] amounts, double beyond) {
        this.prices = prices;
        this.amounts = amounts;
        this.beyond = beyond;
    }

    /**
     * Pure: the book from the rows, highest price first; rows without price or amount are dropped. Null if none remains. Whatever goes beyond the rows counts at the price of the last
     * row, but at most at the average of the API ({@code average}, 0 if unknown): below it there are only even cheaper orders.
     */
    static BazaarBook of(double[] linePrices, long[] lineAmounts, double average) {
        int count = Math.min(linePrices.length, lineAmounts.length);
        double[] prices = new double[count];
        long[] amounts = new long[count];
        int kept = 0;
        for (int i = 0; i < count; i++) {
            if (!(linePrices[i] > 0) || lineAmounts[i] <= 0) continue;
            prices[kept] = linePrices[i];
            amounts[kept] = lineAmounts[i];
            kept++;
        }
        if (kept == 0) return null;
        double last = prices[kept - 1];
        return new BazaarBook(java.util.Arrays.copyOf(prices, kept), java.util.Arrays.copyOf(amounts, kept), average > 0 ? Math.min(last, average) : last);
    }

    /** The buy orders of an entry in the Bazaar response, or null without orders */
    static BazaarBook read(JsonObject product, double average) {
        JsonElement summary = product.get("sell_summary");
        if (summary == null || !summary.isJsonArray()) return null;
        JsonArray lines = summary.getAsJsonArray();
        double[] prices = new double[lines.size()];
        long[] amounts = new long[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            if (!lines.get(i).isJsonObject()) continue;
            JsonObject line = lines.get(i).getAsJsonObject();
            JsonElement price = line.get("pricePerUnit");
            JsonElement amount = line.get("amount");
            if (price == null || amount == null) continue;
            prices[i] = price.getAsDouble();
            amounts[i] = amount.getAsLong();
        }
        return of(prices, amounts, average);
    }

    /** The highest buy order */
    public double top() {
        return prices[0];
    }

    /** What one item brings on average if you instantly sell {@code amount} items; for at most one item, the highest order */
    public double perUnit(long amount) {
        if (amount <= 1) return prices[0];
        long left = amount;
        double sum = 0;
        for (int i = 0; i < prices.length && left > 0; i++) {
            long take = Math.min(left, amounts[i]);
            sum += take * prices[i];
            left -= take;
        }
        sum += left * beyond;
        return sum / amount;
    }
}
