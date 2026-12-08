package com.shokiteufel.shokimod.util;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Was sich zu bauen lohnt - Handwerksrezepte, bewertet mit den Preisen von jetzt.
 *
 * <p>Geholt werden nur die Rezepte; die Preise führt die Mod längst selbst. Der
 * Bazaar und die Auktions-Tiefstpreise liegen in {@link ItemValue}, und beide sind
 * dort frischer als alles, was eine vorgerechnete Datei liefern könnte. Rezepte
 * dagegen ändern sich nur, wenn Hypixel etwas ändert - dreihundert Kilobyte, einmal
 * geholt und behalten.
 *
 * <p><b>Die zwei Fragen, die das Fenster beantwortet:</b> "Was kostet es, das hier zu
 * bauen, und was bringt es?" - und die andere Richtung: "Ich habe dieses Material,
 * was kann ich daraus bauen?" Deshalb sucht die Liste in beiden Richtungen: im
 * Ergebnis und in den Zutaten. Enchanted String wird in dreiundzwanzig Rezepten
 * gebraucht, und keines davon fände, wer nur nach Ergebnissen sucht.
 */
public final class CraftProfitData {

    private static final String URL =
            "https://raw.githubusercontent.com/shokiteufel/ShokiMod/data/craftrecipes.json";
    private static final String CACHE_FILE = "craftrecipes.json";
    /** Rezepte ändern sich selten - einmal am Tag nachsehen genügt */
    private static final long REFRESH_MILLIS = 6 * 60 * 60 * 1000L;
    private static final long RETRY_MILLIS = 5 * 60 * 1000L;
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final Gson GSON = new Gson();

    /** Eine Zutat: was und wie viel davon, dazu der Preis eines Stücks (0 = ohne Preis) */
    public record Part(String id, String name, int amount, long unit) {
    }

    /**
     * Ein Rezept mit dem, was es kostet und einbringt.
     *
     * Gerechnet wird beim Bauen der Zeile, nicht beim Anzeigen: Die Preise können
     * sich zwischen zwei Bildern ändern, und dann stünde in der Liste eine andere
     * Zahl, als die Reihung benutzt hat.
     */
    public record Row(String id, String name, int amount, List<Part> parts,
                      long cost, long revenue, boolean complete, String type, int seconds) {

        public long profit() {
            return revenue - cost;
        }

        /** Läuft das in der Forge? */
        public boolean forge() {
            return FORGE.equals(type);
        }

        /**
         * Was die Stunde Wartezeit einbringt.
         *
         * Die Zahl, auf die es in der Forge ankommt: Zehn Millionen in dreißig
         * Sekunden und zehn Millionen in fünfzig Stunden sind nicht dasselbe
         * Geschäft, und der bloße Gewinn sagt darüber nichts. Ohne Dauer gibt es
         * keine - was sofort fertig ist, hat keinen Stundenlohn, sondern einen Betrag.
         */
        public long profitPerHour() {
            return seconds <= 0 ? 0 : Math.round(profit() * 3600.0 / seconds);
        }

        /** "30s", "45min", "4.5h", "50h" */
        public String durationText() {
            if (seconds <= 0) return "";
            if (seconds < 60) return seconds + "s";
            if (seconds < 3600) return (seconds / 60) + "min";
            double stunden = seconds / 3600.0;
            return stunden == Math.floor(stunden)
                    ? (long) stunden + "h"
                    : String.format(Locale.ROOT, "%.1fh", stunden);
        }

        /** "3x Enchanted String, 1x Stick" */
        public String partsText() {
            StringBuilder out = new StringBuilder();
            for (Part p : parts) {
                if (out.length() > 0) out.append(", ");
                out.append(p.amount()).append("x ").append(p.name());
            }
            return out.toString();
        }

        /** "1x Grappling Hook" */
        public String yield() {
            return amount + "x " + name;
        }
    }

