package com.shokiteufel.shokimod.util;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.shokiteufel.shokimod.ShokiMod;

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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * All shard fusions, with prices from the Bazaar.
 *
 * <p><b>Why the calculation happens here and not on GitHub:</b> There used to be a finished
 * ranking with four hundred rows. That was convenient and wrong - anyone looking for a
 * particular shard found nothing, because its fusions were not among the best
 * four hundred. Abyssal Miner, for example, appears in 1,370 combinations and in not a
 * single one of those. A list that only knows the top cannot answer the question "what do I
 * do with this shard".
 *
 * <p>That is why two files are fetched: the recipes once (one and a half megabytes, they
 * only change with a Hypixel update) and the prices often (thirty kilobytes,
 * every ten minutes). The calculation happens at display time. That sounds like a lot and is
 * not: a hundred thousand multiplications cost less than a single frame. What was expensive
 * was never the calculating, but the three and a half megabytes of Bazaar data - and those stay
 * on GitHub.
 *
 * <p>The recipes are stored as number arrays, not as objects: a hundred thousand small
 * objects would be twenty megabytes of memory and a job for the garbage collector on
 * every look into the list. Four int arrays are two megabytes and just stay put.
 */
public final class ShardProfitData {

    private static final String BASE =
            "https://raw.githubusercontent.com/shokiteufel/ShokiMod/data/";
    private static final String PRICES_URL = BASE + "shardprices.json";
    private static final String RECIPES_URL = BASE + "shardrecipes.json";
    private static final String PRICES_FILE = "shardprices.json";
    private static final String RECIPES_FILE = "shardrecipes.json";

    /**
     * How often new prices are checked for.
     *
     * Fifteen seconds sounds like a lot for a file that is only regenerated every few
     * minutes - but it costs next to nothing: the request carries the identifier of the last
     * fetched version, and as long as nothing has changed, GitHub answers with
     * "unchanged" and sends no data. So you only pay when there really is
     * something new.
     */
    private static final long REFRESH_MILLIS = 15 * 1000L;
    private static final long RETRY_MILLIS = 60 * 1000L;
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final Gson GSON = new Gson();

    /** What a shard costs, what it brings in and what it is called */
    private record Shard(String name, String bazaarId, String category, String rarity,
                         int fuseAmount, long instantBuy, long instantSell,
                         int volume, String area) {

        /**
         * The price that currently applies - the fresh one rather than the stored one.
         *
         * If there is a state fetched directly from Hypixel, that one counts: it is seconds
         * old instead of minutes. If it is missing - because nobody is looking or the connection
         * is stuck -, what came from GitHub continues to apply. A number from five minutes ago
         * is still better than none.
         */
        long buyNow() {
            long[] live = BazaarLive.priceOf(bazaarId);
            return live != null && live[0] > 0 ? live[0] : instantBuy;
        }

        long sellNow() {
            long[] live = BazaarLive.priceOf(bazaarId);
            return live != null && live[1] > 0 ? live[1] : instantSell;
        }

        /**
         * What a buy order of your own costs: outbid the highest open one.
         *
         * Not the same as the instant sell price, even though both refer to the same side
         * of the book. One is a weighted average over many orders,
         * the other is the top - and for thinly traded goods there is a factor of
         * twenty in between.
         */
        long bidNow() {
            long hoechster = BazaarLive.highestBid(bazaarId);
            return hoechster > 0 ? hoechster : sellNow();
        }

        /** What a sell order of your own brings in: undercut the cheapest offer */
        long offerNow() {
            long guenstigstes = BazaarLive.cheapestOffer(bazaarId);
            return guenstigstes > 0 ? guenstigstes : buyNow();
        }
    }

