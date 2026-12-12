package com.shokiteufel.shokimod.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What a find is worth - and where the number comes from.
 *
 * Two lists, in this order: first the Bazaar, then the Auction House.
 * The Bazaar trades goods like Enchanted Diamonds, books or shards; the
 * Auction House everything else, from the Hyperion to the pet. Whatever is in neither has
 * no value - not "zero coins", but unknown.
 *
 * In the Bazaar there are two prices: what instant sell currently pays, and what a
 * sell order brings if you wait for the buyer. For the Ghost Shard there is a gap between
 * 3.5k and 9k. Which one counts can be chosen separately for shards and for
 * all other goods - shards are sold differently from Enchanted Diamonds.
 *
 * Order and sources correspond to Skysoft's RareLootValueResolver (LGPL-3.0,
 * Akinsoft).
 */
public final class ItemValue {

    /** "ROUGH_RUBY_GEM", "FLAWED_JADE_GEM" - the two tiers whose rate is no good */
    private static final java.util.regex.Pattern LOW_GEM =
            java.util.regex.Pattern.compile("^(ROUGH|FLAWED)_([A-Z]+)_GEM$");
    /** This many Flawed make one Fine */
    private static final double FLAWED_PER_FINE = 80.0;
    /** And this many Rough - eighty times eighty */
    private static final double ROUGH_PER_FINE = 80.0 * 80.0;

    /** Which Bazaar price counts */
    public enum PriceMode {
        INSTANT_SELL("Instant Sell"),
        SELL_ORDER("Sell Order");

        private final String label;