    /** Ein Rezept, wie es in der Datei steht */
    private record Recipe(String result, int amount, String[] ids, int[] counts,
                          String type, int seconds) {
    }

    /** Wie das Verzeichnis die Forge nennt */
    public static final String FORGE = "forge";

    /**
     * Welche Rezepte die Liste zeigt.
     *
     * Getrennt, weil es zwei verschiedene Fragen sind: Am Handwerkstisch steht man
     * einmal und hat es gleich; in der Forge legt man etwas hin und kommt Stunden
     * später wieder. Wer das eine sucht, will das andere nicht dazwischen haben.
     */
    public enum Kind {
        ALL("All"),
        CRAFT("Craft"),
        FORGE_ONLY("Forge"),
        BOOKS("Books");

        public final String label;

        Kind(String label) {
            this.label = label;
        }
    }

    private static volatile List<Recipe> recipes = List.of();
    private static volatile Map<String, String> names = Map.of();
    private static volatile String updated = "";
    private static volatile String key = "";
    private static final AtomicBoolean fetching = new AtomicBoolean(false);
    private static volatile long attemptedAt = 0L;
    private static volatile long succeededAt = 0L;
    private static volatile String lastError = null;
    private static volatile String origin = "nothing loaded";
    private static volatile boolean cacheRead = false;

    private CraftProfitData() {
    }

    public static boolean ready() {
        return !recipes.isEmpty();
    }

    public static int recipeCount() {
        return recipes.size();
    }

    /** Wie viele davon in der Forge laufen - für die Statuszeile */
    public static int forgeCount() {
        int n = 0;
        for (Recipe r : recipes) if (FORGE.equals(r.type())) n++;
        return n;
    }

    /**
     * Die Kennungen der Gegenstände, die sich am Handwerkstisch herstellen lassen (ohne die der Forge) - die Vorschläge hinter {@code /viewrecipe} (Chat > Tab
     * Complete). Leer, solange die Rezepte nicht geladen sind; das Laden beginnt mit diesem Aufruf.
     */
    public static List<String> craftableIds() {
        prefetch();
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (Recipe r : recipes) {
            if (!FORGE.equals(r.type())) out.add(r.result());
        }
        return new ArrayList<>(out);
    }

    /** Der lesbare Name zu einer Kennung, oder die Kennung selbst */
    public static String nameOf(String id) {
        String n = names.get(id);
        return n == null || n.isBlank() ? pretty(id) : n;
    }

