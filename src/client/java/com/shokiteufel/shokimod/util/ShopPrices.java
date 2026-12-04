package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.ItemValue.BazaarPrice;

import java.util.List;

/**
 * Die Preise fuer NPC Shop Values ({@link ShopValue}): Basar, sonst die niedrigste BIN - nie der Preis beim NPC, ein Stueck, das nur ein NPC abnimmt, hat hier keinen Wert.
 *
 * Basar: je nach Wahl der Sofortverkauf (was man jetzt bekommt) oder die Verkaufsorder; fehlt die gewaehlte Seite, gilt die andere. Die Listen holt {@link ItemValue}
 * ohnehin, hier wird nur gelesen.
 */
public final class ShopPrices implements ShopValue.Prices {

    private final boolean sellOffer;
    private final boolean includeAuction;

    /** Mit den Preisen der Auktion als Rueckfall (wie bisher): NPC Shop Values und die anderen Nutzer */
    public ShopPrices(boolean sellOffer) {
        this(sellOffer, true);
    }

    public ShopPrices(boolean sellOffer, boolean includeAuction) {
        this.sellOffer = sellOffer;
        this.includeAuction = includeAuction;
    }

    /**
     * Die Preise fuer Sack value und Sack overview: Der Rueckfall auf die niedrigste BIN der Auktion gilt nur, wenn "Auction House prices" an ist (von Haus aus aus). Meldung des Users (4.12.,
     * Bild des Bait Sack: "50,990x Whale Bait 12b - warum? sieht falsch aus"): Whale Bait hat keinen Basarkurs, und die niedrigste BIN (235.000 je Stueck, eine einzelne Auktion; der Rohcraftpreis
     * liegt bei etwa 6.000) machte 12 Milliarden daraus.
     */
    public static ShopPrices forSacks(boolean sellOffer) {
        return new ShopPrices(sellOffer, com.shokiteufel.shokimod.data.ModConfig.INSTANCE.inventory.sackValue.auctionPrices);
    }

    /**
     * Rein: Der Preis aus Basar und Auktion: der Basar zuerst (die gewaehlte Seite, fehlt sie, die andere), ohne Basarpreis die niedrigste BIN - nur wenn {@code includeAuction} es erlaubt.
     * -1, wenn nichts gilt.
     */
    static double pick(boolean sellOffer, boolean includeAuction, BazaarPrice bazaar, Double bin) {
        if (bazaar != null) {
            double chosen = sellOffer ? bazaar.sellOrder() : bazaar.instantSell();
            double other = sellOffer ? bazaar.instantSell() : bazaar.sellOrder();
            double price = chosen > 0 ? chosen : other;
            if (price > 0) return price;
        }
        if (includeAuction && bin != null && bin > 0) return bin;
        return -1;
    }

    @Override
    public double valueOfItem(List<String> candidates) {
        if (candidates == null) return -1;
        ItemValue.SellMode mode = sellOffer ? ItemValue.SellMode.SELL_ORDER : ItemValue.SellMode.INSTANT_SELL;
        for (String id : candidates) {
            if (id == null || id.isBlank()) continue;
            // Rough und Flawed Edelsteine: aus dem Fine-Preis, wie im Profit Tracker (seit 2.9.14). Ihr eigener Kurs ist zu duenn gehandelt - ein Rough Sapphire stand mit 19,7 Coins
            // im Sofortkauf, obwohl aus dem Fine-Preis 4,4 folgen -, und Hypixels "Sell Sacks Now" rechnet die Edelsteine als Fine
            double gem = ItemValue.gemFromFine(id, mode);
            if (gem > 0) return gem;
            double price = pick(sellOffer, includeAuction, ItemValue.bazaarPrice(id), ItemValue.LOWEST_BIN.get(id));
            if (price > 0) return price;
        }
        return -1;
    }

    @Override
    public double valueOfName(String name) {
        return valueOfItem(BazaarIds.candidates(name));
    }
}