        PriceMode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * The Bazaar prices of a product.
     *
     * <p>{@code instantSell} is what instant selling one piece brings: the highest buy order. For a quantity, {@link #instantSellFor} calculates through the orders from top to bottom
     * ({@link BazaarBook}). {@code sellOrder} is the average of the offers from quick_status. The two tops of the order book ({@code cheapestOffer}, {@code highestBid}) count for
     * an order of your own: there it is solely about whom you have to outbid or undercut.
     */
    public record BazaarPrice(double instantSell, double sellOrder,
                              double cheapestOffer, double highestBid, BazaarBook bids, long weekSold) {

        /** Without the weekly volume: then it is unknown whether anything is sold into the orders ({@link BuyOrderPrice}) */
        public BazaarPrice(double instantSell, double sellOrder, double cheapestOffer, double highestBid, BazaarBook bids) {
            this(instantSell, sellOrder, cheapestOffer, highestBid, bids, -1L);
        }

        /** Without the individual orders: a quantity then brings the same per piece as a single one */
        public BazaarPrice(double instantSell, double sellOrder, double cheapestOffer, double highestBid) {
            this(instantSell, sellOrder, cheapestOffer, highestBid, null);
        }

        /** Old form without an order book: then the averages take its place */
        public BazaarPrice(double instantSell, double sellOrder) {
            this(instantSell, sellOrder, sellOrder, instantSell);
        }

        /** What one piece brings on average if you instant sell {@code amount} pieces */
        public double instantSellFor(long amount) {
            return bids == null ? instantSell : bids.perUnit(amount);
        }

        double pick(PriceMode mode, long amount) {
            return mode == PriceMode.SELL_ORDER ? sellOrder : instantSellFor(amount);
        }
    }

    /** The same endpoint that ten mods of this profile use - no key needed */
    public static final RemoteMap<BazaarPrice> BAZAAR = new RemoteMap<>(
            "bazaar prices",
            "https://api.hypixel.net/v2/skyblock/bazaar",
            "bazaar-prices.json",
            10 * 60 * 1000L,
            ItemValue::parseBazaar);

    /** Skyblocker's backend, already in use in this profile anyway */
    public static final RemoteMap<Double> LOWEST_BIN = new RemoteMap<>(
            "lowest BIN prices",
            "https://hysky.de/api/auctions/lowestbins",
            "lowest-bins.json",
            10 * 60 * 1000L,
            ItemValue::parseLowestBins);

    private static final String SHARD_PREFIX = "SHARD_";

    private ItemValue() {
    }

    /**
     * How a find is turned into money - the choice of the profit tracker.
     *
     * A separate enum next to {@link PriceMode}, because NPC selling only plays a role
     * there: Enchanted Pumpkin is in no Bazaar and no
     * auction, the merchant pays anyway. The older boxes should not have the third
     * choice in their dropdown menu, where it would change nothing.
     */
    public enum SellMode {
        INSTANT_SELL("Instant Sell"),
        SELL_ORDER("Sell Order"),
        NPC_SELL("NPC Sell"),
        /**
         * A price you entered yourself.
         *
         * Where neither Bazaar nor Auction House yields anything - or where you know
         * better because you hand over your goods at a fixed rate anyway - your
         * own number counts. It is listed per item under /shoki profit; here
         * it is not resolved, but inserted beforehand by the tracker.
         */
        CUSTOM("Custom");

        private final String label;

        SellMode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * What one piece brings according to the chosen mode - or -1 if there is no number for it.
     *
     * Order: first the chosen mode, then the others one after another. Whoever chooses a
     * sell order gets instant sell for a product without an offer,
     * and where the Bazaar carries nothing at all, the Auction House or the merchant. A
     * find without any price stays without a value - that is something different from zero coins.
     */
    /**
     * The price per piece for the counters - for the two lowest gemstone tiers
     * calculated from the Fine price.
     *
     * Rough and Flawed are traded too thinly on the Bazaar to have an honest
     * rate: a single offer moves them, and that happens there all the time. For
     * Rough Sapphire, instant buy showed 19.7 coins although 4.4 follows from the Fine
     * price; for Rough Ruby it went the other way, 0.5 instead of 3.4. Fine, on the
     * other hand, is traded in volume, so the number comes from there: 80 Flawed are one
     * Fine, 6,400 Rough are one.
     *
     * Applies to the money counter and the mineshaft balance. Whoever has entered a price
     * of their own keeps it - it takes precedence over everything.
     */
    public static double trackedUnitPrice(String itemId, SellMode mode) {
        return trackedUnitPrice(itemId, mode, 1);
    }

    /** Like {@link #trackedUnitPrice(String, SellMode)}, per piece on average for {@code amount} pieces ({@link BazaarPrice#instantSellFor}) */
    public static double trackedUnitPrice(String itemId, SellMode mode, long amount) {
        double ausFine = gemFromFine(itemId, mode, amount);
        if (ausFine > 0) return ausFine;

        double markt = unitPrice(SkyBlockItems.priceCandidates(itemId), mode, amount);
        // What George pays you always get - a pet is never worth less
        return Math.max(markt, GeorgePrices.of(itemId));
    }

    /** Rough and Flawed from the Fine price, or -1 if that is not such an ID (or there is no Fine price) */
    public static double gemFromFine(String itemId, SellMode mode) {
        return gemFromFine(itemId, mode, 1);
    }

    /** Like {@link #gemFromFine(String, SellMode)} for {@code amount} pieces: they are sold as Fine, so the price for as many Fine as they contain counts */
    public static double gemFromFine(String itemId, SellMode mode, long amount) {
        if (itemId == null) return -1;
        java.util.regex.Matcher m = LOW_GEM.matcher(itemId);
        if (!m.matches()) return -1;

        long perFine = "ROUGH".equals(m.group(1)) ? ROUGH_PER_FINE_COUNT : (long) FLAWED_PER_FINE;
        double fine = unitPrice(SkyBlockItems.priceCandidates("FINE_" + m.group(2) + "_GEM"), mode, Math.max(1, amount / perFine));
        return gemPerUnit(itemId, fine);
    }

    /**
     * Pure: what one piece of Rough or Flawed is worth if a Fine costs {@code finePrice}: for Rough one six-thousand-four-hundredth, for Flawed one eightieth. -1 for any
     * other ID (including Fine itself) and for a Fine price without a number.
     */
    public static double gemPerUnit(String itemId, double finePrice) {
        if (itemId == null || !(finePrice > 0)) return -1;
        java.util.regex.Matcher m = LOW_GEM.matcher(itemId);
        if (!m.matches()) return -1;
        double teiler = "ROUGH".equals(m.group(1)) ? ROUGH_PER_FINE : FLAWED_PER_FINE;
        return finePrice / teiler;
    }

    /** "ROUGH_RUBY_GEM", "FLAWED_JADE_GEM", "FINE_TOPAZ_GEM" - the three tiers that sit in the gemstone sack */
    private static final java.util.regex.Pattern SACK_GEM = java.util.regex.Pattern.compile("^(ROUGH|FLAWED|FINE)_([A-Z]+)_GEM$");
    /** "Rough Ruby Gemstone", "Fine Topaz Gemstone": the display name if the piece carries no ID */
    private static final java.util.regex.Pattern SACK_GEM_NAME = java.util.regex.Pattern.compile("^(?:Rough|Flawed|Fine) ([A-Za-z]+) Gemstones?$");
    /** This many Rough make one Fine (eighty times eighty), as a whole number */
    public static final long ROUGH_PER_FINE_COUNT = 6400L;

    /**
     * Pure: the Fine ID for a gemstone of the tiers Rough, Flawed or Fine ("ROUGH_RUBY_GEM" -> "FINE_RUBY_GEM"), by the ID, alternatively by the display name ("Rough Ruby
     * Gemstone"); null for everything else (also for Flawless and Perfect, which do not sit in the sack).
     */
    public static String fineGemId(String itemId, String displayName) {
        if (itemId != null) {
            java.util.regex.Matcher m = SACK_GEM.matcher(itemId);
            if (m.matches()) return "FINE_" + m.group(2) + "_GEM";
        }
        if (displayName != null) {
            java.util.regex.Matcher m = SACK_GEM_NAME.matcher(displayName.trim());
            if (m.matches()) return "FINE_" + m.group(1).toUpperCase(java.util.Locale.ROOT) + "_GEM";
        }
        return null;
    }

    /** Pure: the display name for a Fine ID: "FINE_AMETHYST_GEM" -> "Fine Amethyst Gemstone"; null if it is not a Fine ID */
    public static String fineGemName(String fineId) {
        if (fineId == null) return null;
        java.util.regex.Matcher m = SACK_GEM.matcher(fineId);
        if (!m.matches() || !"FINE".equals(m.group(1))) return null;
        String type = m.group(2);
        return "Fine " + type.charAt(0) + type.substring(1).toLowerCase(java.util.Locale.ROOT) + " Gemstone";
    }

    /** Pure: how many whole Fine are contained in a Rough total - like Hypixel when selling ("Sell Sacks Now"): 128,261,961 Rough are 20,040 Fine */
    public static long fineCountOfRough(long roughTotal) {
        return roughTotal <= 0 ? 0L : roughTotal / ROUGH_PER_FINE_COUNT;
    }

    public static double unitPrice(List<String> candidates, SellMode mode) {
        return unitPrice(candidates, mode, 1);
    }

    /** Like {@link #unitPrice(List, SellMode)}, per piece on average for {@code amount} pieces: with instant sell the highest order only covers its quantity */
    public static double unitPrice(List<String> candidates, SellMode mode, long amount) {
        if (candidates == null || candidates.isEmpty()) return -1;
        SellMode chosen = mode == null ? SellMode.INSTANT_SELL : mode;

        for (String candidate : candidates) {
            if (candidate == null || candidate.isBlank()) continue;
            String itemId = candidate.trim();

            // A custom price is inserted by the tracker before it ends up here.
            // If the choice arrives anyway, none has been entered: then the market applies
            if (chosen == SellMode.NPC_SELL) {
                double npc = ItemNames.npcSellPrice(itemId);
                if (npc > 0) return npc;
            }

            BazaarPrice bazaar = freshOrStored(itemId);
            if (bazaar != null) {
                double price = chosen == SellMode.SELL_ORDER ? bazaar.sellOrder() : bazaar.instantSellFor(amount);
                if (price <= 0) price = chosen == SellMode.SELL_ORDER ? bazaar.instantSellFor(amount) : bazaar.sellOrder();
                if (price > 0) return price;
            }

            Double bin = LOWEST_BIN.get(itemId);
            if (bin != null && bin > 0) return bin;

            double npc = ItemNames.npcSellPrice(itemId);
            if (npc > 0) return npc;
        }
        return -1;
    }

    /** A resolved value: coins for the whole stack, and which ID matched */
    public record Value(double coins, String itemId, Source source) {
    }

    public enum Source {
        BAZAAR_INSTANT_SELL,
        BAZAAR_SELL_ORDER,
        LOWEST_BIN,
        NPC_SELL,
        /** The price the player entered themselves - it takes precedence over all others */
        CUSTOM
    }

    /**
     * Pure: the ID from the shard data for one guessed from the name ({@code SHARD_BOGGED} -> {@code SHARD_SEA_ARCHER}), or null - if the data does not know the name or the
     * Bazaar does not carry the ID. The name is the part after {@code SHARD_}; the data compares it ignoring upper and lower case, spaces and underscores (see
     * {@link ShardProfitData#normalize}), "END_STONE_PROTECTOR" and "Endstone Protector" are the same there.
     */
    static String shardIdFromData(String guessed, java.util.function.UnaryOperator<String> idOfName, java.util.function.Predicate<String> onBazaar) {
        if (guessed == null || !guessed.startsWith(SHARD_PREFIX) || guessed.length() <= SHARD_PREFIX.length()) return null;
        String known = idOfName.apply(guessed.substring(SHARD_PREFIX.length()));
        return known != null && !known.isEmpty() && onBazaar.test(known) ? known : null;
    }

    /** Shard IDs that have been resolved once, so that the comparison does not run on every catch */
    private static final Map<String, String> shardAliases = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The ID under which the Bazaar really carries a shard.
     *
     * The chat says "Wither Spectre", the Bazaar writes SHARD_WITHER_SPECTER. This cannot
     * be guessed from the name - but the Bazaar's product list knows all
     * 320 shards. If the guessed ID does not exist there, the product with
     * the smallest letter distance wins, provided it is at most two. Without
     * a match the guessed ID remains.
     */
    public static String canonicalShard(String guessed) {
        if (guessed == null || !guessed.startsWith(SHARD_PREFIX)) return guessed;
        if (BAZAAR.get(guessed) != null) return guessed;

        // First the shard data: it knows how the Bazaar really carries a shard, even if the name has changed (Bogged is SHARD_SEA_ARCHER there, Loch Emperor SHARD_SEA_EMPEROR) -
        // that cannot be guessed from the name, and the letter distance below does not find it. Not remembered: the data may arrive later
        String fromData = shardIdFromData(guessed, ShardProfitData::bazaarIdOfName, id -> BAZAAR.get(id) != null);
        if (fromData != null) return fromData;

        String cached = shardAliases.get(guessed);
        if (cached != null) return cached;
        if (!BAZAAR.ready()) return guessed;

        String best = guessed;
        int bestDistance = 3;
        for (String product : BAZAAR.keys()) {
            if (!product.startsWith(SHARD_PREFIX)) continue;
            if (Math.abs(product.length() - guessed.length()) > 2) continue;
            int distance = editDistance(product, guessed, bestDistance);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = product;
            }
        }
        if (!best.equals(guessed)) shardAliases.put(guessed, best);
        return best;
    }

    /** Levenshtein with early abort as soon as the distance reaches the limit */
    private static int editDistance(String a, String b, int limit) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) previous[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            int rowMin = current[0];
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
                rowMin = Math.min(rowMin, current[j]);
            }
            if (rowMin >= limit) return limit;
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }

    /** Load all lists ahead of time, before the first find needs them */
    public static void prefetch() {
        BAZAAR.prefetch();
        LOWEST_BIN.prefetch();
        ItemNames.prefetch();
    }

    /** One line per list for the diagnostic report */
    public static List<String> statusLines() {
        return List.of(BAZAAR.status(), LOWEST_BIN.status(), ItemNames.FEED.status());
    }

    /**
     * The value of the first candidate that one of the lists knows.
     *
     * Several IDs can often be derived from a chat line - a book
     * "Wise V" can be ENCHANTMENT_WISE_5 or ENCHANTMENT_ULTIMATE_WISE_5.
     * The first one for which there is a price is taken. None: null.
     *
     * @param shardMode which Bazaar price counts for SHARD_ products
     * @param otherMode which Bazaar price counts for all other products
     */
    public static Value resolve(List<String> candidates, int amount, PriceMode shardMode, PriceMode otherMode) {
        if (candidates == null) return null;
        int multiplier = Math.max(1, amount);

        for (String candidate : candidates) {
            if (candidate == null) continue;
            String itemId = candidate.trim();
            if (itemId.isEmpty()) continue;

            Value markt = marketValue(itemId, multiplier, shardMode, otherMode);
            // What George pays for a pet is the floor: if the Auction House currently shows
            // less, the pet is still worth that much - you just hand it in to him
            double george = GeorgePrices.of(itemId) * multiplier;
            if (george > 0 && (markt == null || george > markt.coins())) {
                return new Value(george, itemId, Source.NPC_SELL);
            }
            if (markt != null) return markt;
        }
        return null;
    }

