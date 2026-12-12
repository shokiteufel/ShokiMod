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
 * What is worth building - crafting recipes, valued with the prices of right now.
 *
 * <p>Only the recipes are fetched; the mod has been keeping the prices itself for a long time. The
 * Bazaar and the lowest auction prices are in {@link ItemValue}, and both are
 * fresher there than anything a precomputed file could deliver. Recipes,
 * on the other hand, only change when Hypixel changes something - three hundred kilobytes, fetched
 * once and kept.
 *
 * <p><b>The two questions the screen answers:</b> "What does it cost to build this,
 * and what does it bring?" - and the other direction: "I have this material,
 * what can I build from it?" That is why the list searches in both directions: in the
 * result and in the ingredients. Enchanted String is needed in twenty-three recipes,
 * and whoever only searches by results would find none of them.
 */
public final class CraftProfitData {

    private static final String URL =
            "https://raw.githubusercontent.com/shokiteufel/ShokiMod/data/craftrecipes.json";
    private static final String CACHE_FILE = "craftrecipes.json";
    /** Recipes rarely change - checking once a day is enough */
    private static final long REFRESH_MILLIS = 6 * 60 * 60 * 1000L;
    private static final long RETRY_MILLIS = 5 * 60 * 1000L;
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final Gson GSON = new Gson();

    /** An ingredient: what and how much of it, plus the price of one piece (0 = without price) */
    public record Part(String id, String name, int amount, long unit) {
    }

