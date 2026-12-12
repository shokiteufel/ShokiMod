package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.ItemValue.BazaarPrice;

import java.util.List;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * The prices for NPC Shop Values ({@link ShopValue}): Bazaar, otherwise the lowest BIN - never the price at the NPC, an item that only an NPC buys has no value here.
 *
 * Bazaar: depending on the choice the instant sell (what you get now) or the sell order; if the chosen side is missing, the other one applies. The lists are fetched by {@link ItemValue}
 * anyway, here they are only read.
 */
public final class ShopPrices implements ShopValue.Prices {

    private final boolean sellOffer;
    private final boolean includeAuction;

    /** With the auction prices as fallback (as before): NPC Shop Values and the other users */
    public ShopPrices(boolean sellOffer) {
        this(sellOffer, true);
    }

    public ShopPrices(boolean sellOffer, boolean includeAuction) {
        this.sellOffer = sellOffer;
        this.includeAuction = includeAuction;
    }

    /**
     * The prices for Sack value and Sack overview: the fallback to the auction's lowest BIN only applies when "Auction House prices" is on (off by default). Report from the user (Dec 4,
     * screenshot of the Bait Sack: "50,990x Whale Bait 12b - why? looks wrong"): Whale Bait has no Bazaar rate, and the lowest BIN (235,000 each, a single auction; the raw craft price
     * is around 6,000) turned it into 12 billion.
     */
    public static ShopPrices forSacks(boolean sellOffer) {
        return new ShopPrices(sellOffer, com.shokiteufel.shokimod.data.ModConfig.INSTANCE.inventory.sacks.sackValue.auctionPrices);
    }

    /**
     * Pure: the price from Bazaar and auction: the Bazaar first (the chosen side, if missing, the other), without a Bazaar price the lowest BIN - only if {@code includeAuction} allows it.
     * -1 if nothing applies.
     */
    static double pick(boolean sellOffer, boolean includeAuction, BazaarPrice bazaar, Double bin) {
        return pick(sellOffer, includeAuction, bazaar, bin, 1);
    }

    /** Like {@link #pick(boolean, boolean, BazaarPrice, Double)}; the instant sell counts per item as the average over {@code amount} items */
    static double pick(boolean sellOffer, boolean includeAuction, BazaarPrice bazaar, Double bin, long amount) {
        if (bazaar != null) {
            double chosen = sellOffer ? bazaar.sellOrder() : bazaar.instantSellFor(amount);
            double other = sellOffer ? bazaar.instantSellFor(amount) : bazaar.sellOrder();
            double price = chosen > 0 ? chosen : other;
            if (price > 0) return price;
        }
        if (includeAuction && bin != null && bin > 0) return bin;
        return -1;
    }

    @Override
    public double valueOfItem(List<String> candidates) {
        return valueOfStack(candidates, 1);
    }

    @Override
    public double valueOfStack(List<String> candidates, long amount) {
        ItemValue.SellMode mode = sellOffer ? ItemValue.SellMode.SELL_ORDER : ItemValue.SellMode.INSTANT_SELL;
        // Rough and Flawed gemstones: from the Fine price, as in the Profit Tracker (since 2.9.14). Their own rate is too thinly traded - a Rough Sapphire stood at 19.7 coins
        // for instant buy, although 4.4 follows from the Fine price -, and Hypixel's "Sell Sacks Now" counts the gemstones as Fine
        return priceAcross(candidates, includeAuction, sellOffer, ItemValue::bazaarPrice, ItemValue.LOWEST_BIN::get, id -> ItemValue.gemFromFine(id, mode, amount), amount);
    }

    /**
     * Pure: the price across all identifiers of an item. First the Bazaar and the gemstones from the Fine price count, across ALL identifiers; only if none has a Bazaar price
     * comes - if allowed - the lowest BIN, again in the order of the identifiers. Up to 2.10.10 the BIN of the first identifier came before the Bazaar of the second: in the Bait Sack the item
     * "Whale Bait" carries the identifier COMMON_HOOK (one auction at 235,000, no Bazaar), while the identifier from the name, WHALE_BAIT, would have brought 8,888 to 9,495 in the Bazaar - the search stopped at the
     * auction, and 50,990 baits became 12 billion (report from the user on Dec 4, who suspected the wrong item as the cause).
     */
    static double priceAcross(List<String> candidates, boolean includeAuction, boolean sellOffer, Function<String, BazaarPrice> bazaarOf, Function<String, Double> binOf,
                              ToDoubleFunction<String> gemOf) {
        return priceAcross(candidates, includeAuction, sellOffer, bazaarOf, binOf, gemOf, 1);
    }

    /** As above, per item as the average over {@code amount} items */
    static double priceAcross(List<String> candidates, boolean includeAuction, boolean sellOffer, Function<String, BazaarPrice> bazaarOf, Function<String, Double> binOf,
                              ToDoubleFunction<String> gemOf, long amount) {
        if (candidates == null) return -1;
        for (String id : candidates) {
            if (id == null || id.isBlank()) continue;
            double gem = gemOf.applyAsDouble(id);
            if (gem > 0) return gem;
            double price = pick(sellOffer, false, bazaarOf.apply(id), null, amount);
            if (price > 0) return price;
        }
        if (includeAuction) {
            for (String id : candidates) {
                if (id == null || id.isBlank()) continue;
                double price = pick(sellOffer, true, null, binOf.apply(id));
                if (price > 0) return price;
            }
        }
        return -1;
    }

    @Override
    public double valueOfName(String name) {
        return valueOfItem(BazaarIds.candidates(name));
    }
}
