package com.shokiteufel.shokimod.util;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.shokiteufel.shokimod.ShokiMod;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;

/**
 * The Bazaar prices, directly from Hypixel and as fresh as they can be had.
 *
 * <p><b>Why this works at all:</b> the Bazaar is three and a half megabytes in size -
 * too much to fetch it constantly. Compressed, however, it is only five hundred
 * kilobytes, and Hypixel delivers the compression on request. The Java client does not ask
 * for it by itself, so it is stated here explicitly in the header and is
 * unpacked here.
 *
 * <p><b>Why not constantly:</b> five hundred kilobytes every fifteen seconds is
 * around a hundred megabytes per hour - for numbers nobody usually looks at.
 * So data is only fetched while someone is looking: the profit screens register
 * themselves, and closing them stops it again. Whoever browses for a quarter of an hour
 * uses around thirty megabytes; whoever never opens them, nothing at all.
 *
 * <p>Whoever wants the accuracy everywhere turns on "Live bazaar prices" - then
 * it runs continuously, and every valuation in the mod gets the fresh numbers.
 * The price for that is stated at the setting.
 *
 * <p><b>Why twenty seconds:</b> measured. Hypixel renews the data at exactly
 * this interval - asking more often brings the same numbers again.
 *
 * <p>As long as none of this is available, the prices from the GitHub file apply. They
 * are up to five minutes old, but always there.
 */
public final class BazaarLive {

    private static final String URL = "https://api.hypixel.net/v2/skyblock/bazaar";
    /** The measured interval at which Hypixel renews the Bazaar */
    private static final long GAP_MILLIS = 15_000L;
    /** Without fresh data, whatever came from GitHub applies again */
    private static final long STALE_MILLIS = 90_000L;
    /** Data is still fetched for this long after the last look */
    private static final long INTEREST_MILLIS = 30_000L;
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final Gson GSON = new Gson();

    /**
     * Product ID -> instant buy, instant sell, sold per week, bought per week.
     *
     * Four numbers in one array instead of a separate type: with two thousand products that
     * are created anew every fifteen seconds, this saves a lot of small objects.
     */
    private static volatile Map<String, long[]> prices = Map.of();
    /**
     * The same two tops of the order book, only unrounded: {offer, order}.
     *
     * For everything so far, whole coins are enough - for a Gold Lotus at 555,555
     * one decimal place changes nothing. For reselling it does: there the
     * spread between both sides is often itself only fractions of a coin, and
     * rounding turns a profit of 0.4 into either nothing or double.
     * That is why the two numbers are stored here a second time right next to it.
     */
    private static volatile Map<String, double[]> tops = Map.of();
    /** The buy orders per product: from them comes what instant selling an amount brings */
    private static volatile Map<String, BazaarBook> books = Map.of();
    private static volatile long fetchedAt = 0L;
    private static volatile long interestedAt = 0L;
    private static volatile long attemptedAt = 0L;
    private static volatile String lastError = null;
    private static volatile int fetchCount = 0;
    private static volatile long bytes = 0L;
    private static final AtomicBoolean fetching = new AtomicBoolean(false);

    private BazaarLive() {
    }

    /**
     * "Someone is looking right now."
     *
     * Called by the fusion screen on every frame. As long as this happens, data is fetched;
     * afterwards it runs out by itself.
     */
    public static void wanted() {
        interestedAt = System.currentTimeMillis();
        tick();
    }

    /**
     * Called on the game tick - fetches if the setting requires it.
     *
     * Without it nothing happens here: the fast path then only runs while
     * one of the profit screens is open and registers itself.
     */
    public static void tickAlways() {
        if (!com.shokiteufel.shokimod.data.ModConfig.INSTANCE.chat.rareLoot.liveBazaarAlways) {
            return;
        }
        interestedAt = System.currentTimeMillis();
        tick();
    }

    /** Fetches again if there is demand and the last data is old enough */
    private static void tick() {
        long now = System.currentTimeMillis();
        if (now - interestedAt > INTEREST_MILLIS) return;
        if (now - attemptedAt < GAP_MILLIS) return;
        if (!fetching.compareAndSet(false, true)) return;

        attemptedAt = now;
        Thread worker = new Thread(BazaarLive::fetch, "ShokiMod bazaar live");
        worker.setDaemon(true);
        worker.start();
    }

    /** The fresh price, or null - then the data from GitHub applies */
    public static long[] priceOf(String bazaarId) {
        if (!fresh()) return null;
        return prices.get(bazaarId);
    }