    /**
     * A fusion, ready to display.
     *
     * Only created during filtering and only for the hits - all 128,000 at once
     * as objects would be a waste.
     */
    public record Row(String result, String resultBazaarId,
                      String first, String second, int amount,
                      int firstAmount, int secondAmount,
                      String rarity, String category, String area,
                      long firstInstant, long firstOrder,
                      long secondInstant, long secondOrder,
                      long resultInstant, long resultOrder, int volume,
                      int affordable) {

        /**
         * What the two ingredients cost together.
         *
         * Times the quantity, and that is rarely one: a fusion usually swallows
         * five shards of each ingredient, for some two.
         *
         * @param instant buy instantly (more expensive, there right away) instead of via Buy Order
         */
        public long cost(boolean instant) {
            return instant
                    ? (long) firstAmount * firstInstant + (long) secondAmount * secondInstant
                    : (long) firstAmount * firstOrder + (long) secondAmount * secondOrder;
        }

        /**
         * What the result brings in - the whole yield, not a single item.
         *
         * @param instant sell instantly (less, there right away) instead of via Sell Order
         */
        public long revenue(boolean instant) {
            return amount * (instant ? resultInstant : resultOrder);
        }

        /** What is left over. The two ways are independent of each other */
        public long profit(boolean instantBuy, boolean instantSell) {
            return revenue(instantSell) - cost(instantBuy);
        }

        /** "5x Sun Fish + 5x Sun Fish" - the quantity belongs in there visibly */
        public String recipe() {
            return firstAmount + "x " + first + " + " + secondAmount + "x " + second;
        }

        /** "2x Galaxy Fish" */
        public String yield() {
            return amount + "x " + result;
        }
    }

    // ---- The recipes, as number arrays ----
    private static volatile String[] codes = new String[0];
    private static volatile Shard[] shards = new Shard[0];
    private static volatile int[] outIndex = new int[0];
    private static volatile int[] outAmount = new int[0];
    private static volatile int[] firstIndex = new int[0];
    private static volatile int[] secondIndex = new int[0];
    private static volatile int count = 0;
    private static volatile String recipeKey = "";

    private static volatile String updated = "";
    private static volatile int minVolume = 1000;
    private static final AtomicBoolean fetching = new AtomicBoolean(false);
    private static volatile long attemptedAt = 0L;
    private static volatile long succeededAt = 0L;
    private static volatile String lastError = null;
    private static volatile String origin = "nothing loaded";
    private static volatile boolean cacheRead = false;
    /** The identifier of the last fetched price file - so GitHub may stay silent */
    private static volatile String priceTag = "";
    private static volatile long unchangedCount = 0L;

    private ShardProfitData() {
    }

    public static boolean ready() {
        return count > 0 && shards.length > 0;
    }

    /** How many combinations there are */
    public static int combinations() {
        return count;
    }

    /** The categories that occur - for the tabs in the window */
    public static List<String> categories() {
        Set<String> found = new LinkedHashSet<>();
        for (Shard s : shards) {
            if (s != null && !s.category().isEmpty()) found.add(s.category());
        }
        List<String> out = new ArrayList<>(found);
        out.sort(String::compareTo);
        return out;
    }

    /**
     * Does the fusion list know this name as a shard?
     *
     * The Hunting Box holds not only shards but also equipment. Anyone who counts
     * everything that is in there gets "Fabled Flaming Flay" reported as a type and
     * a statistic that helps nobody.
     */
    public static boolean isShard(String name) {
        if (name == null || name.isBlank() || !ready()) return false;
        String gesucht = normalize(name);
        for (Shard s : shards) {
            if (s != null && normalize(s.name()).equals(gesucht)) return true;
        }
        return false;
    }

    /**
     * The lookup tables for one state of the data: Bazaar identifier by the code the game names in the description ("C14"), and by the name. They are only built when the
     * number arrays are swapped out (on loading), not on every query.
     */
    private record Lookup(String[] codesRef, Shard[] shardsRef, Map<String, String> byCode, Map<String, String> byName) {
    }

    private static volatile Lookup lookup = null;

    private static Lookup lookup() {
        String[] c = codes;
        Shard[] s = shards;
        Lookup known = lookup;
        if (known != null && known.codesRef() == c && known.shardsRef() == s) return known;
        // Between swapping the recipes and swapping the prices the arrays briefly differ in length: then the table is empty, and the next swap rebuilds it
        String[] names = new String[s.length];
        String[] ids = new String[s.length];
        for (int i = 0; i < s.length; i++) {
            if (s[i] == null) continue;
            names[i] = s[i].name();
            ids[i] = s[i].bazaarId();
        }
        Lookup fresh = build(c, s, names, ids);
        lookup = fresh;
        return fresh;
    }

