package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.ItemValue.BazaarPrice;

import java.util.List;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * Die Preise für NPC Shop Values ({@link ShopValue}): Basar, sonst die niedrigste BIN - nie der Preis beim NPC, ein Stück, das nur ein NPC abnimmt, hat hier keinen Wert.
 *
 * Basar: je nach Wahl der Sofortverkauf (was man jetzt bekommt) oder die Verkaufsorder; fehlt die gewählte Seite, gilt die andere. Die Listen holt {@link ItemValue}
 * ohnehin, hier wird nur gelesen.
 */
public final class ShopPrices implements ShopValue.Prices {

    private final boolean sellOffer;
    private final boolean includeAuction;

    /** Mit den Preisen der Auktion als Rückfall (wie bisher): NPC Shop Values und die anderen Nutzer */
    public ShopPrices(boolean sellOffer) {
        this(sellOffer, true);
    }

    public ShopPrices(boolean sellOffer, boolean includeAuction) {
        this.sellOffer = sellOffer;
        this.includeAuction = includeAuction;
    }

    /**
     * Die Preise für Sack value und Sack overview: Der Rückfall auf die niedrigste BIN der Auktion gilt nur, wenn "Auction House prices" an ist (von Haus aus aus). Meldung des Users (4.12.,
     * Bild des Bait Sack: "50,990x Whale Bait 12b - warum? sieht falsch aus"): Whale Bait hat keinen Basarkurs, und die niedrigste BIN (235.000 je Stück, eine einzelne Auktion; der Rohcraftpreis
     * liegt bei etwa 6.000) machte 12 Milliarden daraus.
     */
    public static ShopPrices forSacks(boolean sellOffer) {
        return new ShopPrices(sellOffer, com.shokiteufel.shokimod.data.ModConfig.INSTANCE.inventory.sacks.sackValue.auctionPrices);
    }

    /**
     * Rein: Der Preis aus Basar und Auktion: der Basar zuerst (die gewählte Seite, fehlt sie, die andere), ohne Basarpreis die niedrigste BIN - nur wenn {@code includeAuction} es erlaubt.
     * -1, wenn nichts gilt.
     */
    static double pick(boolean sellOffer, boolean includeAuction, BazaarPrice bazaar, Double bin) {
        return pick(sellOffer, includeAuction, bazaar, bin, 1);
    }

    /** Wie {@link #pick(boolean, boolean, BazaarPrice, Double)}; der Sofortverkauf zählt je Stück im Mittel für {@code amount} Stück */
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
        // Rough und Flawed Edelsteine: aus dem Fine-Preis, wie im Profit Tracker (seit 2.9.14). Ihr eigener Kurs ist zu dünn gehandelt - ein Rough Sapphire stand mit 19,7 Coins
        // im Sofortkauf, obwohl aus dem Fine-Preis 4,4 folgen -, und Hypixels "Sell Sacks Now" rechnet die Edelsteine als Fine
        return priceAcross(candidates, includeAuction, sellOffer, ItemValue::bazaarPrice, ItemValue.LOWEST_BIN::get, id -> ItemValue.gemFromFine(id, mode, amount), amount);
    }

    /**
     * Rein: Der Preis über alle Kennungen eines Gegenstands. Erst zählen der Basar und die Edelsteine aus dem Fine-Preis, und zwar über ALLE Kennungen; erst wenn keine einen Basarpreis hat,
     * kommt - falls erlaubt - die niedrigste BIN, wieder in der Reihenfolge der Kennungen. Bis 2.10.10 stand die BIN der ersten Kennung vor dem Basar der zweiten: Im Bait Sack trägt das Item
     * "Whale Bait" die Kennung COMMON_HOOK (eine Auktion zu 235.000, kein Basar), die Kennung aus dem Namen, WHALE_BAIT, hätte im Basar 8.888 bis 9.495 gebracht - die Suche hörte bei der
     * Auktion auf, und 50.990 Köder wurden zu 12 Milliarden (Meldung des Users 4.12., der den falschen Gegenstand als Ursache vermutete).
     */
    static double priceAcross(List<String> candidates, boolean includeAuction, boolean sellOffer, Function<String, BazaarPrice> bazaarOf, Function<String, Double> binOf,
                              ToDoubleFunction<String> gemOf) {
        return priceAcross(candidates, includeAuction, sellOffer, bazaarOf, binOf, gemOf, 1);
    }

    /** Wie oben, je Stück im Mittel für {@code amount} Stück */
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