    /**
     * The price of the top entry of one side of the order book.
     *
     * @return 0 if the side does not exist or is empty
     */
    private static double ersterPreis(JsonObject eintrag, String seite) {
        com.google.gson.JsonArray liste = eintrag.getAsJsonArray(seite);
        if (liste == null || liste.isEmpty()) return 0.0;
        if (!liste.get(0).isJsonObject()) return 0.0;
        JsonObject erster = liste.get(0).getAsJsonObject();
        if (erster.get("pricePerUnit") == null) return 0.0;
        return erster.get("pricePerUnit").getAsDouble();
    }

    /** The cheapest offer to the exact decimal place - 0 if there is nothing */
    public static double cheapestOfferExact(String bazaarId) {
        if (!fresh()) return 0.0;
        double[] p = tops.get(bazaarId);
        return p == null ? 0.0 : p[0];
    }

    /** The buy orders of a product, or null without fresh data or without orders */
    static BazaarBook bidsOf(String bazaarId) {
        return fresh() ? books.get(bazaarId) : null;
    }

    /** The highest order to the exact decimal place - 0 if there is nothing */
    public static double highestBidExact(String bazaarId) {
        if (!fresh()) return 0.0;
        double[] p = tops.get(bazaarId);
        return p == null ? 0.0 : p[1];
    }

    /** All products for which fresh data is currently available */
    public static java.util.Set<String> ids() {
        return fresh() ? prices.keySet() : java.util.Set.of();
    }

    /**
     * The cheapest open sell offer - what your own sell order has to
     * undercut to be served first.
     *
     * @return 0 if no fresh data is available or nobody offers anything
     */
    public static long cheapestOffer(String bazaarId) {
        long[] p = priceOf(bazaarId);
        return p == null || p.length < 5 ? 0L : p[4];
    }

    /**
     * The highest open buy order - what your own buy order has to outbid.
     *
     * @return 0 if no fresh data is available or nobody is looking for anything
     */
    public static long highestBid(String bazaarId) {
        long[] p = priceOf(bazaarId);
        return p == null || p.length < 6 ? 0L : p[5];
    }

    /**
     * How many items are sold per day, averaged over the last week.
     *
     * Hypixel keeps no daily value, only the total of the last seven days. Divided
     * by seven, this is a usable indication of whether a product
     * moves at all: whoever wants to build a hundred items and sees that fifty
     * are sold daily knows that they need two days.
     *
     * @return items per day, or -1 if no fresh numbers are currently available
     */
    public static long soldPerDay(String bazaarId) {
        long[] p = priceOf(bazaarId);
        return p == null || p.length < 3 ? -1 : p[2] / 7;
    }

    /** The same for the buy side - how many items are bought per day */
    public static long boughtPerDay(String bazaarId) {
        long[] p = priceOf(bazaarId);
        return p == null || p.length < 4 ? -1 : p[3] / 7;
    }

    /** Is reasonably fresh data available? */
    public static boolean fresh() {
        return fetchedAt > 0 && System.currentTimeMillis() - fetchedAt < STALE_MILLIS;
    }

    /** How old the fresh data is, in seconds. -1 means: none there */
    public static int ageSeconds() {
        if (fetchedAt == 0) return -1;
        return (int) ((System.currentTimeMillis() - fetchedAt) / 1000L);
    }