    /**
     * Pure: the tables from the three arrays of equal length (code, name, Bazaar identifier). An entry without a name or without an identifier does not count; for two equal names (after {@link #normalize})
     * the first one applies. If the arrays differ in length, the tables are empty.
     */
    private static Lookup build(String[] codesRef, Shard[] shardsRef, String[] names, String[] ids) {
        Map<String, String> byCode = new HashMap<>();
        Map<String, String> byName = new HashMap<>();
        if (codesRef.length == names.length && names.length == ids.length) {
            for (int i = 0; i < codesRef.length; i++) {
                if (names[i] == null || ids[i] == null || ids[i].isEmpty()) continue;
                byCode.put(codesRef[i], ids[i]);
                byName.putIfAbsent(normalize(names[i]), ids[i]);
            }
        }
        return new Lookup(codesRef, shardsRef, byCode, byName);
    }

    /** Pure, for the test: the same tables from arrays that the test sets itself; counterpart to {@link #bazaarIdOfCode} and {@link #bazaarIdOfName} */
    static Map<String, Map<String, String>> tablesOf(String[] codesIn, String[] names, String[] ids) {
        Lookup built = build(codesIn, new Shard[codesIn.length], names, ids);
        return Map.of("code", built.byCode(), "name", built.byName());
    }

    /**
     * Makes sure the data is there - without fetching it anew on every call. If something is already loaded (from disk or from the network), nothing happens; otherwise it is fetched, at most
     * once per minute. For everything that only needs the mapping name -> Bazaar identifier (the tracker, the Hunting Box): the Bazaar fetches the prices there itself, and they do not need
     * fresh fusion prices. Belongs in the game's tick, not in a chat or drawing path: the first time it reads the disk (1.5 MB).
     */
    public static void ensureLoaded() {
        if (!ready()) prefetch();
    }

    /**
     * The identifier under which the Bazaar lists a shard, by its code from the game ("C14" - that is how it appears in the description: "COMMON WATER SHARD (ID C14)"), or null as long as the
     * data is missing or the code is unknown.
     *
     * The identifier cannot always be guessed from the name: Hypixel has renamed shards, and the Bazaar still lists them under the old name - Bogged is SHARD_SEA_ARCHER there.
     */
    public static String bazaarIdOfCode(String code) {
        return code == null ? null : lookup().byCode().get(code.trim().toUpperCase(Locale.ROOT));
    }

    /** The identifier under which the Bazaar lists a shard, by its name ("Bogged"; without "Shard" and tier), or null - if the code is missing, this is the second way */
    public static String bazaarIdOfName(String name) {
        return name == null ? null : lookup().byName().get(normalize(name));
    }

    /** From what weekly volume a price counts as reliable */
    public static int minVolume() {
        return minVolume;
    }