    /** The value from Bazaar, Auction House or the merchant - without the pet floor */
    private static Value marketValue(String itemId, int multiplier, PriceMode shardMode, PriceMode otherMode) {
        BazaarPrice bazaar = freshOrStored(itemId);
        if (bazaar != null) {
            PriceMode mode = itemId.startsWith(SHARD_PREFIX) ? shardMode : otherMode;
            if (mode == null) mode = PriceMode.INSTANT_SELL;
            double price = bazaar.pick(mode, multiplier);
            // A product without an order on the chosen side falls back to the other one
            // before it counts as unknown
            if (price <= 0) price = bazaar.pick(mode == PriceMode.SELL_ORDER ? PriceMode.INSTANT_SELL : PriceMode.SELL_ORDER, multiplier);
            if (price > 0) {
                Source source = mode == PriceMode.SELL_ORDER ? Source.BAZAAR_SELL_ORDER : Source.BAZAAR_INSTANT_SELL;
                return new Value(price * multiplier, itemId, source);
            }
        }

        Double bin = LOWEST_BIN.get(itemId);
        if (bin != null && bin > 0) return new Value(bin * multiplier, itemId, Source.LOWEST_BIN);

        // The merchant last - just like in unitPrice, where the box gets its
        // numbers. Without this line the alert regarded goods that exist neither in the Bazaar nor
        // in an auction as worthless and stayed silent: an Old Leather Boot is in
        // no auction, but brings 100k at the merchant - and was therefore six figures for the
        // box and nothing for the alert
        double npc = ItemNames.npcSellPrice(itemId);
        if (npc > 0) return new Value(npc * multiplier, itemId, Source.NPC_SELL);

        return null;
    }