    /**
     * A recipe with what it costs and brings in.
     *
     * The calculation happens when the line is built, not when it is displayed: the prices can
     * change between two frames, and then the list would show a different
     * number from the one the ranking used.
     */
    public record Row(String id, String name, int amount, List<Part> parts,
                      long cost, long revenue, boolean complete, String type, int seconds) {

        public long profit() {
            return revenue - cost;
        }

        /** Does this run in the Forge? */
        public boolean forge() {
            return FORGE.equals(type);
        }

        /**
         * What an hour of waiting time brings in.
         *
         * The number that matters in the Forge: ten million in thirty
         * seconds and ten million in fifty hours are not the same
         * business, and the bare profit says nothing about that. Without a duration there is
         * none - what is finished instantly has no hourly wage, but an amount.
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

    /** A recipe as it appears in the file */
    private record Recipe(String result, int amount, String[] ids, int[] counts,
                          String type, int seconds) {
    }

    /** What the directory calls the Forge */
    public static final String FORGE = "forge";

    /**
     * Which recipes the list shows.
     *
     * Separate, because these are two different questions: at the crafting table you stand
     * once and have it right away; in the Forge you put something in and come back hours
     * later. Whoever is looking for one does not want the other in between.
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

    /** How many of them run in the Forge - for the status line */
    public static int forgeCount() {
        int n = 0;
        for (Recipe r : recipes) if (FORGE.equals(r.type())) n++;
        return n;
    }

    /**
     * The IDs of the items that can be crafted at the crafting table (without those of the Forge) - the suggestions behind {@code /viewrecipe} (Chat > Tab
     * Complete). Empty as long as the recipes are not loaded; loading starts with this call.
     */
    public static List<String> craftableIds() {
        prefetch();
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (Recipe r : recipes) {
            if (!FORGE.equals(r.type())) out.add(r.result());
        }
        return new ArrayList<>(out);
    }

    /** The readable name for an ID, or the ID itself */
    public static String nameOf(String id) {
        String n = names.get(id);
        return n == null || n.isBlank() ? pretty(id) : n;
    }

    /** "ENCHANTED_STRING" reads, if need be, as "Enchanted String" */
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
     * The recipes matching the search - fully calculated and ranked.
     *
     * @param search       must occur in the result or in an ingredient; empty means all
     * @param inputsOnly   search only in the ingredients, not in the result
     * @param instantBuy   buy material instantly instead of via Buy Order
     * @param instantSell  sell result instantly instead of via Sell Order
     * @param onlyGain     only what yields something
     */
    public static List<Row> select(String search, boolean instantBuy,
                                   boolean instantSell, boolean sellToBazaar,
                                   boolean onlyGain, int limit) {
        return select(search, instantBuy, instantSell, sellToBazaar, onlyGain,
                Kind.ALL, false, 0, limit);
    }

    /**
     * The same, with Forge.
     *
     * @param kind        which kind of recipe the list shows
     * @param perHour     rank by profit per hour instead of by profit
     * @param quickForge  by what percentage your own Forge is faster
     */
    public static List<Row> select(String search, boolean instantBuy,
                                   boolean instantSell, boolean sellToBazaar,
                                   boolean onlyGain, Kind kind, boolean perHour,
                                   int quickForge, int limit) {
        prefetch();
        String suche = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<Row> out = new ArrayList<>(Math.min(limit, 256));

        // Books are in no recipe and are therefore calculated separately - before
        // looking at the recipe list, because they do not need it. They depend only on the
        // Bazaar, and as long as that is available, the tab should show something instead of being empty
        // just because the recipes are not loaded at the moment.
        //
        // They only belong to it if selling happens on the Bazaar - in the Auction House
        // nobody trades individual level five books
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
            // The place of sale selects, not just the price: whoever looks at the
            // Bazaar does not want to see recipes that cannot be gotten rid of there
            // - and vice versa
            if (!tradableAt(r.result(), sellToBazaar)) continue;

            long kosten = 0;
            boolean vollstaendig = true;
            List<Part> teile = new ArrayList<>(r.ids().length);
            for (int i = 0; i < r.ids().length; i++) {
                String id = r.ids()[i];
                int menge = r.counts()[i];
                long stueck = buy(id, instantBuy, menge).unit();
                teile.add(new Part(id, nameOf(id), menge, Math.max(0L, stueck)));
                // Without a price the fusion cannot be valued. It is not dropped
                // - you want to see it anyway - but its number is then
                // not one, and that has to be stated
                if (stueck <= 0) {
                    vollstaendig = false;
                } else {
                    kosten += stueck * (long) menge;
                }
            }
            long erloes = sellPrice(r.result(), instantSell, sellToBazaar) * (long) r.amount();
            if (erloes <= 0) vollstaendig = false;
            if (onlyGain && (!vollstaendig || erloes - kosten <= 0)) continue;

            // Your own Forge runs faster if the perk is in place. This is calculated
            // here and not at display time, so that the ranking by hourly wage uses the same
            // number that is in the line
            int dauer = r.seconds() <= 0 ? 0
                    : Math.max(1, Math.round(r.seconds() * (100 - schneller) / 100f));
            out.add(new Row(r.result(), nameOf(r.result()), r.amount(),
                    List.copyOf(teile), kosten, erloes, vollstaendig, r.type(), dauer));
        }

        // What cannot be valued goes to the back - otherwise a line without
        // prices would be at the top just because its costs are zero for lack of numbers
        out.sort((a, b) -> {
            if (a.complete() != b.complete()) return a.complete() ? -1 : 1;
            if (perHour) {
                // What is finished instantly has no hourly wage - these lines are
                // at the back and among themselves again by their profit. Putting them against an
                // hourly wage would be a comparison of two things that have no
                // common unit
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
     * Can this be sold there at all?
     *
     * The Bazaar keeps its products in a fixed list; what is not in it
     * can only go through the Auction House - and what has no lowest price there is
     * currently not being offered.
     */
    /** What the book lines are called - they come from no recipe */
    public static final String BOOK = "book";
    /** Two identical books yield one a level higher: 2 to the power of 4 for the way from 1 to 5 */
    private static final int BOOKS_PER_FIVE = 16;

    /**
     * What leveling up books brings in - always from level one to five.
     *
     * Books are in no recipe: they are combined at the anvil, and two
     * identical ones yield one a level higher. From one to five these are four
     * doublings, so sixteen pieces - and it costs neither coins nor experience.
     *
     * Only level five, no intermediate levels (specified by ShokiTeufel, 04.10.2026). Two,
     * three and four are hardly traded, and where little is traded, the Bazaar shows a
     * price that comes from a single offer. A line with such a number looks
     * like a deal and is none.
     *
     * The tax is deducted, unlike with the recipes next to it. In the book trade
     * it is no rounding error: you buy sixteen and sell one, the spread is often
     * around a tenth, and the tax is an eighth of that.
     */
    private static List<Row> bookRows(String suche, boolean instantBuy, boolean instantSell,
                                      boolean onlyGain) {
        double steuer = ModConfig.INSTANCE.inventory.bazaarAuction.flips.tax.percent;
        List<Row> out = new ArrayList<>();
        for (String eins : BazaarLive.ids()) {
            if (!eins.startsWith("ENCHANTMENT_") || !eins.endsWith("_1")) continue;
            String fuenf = eins.substring(0, eins.length() - 1) + "5";
            if (BazaarLive.priceOf(fuenf) == null) continue;

            // Not via nameOf: the name list comes from the recipe file, and that
            // knows no books - there it would say "Enchantment Ultimate Chimera 5".
            // readableName turns it into "Chimera 5", just as it appears in the box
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
     * What one piece costs.
     *
     * The Bazaar numbers are named after the selling direction, but they mean both
     * directions: what a sell order brings in is exactly what an instant buy
     * costs - it is the same open offer, seen from the other side. For
     * everything without Bazaar, the lowest price in the Auction House remains.
     */
    public static long buyPrice(String id, boolean instant) {
        long[] live = BazaarLive.priceOf(id);
        if (live != null) {
            // Instant buy: the weighted average, because you work your way through several
            // offers. Buy order: the highest open order, because that is exactly the one you
            // have to outbid for your own to get its turn at all
            long wert = instant ? live[0] : BazaarLive.highestBid(id);
            if (wert > 0) return wert;
            // If nobody is looking right now, there is nothing to outbid - then the
            // average remains as a rough indication instead of having none at all
            if (!instant && live[1] > 0) return live[1];
        }
        ItemValue.BazaarPrice bazaar = ItemValue.BAZAAR.get(id);
        if (bazaar != null) {
            // Same rule as above: instantly the average, via order the top
            double wert = instant ? bazaar.sellOrder() : bazaar.highestBid();
            if (wert > 0) return Math.round(wert);
        }
        Double bin = ItemValue.LOWEST_BIN.get(id);
        return bin != null && bin > 0 ? Math.round(bin) : 0;
    }

    /**
     * What one piece costs if you need {@code amount} pieces: instant buy like {@link #buyPrice}; for the buy order, it only counts if someone also sells into the orders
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
            // Only Bazaar products have a weekly amount - so what is asked for here is there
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

    /** The crafting table recipes by their result, built from the last seen list */
    private static volatile List<Recipe> indexed = null;
    private static volatile Map<String, List<BuyOrderPrice.Craft>> craftIndex = Map.of();

    private static List<BuyOrderPrice.Craft> craftsFor(String id) {
        List<Recipe> current = recipes;
        if (current != indexed) {
            Map<String, List<BuyOrderPrice.Craft>> built = new HashMap<>();
            for (Recipe r : current) {
                // The Forge takes hours - that is no substitute for a purchase
                if (FORGE.equals(r.type())) continue;
                built.computeIfAbsent(r.result(), k -> new ArrayList<>(1)).add(new BuyOrderPrice.Craft(r.ids(), r.counts(), r.amount()));
            }
            craftIndex = built;
            indexed = current;
        }
        return craftIndex.getOrDefault(id, List.of());
    }

    /**
     * What one piece brings in - at the place the viewer has chosen.
     *
     * Bazaar and Auction House are two different markets, and the prices diverge
     * widely. What is traded by the thousands on the Bazaar sometimes brings double
     * in the Auction House - but individually and with waiting time. Which
     * way is meant only the player can know.
     *
     * Only the chosen place is asked. Previously the other one was looked up
     * when there was nothing there - that produced lines that stood in the Bazaar view and could not
     * be sold there. The selection now sorts them out beforehand.
     */
    private static long sellPrice(String id, boolean instant, boolean bazaarFirst) {
        if (bazaarFirst) {
            long[] live = BazaarLive.priceOf(id);
            if (live != null) {
                // Instant sell: the weighted average. Sell order: the cheapest
                // open offer, because that is the one you have to undercut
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

    /** Fetches again if the data is old enough */
    public static void prefetch() {
        if (!cacheRead) {
            cacheRead = true;
            readCache();
        }
        // The prices come from elsewhere - triggering them here still belongs
        // here, otherwise the screen stands there without numbers at the first opening
        ItemValue.prefetch();
        long now = System.currentTimeMillis();
        if (now - attemptedAt < (ready() ? REFRESH_MILLIS : RETRY_MILLIS)) return;
        if (!fetching.compareAndSet(false, true)) return;

        attemptedAt = now;
        Thread worker = new Thread(CraftProfitData::fetch, "ShokiMod craft recipes");
        worker.setDaemon(true);
        worker.start();
    }

    /** A line for the diagnostic report */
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