    /**
     * The fusions that match the settings - already ranked.
     *
     * All combinations run through here. One pass over 128,000 pairs of numbers
     * takes on the order of milliseconds; the window therefore only calls it when
     * something in the settings has changed, and keeps the result.
     *
     * @param category  only this category, or empty for all
     * @param search    must occur in the ingredient, the result or both; empty for all
     * @param owned     stock per shard name, or null - then it is not checked
     * @param onlyGain  only fusions that really yield something this way
     */
    public static List<Row> select(String category, String search, boolean searchInputsOnly,
                                   Map<String, Integer> owned, boolean onlyGain,
                                   boolean instantBuy, boolean instantSell, int limit) {
        prefetch();
        if (!ready()) return List.of();

        String suche = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        String sparte = category == null ? "" : category;
        Shard[] tabelle = shards;
        List<Row> out = new ArrayList<>(Math.min(limit, 512));

        for (int i = 0; i < count; i++) {
            Shard ziel = tabelle[outIndex[i]];
            Shard a = tabelle[firstIndex[i]];
            Shard b = tabelle[secondIndex[i]];
            if (ziel == null || a == null || b == null) continue;

            if (!sparte.isEmpty() && !sparte.equals(ziel.category())) continue;
            // A price without volume is not an opportunity but a trap
            if (ziel.volume() < minVolume || a.volume() < minVolume || b.volume() < minVolume) {
                continue;
            }
            if (!suche.isEmpty()) {
                boolean inZutat = a.name().toLowerCase(Locale.ROOT).contains(suche)
                        || b.name().toLowerCase(Locale.ROOT).contains(suche);
                // Anyone searching only for the ingredient is asking "what can I make from this" and does
                // not want to see the fusions that produce the shard in the first place
                boolean treffer = searchInputsOnly
                        ? inZutat
                        : inZutat || ziel.name().toLowerCase(Locale.ROOT).contains(suche);
                if (!treffer) continue;
            }
            if (owned != null && !hasEnough(owned, a, b)) continue;

            // A price of zero does not mean "free" but "there is currently
            // no offer for this". Anyone who takes it as a number gets a fusion without
            // costs ranked at the top - the best deal of the day, and
            // one that cannot be made. Such rows are dropped
            long preisA = instantBuy ? a.buyNow() : a.bidNow();
            long preisB = instantBuy ? b.buyNow() : b.bidNow();
            long preisZiel = instantSell ? ziel.sellNow() : ziel.offerNow();
            if (preisA <= 0 || preisB <= 0 || preisZiel <= 0) continue;

            int menge = outAmount[i];
            long kosten = (long) a.fuseAmount() * preisA + (long) b.fuseAmount() * preisB;
            long erloes = (long) menge * preisZiel;
            if (onlyGain && erloes - kosten <= 0) continue;

            // Put into the row the same numbers that were just used for the calculation. If
            // you take the stored ones here, the list shows different costs from the ones it
            // used for ranking - and nobody would work out why
            out.add(new Row(ziel.name(), ziel.bazaarId(), a.name(), b.name(), menge,
                    a.fuseAmount(), b.fuseAmount(),
                    ziel.rarity(), ziel.category(), ziel.area(),
                    a.buyNow(), a.sellNow(),
                    b.buyNow(), b.sellNow(),
                    ziel.sellNow(), ziel.buyNow(), ziel.volume(),
                    owned == null ? -1 : howOften(owned, a, b)));
        }

        out.sort((x, y) -> Long.compare(y.profit(instantBuy, instantSell),
                                        x.profit(instantBuy, instantSell)));
        return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
    }

    /**
     * Why does nothing get through with the stock?
     *
     * An empty list has three possible reasons, and they call for different
     * answers: the stock does not know the shards (names do not match), it knows them
     * and has too few (a fusion usually takes five of each ingredient), or the partner
     * is simply missing. From outside all three look the same - that is why it is
     * counted here instead of leaving the viewer to guess.
     *
     * @return a sentence for the window, or empty if there is nothing to explain
     */
    public static String explainEmpty(Map<String, Integer> owned) {
        if (!ready() || owned == null || owned.isEmpty()) return "";

        Shard[] tabelle = shards;
        int bekannt = 0;
        int reichtEinzeln = 0;
        long beideDa = 0;
        long knapp = 0;

        // First: how many of the stored types does the fusion list know at all,
        // and of how many is there enough for a fusion
        for (Shard s : tabelle) {
            if (s == null) continue;
            int habe = have(owned, s.name());
            if (habe <= 0) continue;
            bekannt++;
            if (habe >= s.fuseAmount()) reichtEinzeln++;
        }

        // Then: how many combinations fail because of what
        for (int i = 0; i < count; i++) {
            Shard a = tabelle[firstIndex[i]];
            Shard b = tabelle[secondIndex[i]];
            if (a == null || b == null) continue;
            int ha = have(owned, a.name());
            int hb = have(owned, b.name());
            if (ha <= 0 || hb <= 0) continue;
            beideDa++;
            if (!hasEnough(owned, a, b)) knapp++;
        }

        if (bekannt == 0) {
            return "None of your shards appear in the fusion list - the names do not match";
        }
        if (beideDa == 0) {
            return bekannt + " of your shards are known, but no fusion uses two of them together";
        }
        if (knapp == beideDa) {
            return beideDa + " fusions use shards you own, but you need more of them - "
                    + "most take 5 of each (" + reichtEinzeln + " of " + bekannt
                    + " kinds reach that)";
        }
        return "";
    }

