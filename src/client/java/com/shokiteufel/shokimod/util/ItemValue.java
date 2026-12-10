package com.shokiteufel.shokimod.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Was ein Fund wert ist - und woher die Zahl stammt.
 *
 * Zwei Listen, in dieser Reihenfolge: erst der Basar, dann das Auktionshaus.
 * Der Basar handelt Waren wie Enchanted Diamonds, Bücher oder Shards; das
 * Auktionshaus alles andere, vom Hyperion bis zum Pet. Wer in keiner steht, hat
 * keinen Wert - nicht "null Coins", sondern unbekannt.
 *
 * Im Basar gibt es zwei Preise: was der Sofortverkauf gerade zahlt, und was eine
 * Verkaufsorder bringt, wenn man auf den Käufer wartet. Beim Ghost Shard liegen
 * 3,5k und 9k dazwischen. Welcher zählt, darf man getrennt für Shards und für
 * alle anderen Waren wählen - Shards verkauft man anders als Enchanted Diamonds.
 *
 * Reihenfolge und Quellen entsprechen Skysofts RareLootValueResolver (LGPL-3.0,
 * Akinsoft).
 */
public final class ItemValue {

    /** "ROUGH_RUBY_GEM", "FLAWED_JADE_GEM" - die beiden Stufen, deren Kurs nichts hergibt */
    private static final java.util.regex.Pattern LOW_GEM =
            java.util.regex.Pattern.compile("^(ROUGH|FLAWED)_([A-Z]+)_GEM$");
    /** So viele Flawed sind ein Fine */
    private static final double FLAWED_PER_FINE = 80.0;
    /** Und so viele Rough - achtzig mal achtzig */
    private static final double ROUGH_PER_FINE = 80.0 * 80.0;