    /**
     * The Bazaar price of a product - rather the fresh one than the stored one.
     *
     * If there is data fetched directly from Hypixel, it counts: it is seconds
     * old instead of up to ten minutes. This way all features get the faster
     * numbers without each one having to ask for them individually - rare loot, the
     * profit tracker, the crafting recipes.
     *
     * <p>Nothing extra is fetched because of this. {@link BazaarLive} only runs
     * while one of the profit windows is open; what arrives here is a
     * by-product of that. If it is missing, the stored data still applies - a number
     * from ten minutes ago is better than none.
     */
    public static BazaarPrice bazaarPrice(String itemId) {
        return freshOrStored(itemId);
    }

    /**
     * What one piece costs with instant buy: the cheapest offer in the Bazaar ({@code buy_summary}); where there is none, the average of the offers. -1 if the Bazaar
     * does not carry the product or has no number.
     */
    public static double instantBuyPrice(String itemId) {
        return instantBuyOf(freshOrStored(itemId));
    }

    /** Pure: the cheapest offer of a Bazaar price, or -1 without a price */
    static double instantBuyOf(BazaarPrice price) {
        return price != null && price.cheapestOffer() > 0 ? price.cheapestOffer() : -1;
    }

    private static BazaarPrice freshOrStored(String itemId) {
        long[] live = BazaarLive.priceOf(itemId);
        if (live != null && (live[0] > 0 || live[1] > 0)) {
            // live[0] is instant buy, live[1] instant sell. What a sell
            // order brings in is the same amount as an instant buy - the same
            // open offer, seen from the other side
            return combine(live, BazaarLive.cheapestOfferExact(itemId), BazaarLive.highestBidExact(itemId), BazaarLive.bidsOf(itemId));
        }
        return BAZAAR.get(itemId);
    }

    /**
     * The price from freshly fetched data: instant buy ({@code live[0]}), instant sell ({@code live[1]}) and the tops of the
     * order book, unrounded, where they exist. Up to 2.4.16 the averages stood in place of the tops - an order just above the cheapest
     * offer then did not count as outbid as long as the average was above it.
     */
    static BazaarPrice combine(long[] live, double offerExact, double bidExact) {
        return combine(live, offerExact, bidExact, null);
    }

    /** Like {@link #combine(long[], double, double)}; with the individual orders, instant sell comes unrounded from them */
    static BazaarPrice combine(long[] live, double offerExact, double bidExact, BazaarBook bids) {
        double offer = offerExact > 0 ? offerExact : live[0];
        double bid = bidExact > 0 ? bidExact : live[1];
        return new BazaarPrice(bids == null ? live[1] : bids.top(), live[0], offer, bid, bids, live.length > 2 ? live[2] : -1L);
    }

    /** The topmost entry of one side of the order book, otherwise the fallback value */
    private static double ersterPreis(JsonObject product, String seite, double rueckfall) {
        com.google.gson.JsonArray liste = product.getAsJsonArray(seite);
        if (liste == null || liste.isEmpty() || !liste.get(0).isJsonObject()) return rueckfall;
        JsonObject erster = liste.get(0).getAsJsonObject();
        if (erster.get("pricePerUnit") == null) return rueckfall;
        double wert = erster.get("pricePerUnit").getAsDouble();
        return wert > 0 ? wert : rueckfall;
    }

