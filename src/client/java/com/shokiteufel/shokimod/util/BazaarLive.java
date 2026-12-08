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
 * Die Bazaar-Preise, direkt von Hypixel und so frisch wie sie zu haben sind.
 *
 * <p><b>Warum das überhaupt geht:</b> Der Bazaar ist dreieinhalb Megabyte groß -
 * zu viel, um ihn dauernd zu holen. Komprimiert sind es aber nur fünfhundert
 * Kilobyte, und Hypixel liefert die Komprimierung auf Wunsch. Der Java-Client fragt
 * sie nicht von selbst an, deshalb steht sie hier ausdrücklich im Kopf und wird
 * hier ausgepackt.
 *
 * <p><b>Warum nicht dauernd:</b> Fünfhundert Kilobyte alle fünfzehn Sekunden sind
 * rund hundert Megabyte in der Stunde - für Zahlen, die meist niemand ansieht.
 * Geholt wird deshalb nur, solange jemand hinsieht: Die Profit-Fenster melden sich
 * an, und mit dem Schließen hört es wieder auf. Wer eine Viertelstunde blättert,
 * verbraucht rund dreißig Megabyte; wer sie nie öffnet, gar nichts.
 *
 * <p>Wer die Genauigkeit überall will, schaltet "Live bazaar prices" ein - dann
 * läuft es durchgehend, und jede Bewertung in der Mod bekommt die frischen Zahlen.
 * Der Preis dafür steht bei der Einstellung.
 *
 * <p><b>Warum zwanzig Sekunden:</b> Gemessen. Hypixel setzt den Stand in genau
 * diesem Takt neu - häufiger zu fragen bringt dieselben Zahlen noch einmal.
 *
 * <p>Solange nichts hiervon vorliegt, gelten die Preise aus der GitHub-Datei. Sie
 * sind bis zu fünf Minuten alt, dafür immer da.
 */
public final class BazaarLive {

    private static final String URL = "https://api.hypixel.net/v2/skyblock/bazaar";
    /** Der gemessene Takt, in dem Hypixel den Bazaar neu setzt */
    private static final long GAP_MILLIS = 15_000L;
    /** Ohne frischen Stand gilt wieder, was von GitHub kam */
    private static final long STALE_MILLIS = 90_000L;
    /** So lange nach dem letzten Hinsehen wird noch geholt */
    private static final long INTEREST_MILLIS = 30_000L;
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final Gson GSON = new Gson();

    /**
     * Kennung der Ware -> sofort kaufen, sofort verkaufen, Woche verkauft, Woche gekauft.
     *
     * Vier Zahlen in einem Feld statt eines eigenen Typs: Bei zweitausend Waren, die
     * alle fünfzehn Sekunden neu entstehen, spart das eine Menge kleiner Objekte.
     */
    private static volatile Map<String, long[]> prices = Map.of();
    /**
     * Dieselben beiden Spitzen des Auftragsbuchs, nur ungerundet: {Angebot, Auftrag}.
     *
     * Für alles Bisherige genügen ganze Münzen - bei einem Gold Lotus für 555.555
     * ändert eine Nachkommastelle nichts. Beim Weiterverkaufen schon: Dort ist die
     * Spanne zwischen beiden Seiten oft selbst nur Bruchteile einer Münze groß, und
     * gerundet wird aus einem Gewinn von 0,4 entweder nichts oder das Doppelte.
     * Deshalb liegen die beiden Zahlen hier ein zweites Mal genau daneben.
     */
    private static volatile Map<String, double[]> tops = Map.of();
    /** Die Kaufaufträge je Ware: Aus ihnen kommt, was der Sofortverkauf einer Menge bringt */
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
     * "Jemand sieht gerade hin."
     *
     * Vom Fusions-Fenster bei jedem Bild gerufen. Solange das geschieht, wird geholt;
     * danach läuft es von selbst aus.
     */
    public static void wanted() {
        interestedAt = System.currentTimeMillis();
        tick();
    }

    /**
     * Im Takt des Spiels gerufen - holt, wenn die Einstellung es verlangt.
     *
     * Ohne sie geschieht hier nichts: Der schnelle Weg läuft dann nur, solange
     * eines der Profit-Fenster offen ist und sich selbst meldet.
     */
    public static void tickAlways() {
        if (!com.shokiteufel.shokimod.data.ModConfig.INSTANCE.chat.rareLoot.liveBazaarAlways) {
            return;
        }
        interestedAt = System.currentTimeMillis();
        tick();
    }

    /** Holt nach, wenn Bedarf besteht und der letzte Stand alt genug ist */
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

    /** Der frische Preis, oder null - dann gilt der Stand von GitHub */
    public static long[] priceOf(String bazaarId) {
        if (!fresh()) return null;
        return prices.get(bazaarId);
    }

    /**
     * Der Preis des obersten Eintrags einer Seite des Auftragsbuchs.
     *
     * @return 0, wenn es die Seite nicht gibt oder sie leer ist
     */
    private static double ersterPreis(JsonObject eintrag, String seite) {
        com.google.gson.JsonArray liste = eintrag.getAsJsonArray(seite);
        if (liste == null || liste.isEmpty()) return 0.0;
        if (!liste.get(0).isJsonObject()) return 0.0;
        JsonObject erster = liste.get(0).getAsJsonObject();
        if (erster.get("pricePerUnit") == null) return 0.0;
        return erster.get("pricePerUnit").getAsDouble();
    }

    /** Das günstigste Angebot auf die Nachkommastelle genau - 0, wenn nichts da ist */
    public static double cheapestOfferExact(String bazaarId) {
        if (!fresh()) return 0.0;
        double[] p = tops.get(bazaarId);
        return p == null ? 0.0 : p[0];
    }

