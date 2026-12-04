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
 * Der Basar handelt Waren wie Enchanted Diamonds, Buecher oder Shards; das
 * Auktionshaus alles andere, vom Hyperion bis zum Pet. Wer in keiner steht, hat
 * keinen Wert - nicht "null Coins", sondern unbekannt.
 *
 * Im Basar gibt es zwei Preise: was der Sofortverkauf gerade zahlt, und was eine
 * Verkaufsorder bringt, wenn man auf den Kaeufer wartet. Beim Ghost Shard liegen
 * 3,5k und 9k dazwischen. Welcher zaehlt, darf man getrennt fuer Shards und fuer
 * alle anderen Waren waehlen - Shards verkauft man anders als Enchanted Diamonds.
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

    /** Welcher Basarpreis zaehlt */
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
     * Die ersten beiden sind die gewichteten Mittel aus quick_status - richtig fuer
     * "jetzt kaufen" und "jetzt verkaufen", weil man sich dabei ohnehin durch mehrere
     * Auftraege arbeitet. Die letzten beiden sind die Spitzen des Auftragsbuchs, und
     * nur die zaehlen fuer einen eigenen Auftrag: Dort geht es allein darum, wen man
     * ueberbieten oder unterbieten muss.
     *
     * Die zwei koennen weit auseinanderliegen. Beim Gold Lotus standen 53.966 gegen
     * 555.555 - das Zwanzigfache.
     */
    public record BazaarPrice(double instantSell, double sellOrder,
                              double cheapestOffer, double highestBid) {

        /** Alte Form ohne Auftragsbuch: dann treten die Mittel an dessen Stelle */
        public BazaarPrice(double instantSell, double sellOrder) {
            this(instantSell, sellOrder, sellOrder, instantSell);
        }

        double pick(PriceMode mode) {
            return mode == PriceMode.SELL_ORDER ? sellOrder : instantSell;
        }
    }

    /** Derselbe Endpunkt, den zehn Mods dieses Profils nutzen - schluesselfrei */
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
     * Eine eigene Aufzaehlung neben {@link PriceMode}, weil der NPC-Verkauf nur dort
     * eine Rolle spielt: Enchanted Pumpkin steht in keinem Basar und in keiner
     * Auktion, der Haendler zahlt trotzdem. Die aelteren Kaesten sollen die dritte
     * Wahl nicht in ihrem Ausklappmenue stehen haben, wo sie nichts aendern wuerde.
     */
    public enum SellMode {
        INSTANT_SELL("Instant Sell"),
        SELL_ORDER("Sell Order"),
        NPC_SELL("NPC Sell"),
        /**
         * Ein selbst eingetragener Preis.
         *
         * Wo weder Basar noch Auktionshaus etwas hergeben - oder wo man es besser
         * weiss, weil man seine Ware ohnehin zu einem festen Kurs abgibt -, zaehlt
         * die eigene Zahl. Sie steht je Item in der Liste unter /shoki profit; hier
         * wird sie nicht aufgeloest, sondern vom Tracker vorher eingesetzt.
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
     * Was ein Stueck bringt, nach der gewaehlten Art - oder -1, wenn es dazu keine Zahl gibt.
     *
     * Reihenfolge: erst die gewaehlte Art, dann der Reihe nach die anderen. Wer eine
     * Verkaufsorder waehlt, bekommt bei einer Ware ohne Angebot den Sofortverkauf,
     * und wo der Basar gar nichts fuehrt, das Auktionshaus oder den Haendler. Ein
     * Fund ohne jeden Preis bleibt ohne Wert - das ist etwas anderes als null Coins.
     */
    /**
     * Der Preis je Stueck fuer die Zaehler - bei den beiden untersten Edelstein-Stufen
     * aus dem Fine-Preis gerechnet.
     *
     * Rough und Flawed sind auf dem Basar zu duenn gehandelt, um einen ehrlichen Kurs zu
     * haben: Ein einzelnes Angebot verschiebt sie, und das passiert dort staendig. Beim
     * Rough Sapphire standen 19,7 Coins im Sofortkauf, obwohl aus dem Fine-Preis 4,4
     * folgen; beim Rough Ruby ging es in die andere Richtung, 0,5 statt 3,4. Fine wird
     * dagegen in Mengen gehandelt, also kommt die Zahl von dort: 80 Flawed sind ein
     * Fine, 6.400 Rough sind eines.
     *
     * Gilt fuer den Geld-Zaehler und die Schacht-Bilanz. Wer selbst einen Preis
     * eingetragen hat, behaelt ihn - der geht allem vor.
     */
    public static double trackedUnitPrice(String itemId, SellMode mode) {
        double ausFine = gemFromFine(itemId, mode);
        if (ausFine > 0) return ausFine;

        double markt = unitPrice(SkyBlockItems.priceCandidates(itemId), mode);
        // Was George zahlt, bekommt man immer - ein Pet ist nie weniger wert
        return Math.max(markt, GeorgePrices.of(itemId));
    }

    /** Rough und Flawed aus dem Fine-Preis, oder -1 wenn das keine solche Kennung ist (oder es keinen Fine-Preis gibt) */
    public static double gemFromFine(String itemId, SellMode mode) {
        if (itemId == null) return -1;
        java.util.regex.Matcher m = LOW_GEM.matcher(itemId);
        if (!m.matches()) return -1;

        double fine = unitPrice(SkyBlockItems.priceCandidates("FINE_" + m.group(2) + "_GEM"), mode);
        return gemPerUnit(itemId, fine);
    }

    /**
     * Rein: Was ein Stueck Rough oder Flawed wert ist, wenn ein Fine {@code finePrice} kostet: bei Rough ein Sechstausendvierhundertstel, bei Flawed ein Achtzigstel. -1 bei jeder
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
    /** "Rough Ruby Gemstone", "Fine Topaz Gemstone": der Anzeigename, wenn das Stueck keine Kennung traegt */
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
                double price = chosen == SellMode.SELL_ORDER ? bazaar.sellOrder() : bazaar.instantSell();
                if (price <= 0) price = chosen == SellMode.SELL_ORDER ? bazaar.instantSell() : bazaar.sellOrder();
                if (price > 0) return price;
            }

            Double bin = LOWEST_BIN.get(itemId);
            if (bin != null && bin > 0) return bin;

            double npc = ItemNames.npcSellPrice(itemId);
            if (npc > 0) return npc;
        }
        return -1;
    }

    /** Ein aufgeloester Wert: Coins fuer den ganzen Stapel, und welche Kennung getroffen hat */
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
     * Basar die Kennung nicht fuehrt. Der Name ist der Teil nach {@code SHARD_}; die Daten gleichen ihn ohne Gross und Klein, Leerzeichen und Unterstriche ab (siehe
     * {@link ShardProfitData#normalize}), "END_STONE_PROTECTOR" und "Endstone Protector" sind dort derselbe.
     */
    static String shardIdFromData(String guessed, java.util.function.UnaryOperator<String> idOfName, java.util.function.Predicate<String> onBazaar) {
        if (guessed == null || !guessed.startsWith(SHARD_PREFIX) || guessed.length() <= SHARD_PREFIX.length()) return null;
        String known = idOfName.apply(guessed.substring(SHARD_PREFIX.length()));
        return known != null && !known.isEmpty() && onBazaar.test(known) ? known : null;
    }

    /** Einmal aufgeloeste Shard-Kennungen, damit der Abgleich nicht bei jedem Fang laeuft */
    private static final Map<String, String> shardAliases = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Die Kennung, unter der der Basar einen Shard wirklich fuehrt.
     *
     * Der Chat sagt "Wither Spectre", der Basar schreibt SHARD_WITHER_SPECTER. Aus dem
     * Namen laesst sich das nicht raten - aber die Produktliste des Basars kennt alle
     * 320 Shards. Gibt es die geratene Kennung dort nicht, gewinnt das Produkt mit
     * dem kleinsten Buchstabenabstand, sofern der hoechstens zwei betraegt. Ohne
     * Treffer bleibt es bei der geratenen Kennung.
     */
    public static String canonicalShard(String guessed) {
        if (guessed == null || !guessed.startsWith(SHARD_PREFIX)) return guessed;
        if (BAZAAR.get(guessed) != null) return guessed;

        // Erst die Shard-Daten: Sie wissen, wie der Basar einen Shard wirklich fuehrt, auch wenn der Name sich geaendert hat (Bogged ist dort SHARD_SEA_ARCHER, Loch Emperor SHARD_SEA_EMPEROR) -
        // das laesst sich aus dem Namen nicht raten, und der Buchstabenabstand unten findet es nicht. Nicht gemerkt: Die Daten koennen spaeter kommen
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

    /** Eine Zeile je Liste fuer den Diagnosebericht */
    public static List<String> statusLines() {
        return List.of(BAZAAR.status(), LOWEST_BIN.status(), ItemNames.FEED.status());
    }

    /**
     * Der Wert des ersten Kandidaten, den eine der Listen kennt.
     *
     * Aus einer Chatzeile lassen sich oft mehrere Kennungen ableiten - ein Buch
     * "Wise V" kann ENCHANTMENT_WISE_5 oder ENCHANTMENT_ULTIMATE_WISE_5 sein.
     * Genommen wird der erste, fuer den es einen Preis gibt. Keiner: null.
     *
     * @param shardMode welcher Basarpreis fuer SHARD_-Waren zaehlt
     * @param otherMode welcher Basarpreis fuer alle anderen Waren zaehlt
     */
    public static Value resolve(List<String> candidates, int amount, PriceMode shardMode, PriceMode otherMode) {
        if (candidates == null) return null;
        int multiplier = Math.max(1, amount);

        for (String candidate : candidates) {
            if (candidate == null) continue;
            String itemId = candidate.trim();
            if (itemId.isEmpty()) continue;

            Value markt = marketValue(itemId, multiplier, shardMode, otherMode);
            // Was George fuer ein Pet zahlt, ist der Boden: Steht im Auktionshaus gerade
            // weniger, ist das Pet trotzdem so viel wert - man gibt es eben bei ihm ab
            double george = GeorgePrices.of(itemId) * multiplier;
            if (george > 0 && (markt == null || george > markt.coins())) {
                return new Value(george, itemId, Source.NPC_SELL);
            }
            if (markt != null) return markt;
        }
        return null;
    }

    /** Der Wert aus Basar, Auktionshaus oder beim Haendler - ohne den Pet-Boden */
    private static Value marketValue(String itemId, int multiplier, PriceMode shardMode, PriceMode otherMode) {
        BazaarPrice bazaar = freshOrStored(itemId);
        if (bazaar != null) {
            PriceMode mode = itemId.startsWith(SHARD_PREFIX) ? shardMode : otherMode;
            if (mode == null) mode = PriceMode.INSTANT_SELL;
            double price = bazaar.pick(mode);
            // Eine Ware ohne Order auf der gewaehlten Seite faellt auf die andere zurueck,
            // bevor sie als unbekannt gilt
            if (price <= 0) price = bazaar.pick(mode == PriceMode.SELL_ORDER ? PriceMode.INSTANT_SELL : PriceMode.SELL_ORDER);
            if (price > 0) {
                Source source = mode == PriceMode.SELL_ORDER ? Source.BAZAAR_SELL_ORDER : Source.BAZAAR_INSTANT_SELL;
                return new Value(price * multiplier, itemId, source);
            }
        }

        Double bin = LOWEST_BIN.get(itemId);
        if (bin != null && bin > 0) return new Value(bin * multiplier, itemId, Source.LOWEST_BIN);

        // Zuletzt der Haendler - genau wie in unitPrice, wo der Kasten seine Zahlen
        // holt. Ohne diese Zeile sah der Alarm Waren, die es weder im Basar noch in
        // einer Auktion gibt, als wertlos an und schwieg: Ein Old Leather Boot steht
        // in keiner Auktion, bringt beim Haendler aber 100k - und war damit fuer den
        // Kasten sechsstellig und fuer den Alarm nichts
        double npc = ItemNames.npcSellPrice(itemId);
        if (npc > 0) return new Value(npc * multiplier, itemId, Source.NPC_SELL);

        return null;
    }

    /**
     * Der Bazaar-Preis einer Ware - lieber der frische als der gespeicherte.
     *
     * Liegt ein direkt bei Hypixel geholter Stand vor, zaehlt der: Er ist Sekunden
     * alt statt bis zu zehn Minuten. So bekommen alle Funktionen die schnelleren
     * Zahlen mit, ohne dass jede einzeln danach fragen muesste - der Rare Loot, der
     * Profit Tracker, die Handwerksrezepte.
     *
     * <p>Geholt wird dadurch nichts zusaetzlich. {@link BazaarLive} laeuft nur,
     * solange eines der Profit-Fenster offen ist; was hier ankommt, ist ein
     * Nebenprodukt davon. Fehlt es, gilt der gespeicherte Stand weiter - eine Zahl
     * von vor zehn Minuten ist besser als keine.
     */
    public static BazaarPrice bazaarPrice(String itemId) {
        return freshOrStored(itemId);
    }

    private static BazaarPrice freshOrStored(String itemId) {
        long[] live = BazaarLive.priceOf(itemId);
        if (live != null && (live[0] > 0 || live[1] > 0)) {
            // live[0] ist der Sofortkauf, live[1] der Sofortverkauf. Was eine Sell
            // Order einbringt, ist derselbe Betrag wie ein Sofortkauf - dasselbe
            // offene Angebot, von der anderen Seite gesehen
            return combine(live, BazaarLive.cheapestOfferExact(itemId), BazaarLive.highestBidExact(itemId));
        }
        return BAZAAR.get(itemId);
    }

    /**
     * Der Preis aus einem frisch geholten Stand: die beiden Mittel ({@code live[0]} Sofortkauf, {@code live[1]} Sofortverkauf) und die Spitzen des
     * Auftragsbuchs, ungerundet, wo es sie gibt. Bis 2.4.16 standen an Stelle der Spitzen die Mittel - ein Auftrag knapp ueber dem billigsten
     * Angebot galt dann nicht als ueberboten, solange das Mittel darueber lag.
     */
    static BazaarPrice combine(long[] live, double offerExact, double bidExact) {
        double offer = offerExact > 0 ? offerExact : live[0];
        double bid = bidExact > 0 ? bidExact : live[1];
        return new BazaarPrice(live[1], live[0], offer, bid);
    }

    /**
     * quick_status je Ware: sellPrice zahlt der Sofortverkauf, buyPrice bringt eine
     * Verkaufsorder - so nennt es auch Skysofts Tooltip "Bazaar Sell Order".
     */
    /** Der oberste Eintrag einer Seite des Auftragsbuchs, sonst der Rueckfallwert */
    private static double ersterPreis(JsonObject product, String seite, double rueckfall) {
        com.google.gson.JsonArray liste = product.getAsJsonArray(seite);
        if (liste == null || liste.isEmpty() || !liste.get(0).isJsonObject()) return rueckfall;
        JsonObject erster = liste.get(0).getAsJsonObject();
        if (erster.get("pricePerUnit") == null) return rueckfall;
        double wert = erster.get("pricePerUnit").getAsDouble();
        return wert > 0 ? wert : rueckfall;
    }

    private static Map<String, BazaarPrice> parseBazaar(JsonObject root) {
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

            double instantSell = status.has("sellPrice") ? status.get("sellPrice").getAsDouble() : 0;
            double sellOrder = status.has("buyPrice") ? status.get("buyPrice").getAsDouble() : 0;
            // Die Spitzen des Auftragsbuchs. Die Namen sind aus Sicht des Spielers
            // gewaehlt: buy_summary sind die Angebote, aus denen man kauft,
            // sell_summary die Auftraege, in die man verkauft
            double guenstigstes = ersterPreis(product, "buy_summary", sellOrder);
            double hoechster = ersterPreis(product, "sell_summary", instantSell);
            if (instantSell > 0 || sellOrder > 0) {
                out.put(id, new BazaarPrice(instantSell, sellOrder, guenstigstes, hoechster));
            }
        }
        return out;
    }

    /**
     * Eine flache Karte: Kennung auf Preis, 4.800 Eintraege.
     *
     * Skyblocker liest dieselbe Antwort in eine Object2IntMap; mehr Struktur hat
     * sie nicht. Alles, was keine Zahl ist, wird uebergangen.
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
     * eintippt, soll sie nicht in Nullen ausschreiben muessen. Ungueltig: 0.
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