    /**
     * How often the fusion can be done with the stock.
     *
     * The scarcer ingredient decides - anyone with five hundred of one and ten
     * of the other gets through twice, not a hundred times. If both ingredients are
     * the same shard, the sum of both amounts counts against the stock.
     */
    private static int howOften(Map<String, Integer> owned, Shard a, Shard b) {
        if (a.name().equalsIgnoreCase(b.name())) {
            int braucht = a.fuseAmount() + b.fuseAmount();
            return braucht <= 0 ? 0 : have(owned, a.name()) / braucht;
        }
        int ausA = a.fuseAmount() <= 0 ? 0 : have(owned, a.name()) / a.fuseAmount();
        int ausB = b.fuseAmount() <= 0 ? 0 : have(owned, b.name()) / b.fuseAmount();
        return Math.min(ausA, ausB);
    }

    /**
     * Is the stock enough for both ingredients?
     *
     * The special case lies in equality: if both ingredients are the same shard,
     * the sum is needed. Checked separately, "I have five" would get through for a
     * fusion that requires ten.
     */
    private static boolean hasEnough(Map<String, Integer> owned, Shard a, Shard b) {
        if (a.name().equalsIgnoreCase(b.name())) {
            return have(owned, a.name()) >= a.fuseAmount() + b.fuseAmount();
        }
        return have(owned, a.name()) >= a.fuseAmount()
                && have(owned, b.name()) >= b.fuseAmount();
    }

    private static int have(Map<String, Integer> owned, String name) {
        Integer n = owned.get(normalize(name));
        return n == null ? 0 : n;
    }