    /** Die Kaufaufträge einer Ware, oder null ohne frischen Stand oder ohne Aufträge */
    static BazaarBook bidsOf(String bazaarId) {
        return fresh() ? books.get(bazaarId) : null;
    }

    /** Der höchste Auftrag auf die Nachkommastelle genau - 0, wenn nichts da ist */
    public static double highestBidExact(String bazaarId) {
        if (!fresh()) return 0.0;
        double[] p = tops.get(bazaarId);
        return p == null ? 0.0 : p[1];
    }

    /** Alle Waren, zu denen gerade ein frischer Stand vorliegt */
    public static java.util.Set<String> ids() {
        return fresh() ? prices.keySet() : java.util.Set.of();
    }

    /**
     * Das günstigste offene Verkaufsangebot - was eine eigene Verkaufsorder
     * unterbieten muss, um zuerst bedient zu werden.
     *
     * @return 0, wenn kein frischer Stand vorliegt oder niemand etwas anbietet
     */
    public static long cheapestOffer(String bazaarId) {
        long[] p = priceOf(bazaarId);
        return p == null || p.length < 5 ? 0L : p[4];
    }

    /**
     * Der höchste offene Kaufauftrag - was ein eigener Kaufauftrag überbieten muss.
     *
     * @return 0, wenn kein frischer Stand vorliegt oder niemand etwas sucht
     */
    public static long highestBid(String bazaarId) {
        long[] p = priceOf(bazaarId);
        return p == null || p.length < 6 ? 0L : p[5];
    }

    /**
     * Wie viele Stück an einem Tag verkauft werden, im Schnitt der letzten Woche.
     *
     * Hypixel führt keinen Tageswert, nur die Summe der letzten sieben Tage. Geteilt
     * durch sieben ist das eine brauchbare Auskunft darüber, ob sich eine Ware
     * überhaupt bewegt: Wer hundert Stück bauen will und sieht, dass täglich
     * fünfzig weggehen, weiß, dass er zwei Tage braucht.
     *
     * @return Stück je Tag, oder -1 wenn gerade keine frischen Zahlen vorliegen
     */
    public static long soldPerDay(String bazaarId) {
        long[] p = priceOf(bazaarId);
        return p == null || p.length < 3 ? -1 : p[2] / 7;
    }

    /** Dasselbe für die Kaufseite - wie viele Stück täglich gekauft werden */
    public static long boughtPerDay(String bazaarId) {
        long[] p = priceOf(bazaarId);
        return p == null || p.length < 4 ? -1 : p[3] / 7;
    }

    /** Liegt ein brauchbar frischer Stand vor? */
    public static boolean fresh() {
        return fetchedAt > 0 && System.currentTimeMillis() - fetchedAt < STALE_MILLIS;
    }

    /** Wie alt der frische Stand ist, in Sekunden. -1 heißt: keiner da */
    public static int ageSeconds() {
        if (fetchedAt == 0) return -1;
        return (int) ((System.currentTimeMillis() - fetchedAt) / 1000L);
    }

    private static void fetch() {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(URL))
                    .header("User-Agent", "ShokiMod")
                    // Ohne diesen Kopf schickt Hypixel dreieinhalb Megabyte statt
                    // fünfhundert Kilobyte. Der Java-Client fragt ihn nicht von
                    // selbst an und packt auch nicht selbst aus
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

            // Alle Waren behalten, nicht nur die Shards.
            //
            // Anfangs ging es hier allein um die Fusionen, und dreihundert Shards
            // waren alles, was gebraucht wurde. Inzwischen rechnen auch die
            // Handwerksrezepte damit, der Rare Loot und der Profit Tracker - für
            // die wäre ein Bazaar ohne ihre Waren nutzlos. Zweitausend Einträge
            // kosten ein paar hundert Kilobyte und sind damit billiger als ein
            // einziges erneutes Holen
            Map<String, long[]> frisch = new HashMap<>(4096);
            Map<String, double[]> genau = new HashMap<>(4096);
            Map<String, BazaarBook> aufträge = new HashMap<>(4096);
            for (String id : produkte.keySet()) {
                JsonObject eintrag = produkte.getAsJsonObject(id);
                if (eintrag == null) continue;
                JsonObject stand = eintrag.getAsJsonObject("quick_status");
                if (stand == null) continue;
                // Die Spitze des Auftragsbuchs, beide Seiten.
                //
                // quick_status liefert gewichtete Mittel über viele Aufträge. Für den
                // Sofortverkauf taugt das nicht (siehe BazaarBook), er kommt aus den
                // Aufträgen selbst. Für einen eigenen Auftrag zählt allein, wen man
                // überbieten oder unterbieten muss, und das ist der oberste Eintrag.
                //
                // Beim Gold Lotus lagen zwischen beidem 53.966 und 555.555 - das
                // Zwanzigfache. Ein Kaufauftrag zu 53.966 wird nie bedient, solange
                // jemand 555.555 bietet; die Rechnung stand auf einem Preis, den es
                // nicht gibt.
                //
                // Die Namen sind aus Sicht des Spielers gewählt: buy_summary sind die
                // Angebote, aus denen man kauft (aufsteigend), sell_summary die
                // Aufträge, in die man verkauft (absteigend).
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
                // Was in sieben Tagen über die Theke ging. Einen Tageswert führt
                // Hypixel nicht - die Woche ist das Feinste, was zu haben ist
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
     * Auspacken, falls komprimiert geliefert wurde.
     *
     * Manche Zwischenstationen packen von sich aus aus und lassen den Hinweis stehen,
     * andere lassen beides unberührt. Entschieden wird deshalb nach dem, was wirklich
     * ankommt: Eine gzip-Sendung beginnt immer mit denselben zwei Bytes.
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

    /** Eine Zeile für den Diagnosebericht */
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