    /** Welcher Basarpreis zählt */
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
     * Die Basarpreise einer Ware.
     *
     * <p>{@code instantSell} ist, was der Sofortverkauf eines Stücks bringt: der höchste Kaufauftrag. Für eine Menge rechnet {@link #instantSellFor} durch die Aufträge von oben nach unten
     * ({@link BazaarBook}). {@code sellOrder} ist das Mittel der Angebote aus quick_status. Die beiden Spitzen des Auftragsbuchs ({@code cheapestOffer}, {@code highestBid}) zählen für
     * einen eigenen Auftrag: Dort geht es allein darum, wen man überbieten oder unterbieten muss.
     */
    public record BazaarPrice(double instantSell, double sellOrder,
                              double cheapestOffer, double highestBid, BazaarBook bids, long weekSold) {

        /** Ohne die Wochenmenge: dann ist unbekannt, ob in die Aufträge verkauft wird ({@link BuyOrderPrice}) */
        public BazaarPrice(double instantSell, double sellOrder, double cheapestOffer, double highestBid, BazaarBook bids) {
            this(instantSell, sellOrder, cheapestOffer, highestBid, bids, -1L);
        }

        /** Ohne die einzelnen Aufträge: eine Menge bringt dann je Stück dasselbe wie eines */
        public BazaarPrice(double instantSell, double sellOrder, double cheapestOffer, double highestBid) {
            this(instantSell, sellOrder, cheapestOffer, highestBid, null);
        }

        /** Alte Form ohne Auftragsbuch: dann treten die Mittel an dessen Stelle */
        public BazaarPrice(double instantSell, double sellOrder) {
            this(instantSell, sellOrder, sellOrder, instantSell);
        }

        /** Was ein Stück im Mittel bringt, wenn man {@code amount} Stück sofort verkauft */
        public double instantSellFor(long amount) {
            return bids == null ? instantSell : bids.perUnit(amount);
        }

        double pick(PriceMode mode, long amount) {
            return mode == PriceMode.SELL_ORDER ? sellOrder : instantSellFor(amount);
        }
    }

    /** Derselbe Endpunkt, den zehn Mods dieses Profils nutzen - schlüsselfrei */
    public static final RemoteMap<BazaarPrice> BAZAAR = new RemoteMap<>(
            "bazaar prices",
            "https://api.hypixel.net/v2/skyblock/bazaar",
            "bazaar-prices.json",
            10 * 60 * 1000L,
            ItemValue::parseBazaar);

    /** Skyblockers Backend, in diesem Profil ohnehin schon in Gebrauch */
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
     * Wie ein Fund zu Geld gemacht wird - die Wahl des Profit-Trackers.
     *
     * Eine eigene Aufzählung neben {@link PriceMode}, weil der NPC-Verkauf nur dort
     * eine Rolle spielt: Enchanted Pumpkin steht in keinem Basar und in keiner
     * Auktion, der Händler zahlt trotzdem. Die älteren Kästen sollen die dritte
     * Wahl nicht in ihrem Ausklappmenü stehen haben, wo sie nichts ändern würde.
     */
    public enum SellMode {
        INSTANT_SELL("Instant Sell"),
        SELL_ORDER("Sell Order"),
        NPC_SELL("NPC Sell"),
        /**
         * Ein selbst eingetragener Preis.
         *
         * Wo weder Basar noch Auktionshaus etwas hergeben - oder wo man es besser
         * weiß, weil man seine Ware ohnehin zu einem festen Kurs abgibt -, zählt
         * die eigene Zahl. Sie steht je Item in der Liste unter /shoki profit; hier
         * wird sie nicht aufgelöst, sondern vom Tracker vorher eingesetzt.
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
     * Was ein Stück bringt, nach der gewählten Art - oder -1, wenn es dazu keine Zahl gibt.
     *
     * Reihenfolge: erst die gewählte Art, dann der Reihe nach die anderen. Wer eine
     * Verkaufsorder wählt, bekommt bei einer Ware ohne Angebot den Sofortverkauf,
     * und wo der Basar gar nichts führt, das Auktionshaus oder den Händler. Ein
     * Fund ohne jeden Preis bleibt ohne Wert - das ist etwas anderes als null Coins.
     */
    /**
     * Der Preis je Stück für die Zähler - bei den beiden untersten Edelstein-Stufen
     * aus dem Fine-Preis gerechnet.
     *
     * Rough und Flawed sind auf dem Basar zu dünn gehandelt, um einen ehrlichen Kurs zu
     * haben: Ein einzelnes Angebot verschiebt sie, und das passiert dort ständig. Beim
     * Rough Sapphire standen 19,7 Coins im Sofortkauf, obwohl aus dem Fine-Preis 4,4
     * folgen; beim Rough Ruby ging es in die andere Richtung, 0,5 statt 3,4. Fine wird
     * dagegen in Mengen gehandelt, also kommt die Zahl von dort: 80 Flawed sind ein
     * Fine, 6.400 Rough sind eines.
     *
     * Gilt für den Geld-Zähler und die Schacht-Bilanz. Wer selbst einen Preis
     * eingetragen hat, behält ihn - der geht allem vor.
     */
    public static double trackedUnitPrice(String itemId, SellMode mode) {
        return trackedUnitPrice(itemId, mode, 1);
    }

    /** Wie {@link #trackedUnitPrice(String, SellMode)}, je Stück im Mittel für {@code amount} Stück ({@link BazaarPrice#instantSellFor}) */
    public static double trackedUnitPrice(String itemId, SellMode mode, long amount) {
        double ausFine = gemFromFine(itemId, mode, amount);
        if (ausFine > 0) return ausFine;

        double markt = unitPrice(SkyBlockItems.priceCandidates(itemId), mode, amount);
        // Was George zahlt, bekommt man immer - ein Pet ist nie weniger wert
        return Math.max(markt, GeorgePrices.of(itemId));
    }

    /** Rough und Flawed aus dem Fine-Preis, oder -1 wenn das keine solche Kennung ist (oder es keinen Fine-Preis gibt) */
    public static double gemFromFine(String itemId, SellMode mode) {
        return gemFromFine(itemId, mode, 1);
    }

    /** Wie {@link #gemFromFine(String, SellMode)} für {@code amount} Stück: Verkauft werden sie als Fine, also zählt der Preis für so viele Fine, wie darin stecken */
    public static double gemFromFine(String itemId, SellMode mode, long amount) {
        if (itemId == null) return -1;
        java.util.regex.Matcher m = LOW_GEM.matcher(itemId);
        if (!m.matches()) return -1;

        long perFine = "ROUGH".equals(m.group(1)) ? ROUGH_PER_FINE_COUNT : (long) FLAWED_PER_FINE;
        double fine = unitPrice(SkyBlockItems.priceCandidates("FINE_" + m.group(2) + "_GEM"), mode, Math.max(1, amount / perFine));
        return gemPerUnit(itemId, fine);
    }

    /**
     * Rein: Was ein Stück Rough oder Flawed wert ist, wenn ein Fine {@code finePrice} kostet: bei Rough ein Sechstausendvierhundertstel, bei Flawed ein Achtzigstel. -1 bei jeder
     * anderen Kennung (auch Fine selbst) und bei einem Fine-Preis ohne Zahl.
     */
    public static double gemPerUnit(String itemId, double finePrice) {
        if (itemId == null || !(finePrice > 0)) return -1;
        java.util.regex.Matcher m = LOW_GEM.matcher(itemId);
        if (!m.matches()) return -1;
        double teiler = "ROUGH".equals(m.group(1)) ? ROUGH_PER_FINE : FLAWED_PER_FINE;
        return finePrice / teiler;
    }

    /** "ROUGH_RUBY_GEM", "FLAWED_JADE_GEM", "FINE_TOPAZ_GEM" - die drei Stufen, die im Edelstein-Sack liegen */
    private static final java.util.regex.Pattern SACK_GEM = java.util.regex.Pattern.compile("^(ROUGH|FLAWED|FINE)_([A-Z]+)_GEM$");
    /** "Rough Ruby Gemstone", "Fine Topaz Gemstone": der Anzeigename, wenn das Stück keine Kennung trägt */
    private static final java.util.regex.Pattern SACK_GEM_NAME = java.util.regex.Pattern.compile("^(?:Rough|Flawed|Fine) ([A-Za-z]+) Gemstones?$");
    /** So viele Rough sind ein Fine (achtzig mal achtzig), als ganze Zahl */
    public static final long ROUGH_PER_FINE_COUNT = 6400L;

    /**
     * Rein: Die Fine-Kennung zu einem Edelstein der Stufen Rough, Flawed oder Fine ("ROUGH_RUBY_GEM" -> "FINE_RUBY_GEM"), nach der Kennung, ersatzweise nach dem Anzeigenamen ("Rough Ruby
     * Gemstone"); null bei allem anderen (auch bei Flawless und Perfect, die nicht im Sack liegen).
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

    /** Rein: Der Anzeigename zu einer Fine-Kennung: "FINE_AMETHYST_GEM" -> "Fine Amethyst Gemstone"; null, wenn es keine Fine-Kennung ist */
    public static String fineGemName(String fineId) {
        if (fineId == null) return null;
        java.util.regex.Matcher m = SACK_GEM.matcher(fineId);
        if (!m.matches() || !"FINE".equals(m.group(1))) return null;
        String type = m.group(2);
        return "Fine " + type.charAt(0) + type.substring(1).toLowerCase(java.util.Locale.ROOT) + " Gemstone";
    }

    /** Rein: Wie viele ganze Fine in einer Rough-Gesamtzahl stecken - wie Hypixel beim Verkaufen ("Sell Sacks Now"): 128.261.961 Rough sind 20.040 Fine */
    public static long fineCountOfRough(long roughTotal) {
        return roughTotal <= 0 ? 0L : roughTotal / ROUGH_PER_FINE_COUNT;
    }

    public static double unitPrice(List<String> candidates, SellMode mode) {
        return unitPrice(candidates, mode, 1);
    }

    /** Wie {@link #unitPrice(List, SellMode)}, je Stück im Mittel für {@code amount} Stück: Beim Sofortverkauf reicht der höchste Auftrag nur für seine Menge */
    public static double unitPrice(List<String> candidates, SellMode mode, long amount) {
        if (candidates == null || candidates.isEmpty()) return -1;
        SellMode chosen = mode == null ? SellMode.INSTANT_SELL : mode;

        for (String candidate : candidates) {
            if (candidate == null || candidate.isBlank()) continue;
            String itemId = candidate.trim();

            // Ein eigener Preis wird vom Tracker eingesetzt, bevor er hier landet.
            // Kommt die Wahl trotzdem an, ist keiner eingetragen: dann gilt der Markt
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

    /** Ein aufgelöster Wert: Coins für den ganzen Stapel, und welche Kennung getroffen hat */
    public record Value(double coins, String itemId, Source source) {
    }

    public enum Source {
        BAZAAR_INSTANT_SELL,
        BAZAAR_SELL_ORDER,
        LOWEST_BIN,
        NPC_SELL,
        /** Der Preis, den der Spieler selbst eingetragen hat - er geht allen anderen vor */
        CUSTOM
    }

    /**
     * Rein: Die Kennung aus den Shard-Daten zu einer aus dem Namen geratenen ({@code SHARD_BOGGED} -> {@code SHARD_SEA_ARCHER}), oder null - wenn die Daten den Namen nicht kennen oder der
     * Basar die Kennung nicht führt. Der Name ist der Teil nach {@code SHARD_}; die Daten gleichen ihn ohne Groß und Klein, Leerzeichen und Unterstriche ab (siehe
     * {@link ShardProfitData#normalize}), "END_STONE_PROTECTOR" und "Endstone Protector" sind dort derselbe.
     */
    static String shardIdFromData(String guessed, java.util.function.UnaryOperator<String> idOfName, java.util.function.Predicate<String> onBazaar) {
        if (guessed == null || !guessed.startsWith(SHARD_PREFIX) || guessed.length() <= SHARD_PREFIX.length()) return null;
        String known = idOfName.apply(guessed.substring(SHARD_PREFIX.length()));
        return known != null && !known.isEmpty() && onBazaar.test(known) ? known : null;
    }

    /** Einmal aufgelöste Shard-Kennungen, damit der Abgleich nicht bei jedem Fang läuft */
    private static final Map<String, String> shardAliases = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Die Kennung, unter der der Basar einen Shard wirklich führt.
     *
     * Der Chat sagt "Wither Spectre", der Basar schreibt SHARD_WITHER_SPECTER. Aus dem
     * Namen lässt sich das nicht raten - aber die Produktliste des Basars kennt alle
     * 320 Shards. Gibt es die geratene Kennung dort nicht, gewinnt das Produkt mit
     * dem kleinsten Buchstabenabstand, sofern der höchstens zwei beträgt. Ohne
     * Treffer bleibt es bei der geratenen Kennung.
     */
    public static String canonicalShard(String guessed) {
        if (guessed == null || !guessed.startsWith(SHARD_PREFIX)) return guessed;
        if (BAZAAR.get(guessed) != null) return guessed;

        // Erst die Shard-Daten: Sie wissen, wie der Basar einen Shard wirklich führt, auch wenn der Name sich geändert hat (Bogged ist dort SHARD_SEA_ARCHER, Loch Emperor SHARD_SEA_EMPEROR) -
        // das lässt sich aus dem Namen nicht raten, und der Buchstabenabstand unten findet es nicht. Nicht gemerkt: Die Daten können später kommen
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

    /** Levenshtein mit Abbruch, sobald der Abstand die Schranke erreicht */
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

    /** Alle Listen nachladen, bevor der erste Fund sie braucht */
    public static void prefetch() {
        BAZAAR.prefetch();
        LOWEST_BIN.prefetch();
        ItemNames.prefetch();
    }

    /** Eine Zeile je Liste für den Diagnosebericht */
    public static List<String> statusLines() {
        return List.of(BAZAAR.status(), LOWEST_BIN.status(), ItemNames.FEED.status());
    }

    /**
     * Der Wert des ersten Kandidaten, den eine der Listen kennt.
     *
     * Aus einer Chatzeile lassen sich oft mehrere Kennungen ableiten - ein Buch
     * "Wise V" kann ENCHANTMENT_WISE_5 oder ENCHANTMENT_ULTIMATE_WISE_5 sein.
     * Genommen wird der erste, für den es einen Preis gibt. Keiner: null.
     *
     * @param shardMode welcher Basarpreis für SHARD_-Waren zählt
     * @param otherMode welcher Basarpreis für alle anderen Waren zählt
     */
    public static Value resolve(List<String> candidates, int amount, PriceMode shardMode, PriceMode otherMode) {
        if (candidates == null) return null;
        int multiplier = Math.max(1, amount);

        for (String candidate : candidates) {
            if (candidate == null) continue;
            String itemId = candidate.trim();
            if (itemId.isEmpty()) continue;

            Value markt = marketValue(itemId, multiplier, shardMode, otherMode);
            // Was George für ein Pet zahlt, ist der Boden: Steht im Auktionshaus gerade
            // weniger, ist das Pet trotzdem so viel wert - man gibt es eben bei ihm ab
            double george = GeorgePrices.of(itemId) * multiplier;
            if (george > 0 && (markt == null || george > markt.coins())) {
                return new Value(george, itemId, Source.NPC_SELL);
            }
            if (markt != null) return markt;
        }
        return null;
    }

    /** Der Wert aus Basar, Auktionshaus oder beim Händler - ohne den Pet-Boden */
    private static Value marketValue(String itemId, int multiplier, PriceMode shardMode, PriceMode otherMode) {
        BazaarPrice bazaar = freshOrStored(itemId);
        if (bazaar != null) {
            PriceMode mode = itemId.startsWith(SHARD_PREFIX) ? shardMode : otherMode;
            if (mode == null) mode = PriceMode.INSTANT_SELL;
            double price = bazaar.pick(mode, multiplier);
            // Eine Ware ohne Order auf der gewählten Seite fällt auf die andere zurück,
            // bevor sie als unbekannt gilt
            if (price <= 0) price = bazaar.pick(mode == PriceMode.SELL_ORDER ? PriceMode.INSTANT_SELL : PriceMode.SELL_ORDER, multiplier);
            if (price > 0) {
                Source source = mode == PriceMode.SELL_ORDER ? Source.BAZAAR_SELL_ORDER : Source.BAZAAR_INSTANT_SELL;
                return new Value(price * multiplier, itemId, source);
            }
        }

        Double bin = LOWEST_BIN.get(itemId);
        if (bin != null && bin > 0) return new Value(bin * multiplier, itemId, Source.LOWEST_BIN);

        // Zuletzt der Händler - genau wie in unitPrice, wo der Kasten seine Zahlen
        // holt. Ohne diese Zeile sah der Alarm Waren, die es weder im Basar noch in
        // einer Auktion gibt, als wertlos an und schwieg: Ein Old Leather Boot steht
        // in keiner Auktion, bringt beim Händler aber 100k - und war damit für den
        // Kasten sechsstellig und für den Alarm nichts
        double npc = ItemNames.npcSellPrice(itemId);
        if (npc > 0) return new Value(npc * multiplier, itemId, Source.NPC_SELL);

        return null;
    }

    /**
     * Der Bazaar-Preis einer Ware - lieber der frische als der gespeicherte.
     *
     * Liegt ein direkt bei Hypixel geholter Stand vor, zählt der: Er ist Sekunden
     * alt statt bis zu zehn Minuten. So bekommen alle Funktionen die schnelleren
     * Zahlen mit, ohne dass jede einzeln danach fragen müsste - der Rare Loot, der
     * Profit Tracker, die Handwerksrezepte.
     *
     * <p>Geholt wird dadurch nichts zusätzlich. {@link BazaarLive} läuft nur,
     * solange eines der Profit-Fenster offen ist; was hier ankommt, ist ein
     * Nebenprodukt davon. Fehlt es, gilt der gespeicherte Stand weiter - eine Zahl
     * von vor zehn Minuten ist besser als keine.
     */
    public static BazaarPrice bazaarPrice(String itemId) {
        return freshOrStored(itemId);
    }

    /**
     * Was ein Stück im Sofortkauf kostet: das günstigste Angebot des Basars ({@code buy_summary}); wo keines steht, der Mittelwert der Angebote. -1, wenn der Basar die Ware
     * nicht führt oder keine Zahl hat.
     */
    public static double instantBuyPrice(String itemId) {
        return instantBuyOf(freshOrStored(itemId));
    }

    /** Rein: das günstigste Angebot eines Basarpreises, oder -1 ohne Preis */
    static double instantBuyOf(BazaarPrice price) {
        return price != null && price.cheapestOffer() > 0 ? price.cheapestOffer() : -1;
    }

    private static BazaarPrice freshOrStored(String itemId) {
        long[] live = BazaarLive.priceOf(itemId);
        if (live != null && (live[0] > 0 || live[1] > 0)) {
            // live[0] ist der Sofortkauf, live[1] der Sofortverkauf. Was eine Sell
            // Order einbringt, ist derselbe Betrag wie ein Sofortkauf - dasselbe
            // offene Angebot, von der anderen Seite gesehen
            return combine(live, BazaarLive.cheapestOfferExact(itemId), BazaarLive.highestBidExact(itemId), BazaarLive.bidsOf(itemId));
        }
        return BAZAAR.get(itemId);
    }

    /**
     * Der Preis aus einem frisch geholten Stand: Sofortkauf ({@code live[0]}), Sofortverkauf ({@code live[1]}) und die Spitzen des
     * Auftragsbuchs, ungerundet, wo es sie gibt. Bis 2.4.16 standen an Stelle der Spitzen die Mittel - ein Auftrag knapp über dem billigsten
     * Angebot galt dann nicht als überboten, solange das Mittel darüber lag.
     */
    static BazaarPrice combine(long[] live, double offerExact, double bidExact) {
        return combine(live, offerExact, bidExact, null);
    }

    /** Wie {@link #combine(long[], double, double)}; mit den einzelnen Aufträgen kommt der Sofortverkauf ungerundet aus ihnen */
    static BazaarPrice combine(long[] live, double offerExact, double bidExact, BazaarBook bids) {
        double offer = offerExact > 0 ? offerExact : live[0];
        double bid = bidExact > 0 ? bidExact : live[1];
        return new BazaarPrice(bids == null ? live[1] : bids.top(), live[0], offer, bid, bids, live.length > 2 ? live[2] : -1L);
    }

    /** Der oberste Eintrag einer Seite des Auftragsbuchs, sonst der Rückfallwert */
    private static double ersterPreis(JsonObject product, String seite, double rueckfall) {
        com.google.gson.JsonArray liste = product.getAsJsonArray(seite);
        if (liste == null || liste.isEmpty() || !liste.get(0).isJsonObject()) return rueckfall;
        JsonObject erster = liste.get(0).getAsJsonObject();
        if (erster.get("pricePerUnit") == null) return rueckfall;
        double wert = erster.get("pricePerUnit").getAsDouble();
        return wert > 0 ? wert : rueckfall;
    }

    /**
     * Die Antwort der Basar-Schnittstelle: Der Sofortverkauf kommt aus den Kaufaufträgen ({@code sell_summary}, siehe {@link BazaarBook}); {@code quick_status.sellPrice} steht nur ein,
     * wo keine geliefert werden. {@code quick_status.buyPrice} bringt eine Verkaufsorder - so nennt es auch Skysofts Tooltip "Bazaar Sell Order".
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
            // Die Spitzen des Auftragsbuchs. Die Namen sind aus Sicht des Spielers
            // gewählt: buy_summary sind die Angebote, aus denen man kauft,
            // sell_summary die Aufträge, in die man verkauft
            double guenstigstes = ersterPreis(product, "buy_summary", sellOrder);
            double hoechster = ersterPreis(product, "sell_summary", instantSell);
            if (instantSell > 0 || sellOrder > 0) {
                // In sieben Tagen in die Kaufaufträge verkauft: sagt, ob ein Auftrag überhaupt bedient wird
                long weekSold = status.has("sellMovingWeek") ? status.get("sellMovingWeek").getAsLong() : -1L;
                out.put(id, new BazaarPrice(instantSell, sellOrder, guenstigstes, hoechster, bids, weekSold));
            }
        }
        return out;
    }

    /**
     * Eine flache Karte: Kennung auf Preis, 4.800 Einträge.
     *
     * Skyblocker liest dieselbe Antwort in eine Object2IntMap; mehr Struktur hat
     * sie nicht. Alles, was keine Zahl ist, wird übergangen.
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

    /** 1234567 wird zu "1.2m" - lesbar statt genau, so wie Hypixel es schreibt */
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
     * "5M", "500k", "1.2B", "1,000,000" oder eine blanke Zahl.
     *
     * Dieselbe Schreibweise, die Hypixel selbst verwendet - wer eine Schwelle
     * eintippt, soll sie nicht in Nullen ausschreiben müssen. Ungültig: 0.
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