    /**
     * A shard name in the form in which both sides recognise it.
     *
     * In the game the field is called "Abyssal Miner Shard", the fusion data has
     * "Abyssal Miner". Anyone comparing the two raw never finds anything - and exactly
     * that was what showed: forty-six types in the box, zero hits in the list.
     * That is why a trailing "Shard" is cut off, and everything that is not a
     * letter or digit is dropped: Hypixel puts a symbol in front of some names,
     * and a hyphen here against a space there has already broken enough
     * comparisons.
     */
    public static String normalize(String name) {
        if (name == null) return "";
        String text = name.toLowerCase(Locale.ROOT).trim();
        if (text.endsWith(" shard")) text = text.substring(0, text.length() - 6);
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetterOrDigit(c)) out.append(c);
        }
        return out.toString();
    }

    /**
     * How many of the counted types can be assigned to a shard.
     *
     * The number separates two cases that look the same from outside: "the box is empty"
     * and "the names do not match". Without it only guessing would be left.
     */
    public static int matched(Map<String, Integer> owned) {
        if (owned == null || owned.isEmpty() || !ready()) return 0;
        Set<String> bekannt = new java.util.HashSet<>();
        for (Shard s : shards) {
            if (s != null) bekannt.add(normalize(s.name()));
        }
        int n = 0;
        for (String name : owned.keySet()) {
            if (bekannt.contains(name)) n++;
        }
        return n;
    }

    /** How old the price state is, in words */
    public static String age() {
        if (updated.isEmpty()) return "";
        try {
            java.time.Instant stand = java.time.Instant.parse(updated);
            long minuten = java.time.Duration.between(stand, java.time.Instant.now()).toMinutes();
            if (minuten < 1) return "just now";
            if (minuten == 1) return "1 minute ago";
            if (minuten < 60) return minuten + " minutes ago";
            long stunden = minuten / 60;
            return stunden == 1 ? "1 hour ago" : stunden + " hours ago";
        } catch (RuntimeException e) {
            return updated;
        }
    }

    /** Catches up when the state is old enough - and always only once at a time */
    public static void prefetch() {
        if (!cacheRead) {
            cacheRead = true;
            readCache();
        }
        long now = System.currentTimeMillis();
        if (now - attemptedAt < (ready() ? REFRESH_MILLIS : RETRY_MILLIS)) return;
        if (!fetching.compareAndSet(false, true)) return;

        attemptedAt = now;
        Thread worker = new Thread(ShardProfitData::fetch, "ShokiMod shard fusions");
        worker.setDaemon(true);
        worker.start();
    }

    /** One line for the diagnostic report */
    public static String status() {
        StringBuilder out = new StringBuilder("shard fusions: ");
        if (!ready()) {
            out.append("EMPTY");
        } else {
            out.append(count).append(" combinations, ").append(shards.length)
               .append(" shards from ").append(origin)
               .append(", recipes ").append(recipeKey)
               .append(", prices ").append(updated)
               .append(", ").append(unchangedCount).append(" unchanged replies")
               .append(BazaarLive.fresh()
                       ? ", live prices " + BazaarLive.ageSeconds() + "s old"
                       : ", no live prices");
        }
        if (succeededAt > 0) out.append(", last success ").append(ago(succeededAt));
        if (attemptedAt > 0) out.append(", last attempt ").append(ago(attemptedAt));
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
            String preise = get(client, PRICES_URL, priceTag);
            if (preise == null) {
                // Unchanged or an error - neither is a reason to throw away the old
                // state
                if (lastError == null) succeededAt = System.currentTimeMillis();
                return;
            }

            JsonObject root = GSON.fromJson(preise, JsonObject.class);
            if (root == null) {
                fail("prices file unreadable");
                return;
            }
            String wanted = string(root, "rezeptKennung");

            // Only fetch the recipes when they have changed. One and a half
            // megabytes every five minutes would be a waste for a file
            // that only moves with a Hypixel update
            if (!wanted.isEmpty() && !wanted.equals(recipeKey)) {
                String rezepte = get(client, RECIPES_URL);
                if (rezepte == null) return;
                if (!parseRecipes(rezepte)) {
                    fail("recipe file had no usable entries");
                    return;
                }
                writeCache(RECIPES_FILE, rezepte);
            }
            if (!parsePrices(preise, "network")) {
                fail("price file had no usable entries");
                return;
            }
            succeededAt = System.currentTimeMillis();
            lastError = null;
            writeCache(PRICES_FILE, preise);
        } catch (IOException | RuntimeException e) {
            fail(e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            fetching.set(false);
        }
    }

    private static String get(HttpClient client, String url)
            throws IOException, InterruptedException {
        return get(client, url, null);
    }

    /**
     * Fetch a file - and only when it has changed.
     *
     * If an identifier is sent along, GitHub answers unchanged content with 304 and
     * sends no data. That makes frequent checking practically free.
     */
    private static String get(HttpClient client, String url, String tag)
            throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", "ShokiMod")
                .timeout(TIMEOUT)
                .GET();
        if (tag != null && !tag.isEmpty()) builder.header("If-None-Match", tag);
        HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 304) {
            unchangedCount++;
            return null;
        }
        if (response.statusCode() != 200) {
            fail("HTTP " + response.statusCode() + " for " + url);
            return null;
        }
        if (url.equals(PRICES_URL)) {
            priceTag = response.headers().firstValue("ETag").orElse("");
        }
        return response.body();
    }

    private static void fail(String reason) {
        lastError = reason;
        ShokiMod.LOGGER.warn("[ShokiMod] Could not load shard fusions: {}", reason);
    }

    /** Shovel the recipes into the number arrays */
    private static boolean parseRecipes(String body) {
        JsonObject root = GSON.fromJson(body, JsonObject.class);
        if (root == null) return false;
        JsonObject rezepte = root.getAsJsonObject("rezepte");
        if (rezepte == null || rezepte.isEmpty()) return false;

        // Count first, then allocate once: a growing array would copy the
        // hundred thousand entries around several times
        int total = 0;
        for (String ergebnis : rezepte.keySet()) {
            JsonObject nachMenge = rezepte.getAsJsonObject(ergebnis);
            for (String menge : nachMenge.keySet()) {
                JsonArray flach = nachMenge.getAsJsonArray(menge);
                if (flach != null) total += flach.size() / 2;
            }
        }
        if (total <= 0) return false;

        Map<String, Integer> nummer = new HashMap<>();
        List<String> liste = new ArrayList<>();
        int[] out = new int[total];
        int[] menge = new int[total];
        int[] erste = new int[total];
        int[] zweite = new int[total];

        int n = 0;
        for (String ergebnis : rezepte.keySet()) {
            int zielNr = index(nummer, liste, ergebnis);
            JsonObject nachMenge = rezepte.getAsJsonObject(ergebnis);
            for (String mengeText : nachMenge.keySet()) {
                int stueck;
                try {
                    stueck = Integer.parseInt(mengeText);
                } catch (NumberFormatException e) {
                    continue;
                }
                JsonArray flach = nachMenge.getAsJsonArray(mengeText);
                if (flach == null) continue;
                for (int i = 0; i + 1 < flach.size() && n < total; i += 2) {
                    out[n] = zielNr;
                    menge[n] = stueck;
                    erste[n] = index(nummer, liste, flach.get(i).getAsString());
                    zweite[n] = index(nummer, liste, flach.get(i + 1).getAsString());
                    n++;
                }
            }
        }

        codes = liste.toArray(new String[0]);
        outIndex = out;
        outAmount = menge;
        firstIndex = erste;
        secondIndex = zweite;
        count = n;
        recipeKey = string(root, "kennung");
        // The price table no longer fits now - it will be set anew right away
        shards = new Shard[codes.length];
        return true;
    }

    private static int index(Map<String, Integer> nummer, List<String> liste, String code) {
        Integer vorhanden = nummer.get(code);
        if (vorhanden != null) return vorhanden;
        int neu = liste.size();
        liste.add(code);
        nummer.put(code, neu);
        return neu;
    }

    /** Put the prices onto the codes that the recipes use */
    private static boolean parsePrices(String body, String from) {
        JsonObject root = GSON.fromJson(body, JsonObject.class);
        if (root == null) return false;
        JsonObject liste = root.getAsJsonObject("shards");
        if (liste == null || liste.isEmpty()) return false;
        if (codes.length == 0) return false;

        Shard[] tabelle = new Shard[codes.length];
        int gefunden = 0;
        for (int i = 0; i < codes.length; i++) {
            JsonObject o = liste.getAsJsonObject(codes[i]);
            if (o == null) continue;
            tabelle[i] = new Shard(
                    string(o, "n"),
                    string(o, "i"),
                    string(o, "s"),
                    string(o, "r"),
                    Math.max(1, number(o, "f").intValue()),
                    number(o, "k").longValue(),
                    number(o, "v").longValue(),
                    number(o, "u").intValue(),
                    string(o, "g"));
            gefunden++;
        }
        if (gefunden == 0) return false;

        shards = tabelle;
        updated = string(root, "aktualisiert");
        int grenze = number(root, "mindestumsatz").intValue();
        if (grenze > 0) minVolume = grenze;
        origin = from;
        return true;
    }

    private static String string(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    private static Number number(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? 0 : e.getAsNumber();
    }

    private static Path cachePath(String name) {
        return net.fabricmc.loader.api.FabricLoader.getInstance()
                .getConfigDir().resolve("shokimod").resolve(name);
    }

    private static void readCache() {
        try {
            Path rezepte = cachePath(RECIPES_FILE);
            Path preise = cachePath(PRICES_FILE);
            if (!Files.isRegularFile(rezepte) || !Files.isRegularFile(preise)) return;
            if (parseRecipes(Files.readString(rezepte, StandardCharsets.UTF_8))) {
                parsePrices(Files.readString(preise, StandardCharsets.UTF_8), "disk");
            }
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not read cached shard data: {}", e.toString());
        }
    }

    private static void writeCache(String name, String body) {
        try {
            Path path = cachePath(name);
            Files.createDirectories(path.getParent());
            Files.writeString(path, body, StandardCharsets.UTF_8);
        } catch (IOException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not cache {}: {}", name, e.toString());
        }
    }
}