    /** "ENCHANTED_STRING" liest sich zur Not als "Enchanted String" */
    private static String pretty(String id) {
        String[] worte = id.toLowerCase(Locale.ROOT).split("_");
        StringBuilder out = new StringBuilder();
        for (String w : worte) {
            if (w.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return out.toString();
    }

    /**
     * Die Rezepte, die zur Suche passen - fertig gerechnet und gereiht.
     *
     * @param search       muss im Ergebnis oder in einer Zutat vorkommen; leer heißt alle
     * @param inputsOnly   nur in den Zutaten suchen, nicht im Ergebnis
     * @param instantBuy   Material sofort kaufen statt per Buy Order
     * @param instantSell  Ergebnis sofort verkaufen statt per Sell Order
     * @param onlyGain     nur was etwas abwirft
     */
    public static List<Row> select(String search, boolean instantBuy,
                                   boolean instantSell, boolean sellToBazaar,
                                   boolean onlyGain, int limit) {
        return select(search, instantBuy, instantSell, sellToBazaar, onlyGain,
                Kind.ALL, false, 0, limit);
    }

    /**
     * Dasselbe, mit Forge.
     *
     * @param kind        welche Rezeptart die Liste zeigt
     * @param perHour     nach Gewinn je Stunde reihen statt nach Gewinn
     * @param quickForge  um wie viel Prozent die eigene Forge schneller ist
     */
    public static List<Row> select(String search, boolean instantBuy,
                                   boolean instantSell, boolean sellToBazaar,
                                   boolean onlyGain, Kind kind, boolean perHour,
                                   int quickForge, int limit) {
        prefetch();
        String suche = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<Row> out = new ArrayList<>(Math.min(limit, 256));

        // Bücher stehen in keinem Rezept und werden deshalb eigens gerechnet - vor dem
        // Blick auf die Rezeptliste, denn sie brauchen sie nicht. Sie hängen allein am
        // Basar, und solange der steht, soll der Reiter etwas zeigen statt leer zu sein,
        // nur weil die Baupläne gerade nicht geladen sind.
        //
        // Sie gehören nur dazu, wenn auf dem Basar verkauft wird - im Auktionshaus
        // handelt niemand einzelne Bücher auf Stufe fünf
        if (sellToBazaar && (kind == Kind.ALL || kind == Kind.BOOKS)) {
            out.addAll(bookRows(suche, instantBuy, instantSell, onlyGain));
        }
        if (!ready()) {
            out.sort(Comparator.comparingLong(Row::profit).reversed());
            return out.size() > limit ? out.subList(0, limit) : out;
        }

        int schneller = Math.clamp(quickForge, 0, 90);
        for (Recipe r : recipes) {
            if (kind == Kind.BOOKS) break;
            if (kind == Kind.FORGE_ONLY && !FORGE.equals(r.type())) continue;
            if (kind == Kind.CRAFT && FORGE.equals(r.type())) continue;
            if (!suche.isEmpty() && !matches(r, suche)) continue;
            // Der Verkaufsort wählt aus, nicht nur den Preis: Wer auf den Bazaar
            // schaut, will keine Rezepte sehen, die sich dort gar nicht loswerden
            // lassen - und umgekehrt
            if (!tradableAt(r.result(), sellToBazaar)) continue;

            long kosten = 0;
            boolean vollstaendig = true;
            List<Part> teile = new ArrayList<>(r.ids().length);
            for (int i = 0; i < r.ids().length; i++) {
                String id = r.ids()[i];
                int menge = r.counts()[i];
                long stueck = buy(id, instantBuy, menge).unit();
                teile.add(new Part(id, nameOf(id), menge, Math.max(0L, stueck)));
                // Ohne Preis lässt sich die Fusion nicht bewerten. Sie fällt nicht
                // weg - man will sie ja trotzdem sehen -, aber ihre Zahl ist dann
                // keine, und das muss dranstehen
                if (stueck <= 0) {
                    vollstaendig = false;
                } else {
                    kosten += stueck * (long) menge;
                }
            }
            long erloes = sellPrice(r.result(), instantSell, sellToBazaar) * (long) r.amount();
            if (erloes <= 0) vollstaendig = false;
            if (onlyGain && (!vollstaendig || erloes - kosten <= 0)) continue;

            // Die eigene Forge läuft schneller, wenn der Perk sitzt. Gerechnet wird
            // hier und nicht beim Anzeigen, damit die Reihung nach Stundenlohn
            // dieselbe Zahl benutzt, die in der Zeile steht
            int dauer = r.seconds() <= 0 ? 0
                    : Math.max(1, Math.round(r.seconds() * (100 - schneller) / 100f));
            out.add(new Row(r.result(), nameOf(r.result()), r.amount(),
                    List.copyOf(teile), kosten, erloes, vollstaendig, r.type(), dauer));
        }

        // Was sich nicht bewerten lässt, nach hinten - sonst stünde eine Zeile ohne
        // Preise oben, nur weil ihre Kosten mangels Zahlen bei null liegen
        out.sort((a, b) -> {
            if (a.complete() != b.complete()) return a.complete() ? -1 : 1;
            if (perHour) {
                // Was sofort fertig ist, hat keinen Stundenlohn - diese Zeilen stehen
                // hinten und untereinander wieder nach ihrem Gewinn. Sie gegen einen
                // Stundenlohn zu stellen wäre ein Vergleich zweier Dinge, die keine
                // gemeinsame Einheit haben
                boolean aDauer = a.seconds() > 0;
                boolean bDauer = b.seconds() > 0;
                if (aDauer != bDauer) return aDauer ? -1 : 1;
                if (aDauer) return Long.compare(b.profitPerHour(), a.profitPerHour());
            }
            return Long.compare(b.profit(), a.profit());
        });
        return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
    }

    /**
     * Lässt sich das überhaupt dort verkaufen?
     *
     * Der Bazaar führt seine Waren in einer festen Liste; was nicht darin steht,
     * geht nur über das Auktionshaus - und was dort keinen Tiefstpreis hat, wird
     * gerade nicht angeboten.
     */
    /** Wie die Buch-Zeilen heißen - sie stammen aus keinem Rezept */
    public static final String BOOK = "book";
    /** Zwei gleiche Bücher ergeben eines eine Stufe höher: 2 hoch 4 für den Weg von 1 auf 5 */
    private static final int BOOKS_PER_FIVE = 16;

    /**
     * Was das Hochlegen von Büchern einbringt - immer von Stufe eins auf fünf.
     *
     * Bücher stehen in keinem Rezept: Zusammengelegt werden sie am Amboss, und zwei
     * gleiche ergeben eines eine Stufe höher. Von eins auf fünf sind das vier
     * Verdopplungen, also sechzehn Stück - und es kostet weder Münzen noch Erfahrung.
     *
     * Nur Stufe fünf, keine Zwischenstufen (Vorgabe ShokiTeufel, 04.10.2026). Auf zwei,
     * drei und vier wird kaum gehandelt, und wo wenig gehandelt wird, steht im Basar ein
     * Preis, der von einem einzigen Angebot kommt. Eine Zeile mit so einer Zahl sieht aus
     * wie ein Geschäft und ist keines.
     *
     * Die Steuer wird abgezogen, anders als bei den Rezepten daneben. Beim Buchhandel ist
     * sie kein Rundungsfehler: Man kauft sechzehn und verkauft eines, die Spanne liegt oft
     * bei einem Zehntel, und davon ist die Steuer ein Achtel.
     */
    private static List<Row> bookRows(String suche, boolean instantBuy, boolean instantSell,
                                      boolean onlyGain) {
        double steuer = ModConfig.INSTANCE.inventory.bazaarAuction.flips.tax.percent;
        List<Row> out = new ArrayList<>();
        for (String eins : BazaarLive.ids()) {
            if (!eins.startsWith("ENCHANTMENT_") || !eins.endsWith("_1")) continue;
            String fuenf = eins.substring(0, eins.length() - 1) + "5";
            if (BazaarLive.priceOf(fuenf) == null) continue;

            // Nicht über nameOf: Die Namensliste kommt aus der Rezeptdatei, und die
            // kennt keine Bücher - dort stünde "Enchantment Ultimate Chimera 5".
            // readableName macht daraus "Chimera 5", so wie es auch im Kasten steht
            String name = SkyBlockItems.readableName(fuenf);
            String teilName = SkyBlockItems.readableName(eins);
            if (!suche.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(suche)
                    && !teilName.toLowerCase(Locale.ROOT).contains(suche)) continue;

            long stueck = buy(eins, instantBuy, BOOKS_PER_FIVE).unit();
            long verkauf = sellPrice(fuenf, instantSell, true);
            boolean vollstaendig = stueck > 0 && verkauf > 0;
            long kosten = stueck * BOOKS_PER_FIVE;
            long erloes = Math.round(verkauf * (1.0 - steuer / 100.0));
            if (onlyGain && (!vollstaendig || erloes - kosten <= 0)) continue;

            out.add(new Row(fuenf, name, 1,
                    List.of(new Part(eins, teilName, BOOKS_PER_FIVE, Math.max(0L, stueck))),
                    kosten, erloes, vollstaendig, BOOK, 0));
        }
        return out;
    }

    private static boolean tradableAt(String id, boolean bazaar) {
        if (bazaar) {
            if (BazaarLive.priceOf(id) != null) return true;
            return ItemValue.BAZAAR.get(id) != null;
        }
        Double bin = ItemValue.LOWEST_BIN.get(id);
        return bin != null && bin > 0;
    }

    private static boolean matches(Recipe r, String suche) {
        for (String id : r.ids()) {
            if (nameOf(id).toLowerCase(Locale.ROOT).contains(suche)) return true;
        }
        return nameOf(r.result()).toLowerCase(Locale.ROOT).contains(suche);
    }

    /**
     * Was ein Stück kostet.
     *
     * Die Bazaar-Zahlen heißen nach der Verkaufsrichtung, meinen aber beide
     * Richtungen: Was eine Sell Order einbringt, ist genau das, was ein Sofortkauf
     * kostet - es ist dasselbe offene Angebot, von der anderen Seite gesehen. Für
     * alles ohne Bazaar bleibt der Tiefstpreis im Auktionshaus.
     */
    public static long buyPrice(String id, boolean instant) {
        long[] live = BazaarLive.priceOf(id);
        if (live != null) {
            // Sofortkauf: das gewichtete Mittel, denn man arbeitet sich durch mehrere
            // Angebote. Kaufauftrag: den höchsten offenen Auftrag, denn genau den muss
            // man überbieten, damit der eigene überhaupt an die Reihe kommt
            long wert = instant ? live[0] : BazaarLive.highestBid(id);
            if (wert > 0) return wert;
            // Sucht gerade niemand, gibt es nichts zu überbieten - dann bleibt das
            // Mittel als grobe Auskunft, statt gar keine zu haben
            if (!instant && live[1] > 0) return live[1];
        }
        ItemValue.BazaarPrice bazaar = ItemValue.BAZAAR.get(id);
        if (bazaar != null) {
            // Dieselbe Regel wie oben: sofort das Mittel, per Auftrag die Spitze
            double wert = instant ? bazaar.sellOrder() : bazaar.highestBid();
            if (wert > 0) return Math.round(wert);
        }
        Double bin = ItemValue.LOWEST_BIN.get(id);
        return bin != null && bin > 0 ? Math.round(bin) : 0;
    }

    /**
     * Was ein Stück kostet, wenn man {@code amount} Stück braucht: Sofortkauf wie {@link #buyPrice}; beim Kaufauftrag zählt dieser nur, wenn auch jemand in die Aufträge verkauft
     * ({@link BuyOrderPrice}).
     */
    public static BuyOrderPrice.Price buy(String id, boolean instant, long amount) {
        if (instant) return new BuyOrderPrice.Price(buyPrice(id, true), BuyOrderPrice.Via.MARKET);
        return BuyOrderPrice.of(id, amount, LIVE_MARKET);
    }

    private static final BuyOrderPrice.Market LIVE_MARKET = new BuyOrderPrice.Market() {
        @Override
        public long bid(String id) {
            return buyPrice(id, false);
        }

        @Override
        public long offer(String id) {
            // Nur Basar-Ware hat eine Wochenmenge - was hier gefragt wird, steht also dort
            return buyPrice(id, true);
        }

        @Override
        public long weekSold(String id) {
            long[] live = BazaarLive.priceOf(id);
            if (live != null && live.length > 2) return live[2];
            ItemValue.BazaarPrice bazaar = ItemValue.BAZAAR.get(id);
            return bazaar == null ? -1L : bazaar.weekSold();
        }

        @Override
        public List<BuyOrderPrice.Craft> crafts(String id) {
            return craftsFor(id);
        }
    };

    /** Die Rezepte des Handwerkstisches nach ihrem Ergebnis, aus der zuletzt gesehenen Liste gebaut */
    private static volatile List<Recipe> indexed = null;
    private static volatile Map<String, List<BuyOrderPrice.Craft>> craftIndex = Map.of();

    private static List<BuyOrderPrice.Craft> craftsFor(String id) {
        List<Recipe> current = recipes;
        if (current != indexed) {
            Map<String, List<BuyOrderPrice.Craft>> built = new HashMap<>();
            for (Recipe r : current) {
                // Die Forge braucht Stunden - das ist kein Ersatz für einen Kauf
                if (FORGE.equals(r.type())) continue;
                built.computeIfAbsent(r.result(), k -> new ArrayList<>(1)).add(new BuyOrderPrice.Craft(r.ids(), r.counts(), r.amount()));
            }
            craftIndex = built;
            indexed = current;
        }
        return craftIndex.getOrDefault(id, List.of());
    }

    /**
     * Was ein Stück einbringt - an dem Ort, den der Betrachter gewählt hat.
     *
     * Bazaar und Auktionshaus sind zwei verschiedene Märkte, und die Preise gehen
     * weit auseinander. Was im Bazaar zu Tausenden gehandelt wird, bringt im
     * Auktionshaus mitunter das Doppelte - dafür einzeln und mit Wartezeit. Welcher
     * Weg gemeint ist, kann nur der Spieler wissen.
     *
     * Gefragt wird nur am gewählten Ort. Früher wurde am anderen nachgeschlagen,
     * wenn dort nichts stand - das ergab Zeilen, die im Bazaar standen und sich dort
     * nicht verkaufen liessen. Die Auswahl sortiert sie jetzt vorher aus.
     */
    private static long sellPrice(String id, boolean instant, boolean bazaarFirst) {
        if (bazaarFirst) {
            long[] live = BazaarLive.priceOf(id);
            if (live != null) {
                // Sofortverkauf: das gewichtete Mittel. Verkaufsorder: das günstigste
                // offene Angebot, denn das muss man unterbieten
                long wert = instant ? live[1] : BazaarLive.cheapestOffer(id);
                if (wert > 0) return wert;
                if (!instant && live[0] > 0) return live[0];
            }
            ItemValue.BazaarPrice bazaar = ItemValue.BAZAAR.get(id);
            if (bazaar != null) {
                double wert = instant ? bazaar.instantSell() : bazaar.cheapestOffer();
                if (wert > 0) return Math.round(wert);
            }
            return 0;
        }
        Double bin = ItemValue.LOWEST_BIN.get(id);
        return bin != null && bin > 0 ? Math.round(bin) : 0;
    }

    /** Holt nach, wenn der Stand alt genug ist */
    public static void prefetch() {
        if (!cacheRead) {
            cacheRead = true;
            readCache();
        }
        // Die Preise kommen von woanders - die hier anzustoßen gehört trotzdem
        // hierher, sonst steht das Fenster beim ersten Öffnen ohne Zahlen da
        ItemValue.prefetch();
        long now = System.currentTimeMillis();
        if (now - attemptedAt < (ready() ? REFRESH_MILLIS : RETRY_MILLIS)) return;
        if (!fetching.compareAndSet(false, true)) return;

        attemptedAt = now;
        Thread worker = new Thread(CraftProfitData::fetch, "ShokiMod craft recipes");
        worker.setDaemon(true);
        worker.start();
    }

    /** Eine Zeile für den Diagnosebericht */
    public static String status() {
        StringBuilder out = new StringBuilder("craft recipes: ");
        if (!ready()) {
            out.append("EMPTY");
        } else {
            out.append(recipes.size()).append(" recipes (").append(forgeCount())
               .append(" forge), ").append(names.size())
               .append(" names from ").append(origin)
               .append(", built ").append(updated).append(" (").append(key).append(")");
        }
        if (succeededAt > 0) out.append(", last success ").append(ago(succeededAt));
        if (lastError != null) out.append(", last error: ").append(lastError);
        return out.toString();
    }

    private static String ago(long at) {
        long seconds = Math.max(0, (System.currentTimeMillis() - at) / 1000L);
        if (seconds < 60) return seconds + "s ago";
        if (seconds < 3600) return (seconds / 60) + "min ago";
        return (seconds / 3600) + "h ago";
    }

    private static void fetch() {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(URL))
                    .header("User-Agent", "ShokiMod")
                    .timeout(TIMEOUT)
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                fail("HTTP " + response.statusCode());
                return;
            }
            if (parse(response.body(), "network")) {
                succeededAt = System.currentTimeMillis();
                lastError = null;
                writeCache(response.body());
            } else {
                fail("no usable recipes in the answer");
            }
        } catch (IOException | RuntimeException e) {
            fail(e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            fetching.set(false);
        }
    }