    private static void fetch() {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(URL))
                    .header("User-Agent", "ShokiMod")
                    // Without this header Hypixel sends three and a half megabytes instead of
                    // five hundred kilobytes. The Java client does not ask for it by
                    // itself and does not unpack it itself either
                    .header("Accept-Encoding", "gzip")
                    .timeout(TIMEOUT)
                    .GET()
                    .build();
            HttpResponse<byte[]> response =
                    client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                lastError = "HTTP " + response.statusCode();
                return;
            }
            bytes = response.body().length;
            String körper = unpack(response, response.body());
            JsonObject root = GSON.fromJson(körper, JsonObject.class);
            if (root == null) {
                lastError = "unreadable answer";
                return;
            }
            JsonObject produkte = root.getAsJsonObject("products");
            if (produkte == null || produkte.isEmpty()) {
                lastError = "no products";
                return;
            }

            // Keep all products, not just the shards.
            //
            // At first this was only about the fusions, and three hundred shards
            // were all that was needed. By now the crafting recipes
            // also calculate with it, as do Rare Loot and the Profit Tracker - for
            // them a Bazaar without their products would be useless. Two thousand entries
            // cost a few hundred kilobytes and are therefore cheaper than a
            // single additional fetch
            Map<String, long[]> frisch = new HashMap<>(4096);
            Map<String, double[]> genau = new HashMap<>(4096);
            Map<String, BazaarBook> aufträge = new HashMap<>(4096);
            for (String id : produkte.keySet()) {
                JsonObject eintrag = produkte.getAsJsonObject(id);
                if (eintrag == null) continue;
                JsonObject stand = eintrag.getAsJsonObject("quick_status");
                if (stand == null) continue;
                // The top of the order book, both sides.
                //
                // quick_status delivers weighted averages over many orders. That is no good for
                // instant selling (see BazaarBook), which comes from the
                // orders themselves. For an order of your own, all that counts is whom you have to
                // outbid or undercut, and that is the top entry.
                //
                // For the Gold Lotus there were 53,966 and 555,555 between the two - twenty
                // times as much. A buy order at 53,966 is never filled as long as
                // someone bids 555,555; the calculation was based on a price that does
                // not exist.
                //
                // The names are chosen from the player's point of view: buy_summary are the
                // offers you buy from (ascending), sell_summary the
                // orders you sell into (descending).
                double angebotGenau = ersterPreis(eintrag, "buy_summary");
                double auftragGenau = ersterPreis(eintrag, "sell_summary");
                long guenstigstesAngebot = Math.round(angebotGenau);
                long hoechsterAuftrag = Math.round(auftragGenau);
                genau.put(id, new double[]{angebotGenau, auftragGenau});
                long kaufen = Math.round(stand.get("buyPrice") == null ? 0
                        : stand.get("buyPrice").getAsDouble());
                double mittel = stand.get("sellPrice") == null ? 0 : stand.get("sellPrice").getAsDouble();
                BazaarBook buch = BazaarBook.read(eintrag, mittel);
                if (buch != null) aufträge.put(id, buch);
                long verkaufen = Math.round(buch == null ? mittel : buch.top());
                // What went over the counter in seven days. Hypixel keeps no daily value
                // - the week is the finest that can be had
                long wocheVerkauft = stand.get("sellMovingWeek") == null ? 0
                        : stand.get("sellMovingWeek").getAsLong();
                long wocheGekauft = stand.get("buyMovingWeek") == null ? 0
                        : stand.get("buyMovingWeek").getAsLong();
                frisch.put(id, new long[]{kaufen, verkaufen, wocheVerkauft, wocheGekauft,
                        guenstigstesAngebot, hoechsterAuftrag});
            }
            if (frisch.isEmpty()) {
                lastError = "no products in the answer";
                return;
            }

            prices = Map.copyOf(frisch);
            tops = Map.copyOf(genau);
            books = Map.copyOf(aufträge);
            fetchedAt = System.currentTimeMillis();
            fetchCount++;
            lastError = null;
        } catch (IOException | RuntimeException e) {
            lastError = e.toString();
            ShokiMod.LOGGER.warn("[ShokiMod] Live bazaar failed: {}", e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            fetching.set(false);
        }
    }

    /**
     * Unpack, if delivered compressed.
     *
     * Some intermediate stations unpack on their own and leave the hint in place,
     * others leave both untouched. So the decision is based on what actually
     * arrives: a gzip transmission always begins with the same two bytes.
     */
    private static String unpack(HttpResponse<byte[]> response, byte[] roh) throws IOException {
        boolean gepackt = roh.length > 2
                && (roh[0] & 0xFF) == 0x1F && (roh[1] & 0xFF) == 0x8B;
        if (!gepackt) return new String(roh, StandardCharsets.UTF_8);
        try (GZIPInputStream aus = new GZIPInputStream(new ByteArrayInputStream(roh));
             InputStreamReader leser = new InputStreamReader(aus, StandardCharsets.UTF_8)) {
            StringBuilder out = new StringBuilder(4 * 1024 * 1024);
            char[] puffer = new char[64 * 1024];
            int gelesen;
            while ((gelesen = leser.read(puffer)) > 0) out.append(puffer, 0, gelesen);
            return out.toString();
        }
    }

    /** A line for the diagnostic report */
    public static String status() {
        boolean immer = com.shokiteufel.shokimod.data.ModConfig.INSTANCE
                .chat.rareLoot.liveBazaarAlways;
        if (fetchCount == 0) {
            return "live bazaar: not used yet (" + (immer ? "always on" : "only while a profit screen is open") + ")"
                    + (lastError == null ? "" : ", last error: " + lastError);
        }
        return "live bazaar: " + prices.size() + " products, " + fetchCount + " fetches, "
                + (bytes / 1024) + " KB each, " + ageSeconds() + "s old, "
                + (immer ? "always on" : "only while a profit screen is open")
                + (fresh() ? "" : " (STALE - falling back to the GitHub prices)")
                + (lastError == null ? "" : ", last error: " + lastError);
    }
}