    /**
     * The response of the Bazaar API: instant sell comes from the buy orders ({@code sell_summary}, see {@link BazaarBook}); {@code quick_status.sellPrice} only steps in
     * where none are delivered. {@code quick_status.buyPrice} is what a sell order brings - that is also what Skysoft's tooltip "Bazaar Sell Order" calls it.
     */
    static Map<String, BazaarPrice> parseBazaar(JsonObject root) {
        Map<String, BazaarPrice> out = new HashMap<>();
        if (!root.has("products")) return out;

        JsonObject products = root.getAsJsonObject("products");
        for (String id : products.keySet()) {
            JsonElement productElement = products.get(id);
            if (productElement == null || !productElement.isJsonObject()) continue;

            JsonObject product = productElement.getAsJsonObject();
            if (!product.has("quick_status")) continue;
            JsonObject status = product.getAsJsonObject("quick_status");
            if (status == null) continue;

            double average = status.has("sellPrice") ? status.get("sellPrice").getAsDouble() : 0;
            double sellOrder = status.has("buyPrice") ? status.get("buyPrice").getAsDouble() : 0;
            BazaarBook bids = BazaarBook.read(product, average);
            double instantSell = bids == null ? average : bids.top();
            // The tops of the order book. The names are chosen from the player's point of view:
            // buy_summary are the offers you buy from,
            // sell_summary the orders you sell into
            double guenstigstes = ersterPreis(product, "buy_summary", sellOrder);
            double hoechster = ersterPreis(product, "sell_summary", instantSell);
            if (instantSell > 0 || sellOrder > 0) {
                // Sold into the buy orders in seven days: tells whether an order gets served at all
                long weekSold = status.has("sellMovingWeek") ? status.get("sellMovingWeek").getAsLong() : -1L;
                out.put(id, new BazaarPrice(instantSell, sellOrder, guenstigstes, hoechster, bids, weekSold));
            }
        }
        return out;
    }

    /**
     * A flat map: ID to price, 4,800 entries.
     *
     * Skyblocker reads the same response into an Object2IntMap; it has no
     * more structure than that. Everything that is not a number is skipped.
     */
    private static Map<String, Double> parseLowestBins(JsonObject root) {
        Map<String, Double> out = new HashMap<>();
        for (String id : root.keySet()) {
            JsonElement element = root.get(id);
            if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) continue;

            double price = element.getAsDouble();
            if (price > 0) out.put(id.toUpperCase(Locale.ROOT), price);
        }
        return out;
    }

    /** 1234567 becomes "1.2m" - readable rather than exact, the way Hypixel writes it */
    public static String format(double coins) {
        double abs = Math.abs(coins);
        if (abs >= 1_000_000_000d) return trim(coins / 1_000_000_000d) + "b";
        if (abs >= 1_000_000d) return trim(coins / 1_000_000d) + "m";
        if (abs >= 1_000d) return trim(coins / 1_000d) + "k";
        return trim(coins);
    }

    private static String trim(double value) {
        String text = String.format(Locale.ROOT, "%.1f", value);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }

    /**
     * "5M", "500k", "1.2B", "1,000,000" or a plain number.
     *
     * The same notation that Hypixel itself uses - whoever types in a
     * threshold should not have to write it out in zeros. Invalid: 0.
     */
    public static double parseAmount(String text) {
        if (text == null) return 0;

        String cleaned = text.trim().replace(" ", "");
        if (cleaned.isEmpty()) return 0;

        double factor = 1;
        char last = Character.toLowerCase(cleaned.charAt(cleaned.length() - 1));
        switch (last) {
            case 'k' -> factor = 1_000d;
            case 'm' -> factor = 1_000_000d;
            case 'b' -> factor = 1_000_000_000d;
            default -> {
            }
        }
        if (factor > 1) cleaned = cleaned.substring(0, cleaned.length() - 1);

        int comma = cleaned.lastIndexOf(',');
        if (comma >= 0 && cleaned.length() - comma - 1 == 3) {
            cleaned = cleaned.replace(",", "");
        } else {
            cleaned = cleaned.replace(",", ".");
        }

        try {
            return Double.parseDouble(cleaned) * factor;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