    private static void fail(String reason) {
        lastError = reason;
        ShokiMod.LOGGER.warn("[ShokiMod] Could not load craft recipes: {}", reason);
    }

    private static boolean parse(String body, String from) {
        JsonObject root = GSON.fromJson(body, JsonObject.class);
        if (root == null) return false;
        JsonObject liste = root.getAsJsonObject("rezepte");
        if (liste == null || liste.isEmpty()) return false;

        Map<String, String> gefundeneNamen = new HashMap<>();
        JsonObject namenBlock = root.getAsJsonObject("namen");
        if (namenBlock != null) {
            for (String id : namenBlock.keySet()) {
                JsonElement e = namenBlock.get(id);
                if (e != null && !e.isJsonNull()) gefundeneNamen.put(id, e.getAsString());
            }
        }

        List<Recipe> gelesen = new ArrayList<>(3000);
        for (String ergebnis : liste.keySet()) {
            for (JsonElement element : liste.getAsJsonArray(ergebnis)) {
                if (!element.isJsonObject()) continue;
                JsonObject r = element.getAsJsonObject();
                JsonObject zutaten = r.getAsJsonObject("z");
                if (zutaten == null || zutaten.isEmpty()) continue;
                int menge = r.get("c") == null ? 1 : r.get("c").getAsInt();
                if (menge <= 0) continue;

                String[] ids = new String[zutaten.size()];
                int[] counts = new int[zutaten.size()];
                int i = 0;
                for (String zutat : zutaten.keySet()) {
                    ids[i] = zutat;
                    counts[i] = zutaten.get(zutat).getAsInt();
                    i++;
                }
                JsonElement art = r.get("a");
                JsonElement dauer = r.get("d");
                gelesen.add(new Recipe(ergebnis, menge, ids, counts,
                        art == null || art.isJsonNull() ? "crafting" : art.getAsString(),
                        dauer == null || dauer.isJsonNull() ? 0 : dauer.getAsInt()));
            }
        }
        if (gelesen.isEmpty()) return false;

        recipes = List.copyOf(gelesen);
        names = Map.copyOf(gefundeneNamen);
        updated = root.get("aktualisiert") == null ? "" : root.get("aktualisiert").getAsString();
        key = root.get("kennung") == null ? "" : root.get("kennung").getAsString();
        origin = from;
        return true;
    }

    private static Path cachePath() {
        return net.fabricmc.loader.api.FabricLoader.getInstance()
                .getConfigDir().resolve("shokimod").resolve(CACHE_FILE);
    }

    private static void readCache() {
        try {
            Path path = cachePath();
            if (!Files.isRegularFile(path)) return;
            parse(Files.readString(path, StandardCharsets.UTF_8), "disk");
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not read cached recipes: {}", e.toString());
        }
    }

    private static void writeCache(String body) {
        try {
            Path path = cachePath();
            Files.createDirectories(path.getParent());
            Files.writeString(path, body, StandardCharsets.UTF_8);
        } catch (IOException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not cache recipes: {}", e.toString());
        }
    }
}
