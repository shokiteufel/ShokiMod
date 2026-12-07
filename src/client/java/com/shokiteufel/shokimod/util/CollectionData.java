package com.shokiteufel.shokimod.util;

import com.google.gson.Gson;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Welche Collections es gibt, und wie viel ein Item davon einbringt.
 *
 * Zwei Fragen, zwei Quellen:
 *
 * Erstens die Liste der Collections - Hypixels eigene Ressourcen-Liste, ohne Schlüssel
 * abrufbar. Sie nennt zu jeder Kennung (HELIX_LOG, INK_SACK:3) den Namen aus dem Spiel
 * ("Helix Log", "Cocoa Beans") und die Kategorie.
 *
 * Zweitens die Umrechnung. In den Sack wandert selten das rohe Item, sondern die
 * verzauberte Fassung: ein Enchanted Helix Log zählt 160 Helix Log. Diese Zahl steht
 * nirgends als Zahl - sie steckt im Bauplan. Das NEU-Repo führt zu jedem Item sein
 * Rezept, und daraus fällt sie heraus: fünfmal 32 Helix Log ergeben ein verzaubertes.
 * Bei mehrfach verzauberten Sachen (Enchanted Diamond Block) geht es rekursiv weiter.
 *
 * Geholt wird nur, was tatsächlich vorkommt, und das Ergebnis bleibt auf der Platte.
 * Wer eine Stunde Helix-Bäume fällt, verursacht genau eine Anfrage.
 */
public final class CollectionData {

    /**
     * Eine Collection: Anzeigename, Kategorie (FARMING, MINING, ...) und ihre Stufen.
     *
     * Die Stufen sind die Mengen, ab denen Hypixel die nächste Belohnung gibt - für
     * Cobblestone 50, 100, 250, 1000 und so weiter. Sie stehen in derselben Liste wie
     * Name und Kategorie, also kosten sie keine zusätzliche Anfrage.
     */
    public record Collection(String id, String name, String category, List<Long> tiers) {
    }

    /**
     * Die nächste Stufe einer Collection.
     *
     * @param tier    die Nummer, wie sie im Spiel steht
     * @param needed  wie viel dafür insgesamt gebraucht wird
     * @param missing wie viel davon noch fehlt
     */
    public record Tier(int tier, long needed, long missing) {
    }

    /** Was ein Item einbringt: so viele Einheiten dieser Collection */
    public record Yield(String collectionId, long amount) {
    }

    private static final Gson GSON = new Gson();
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private static final String NEU_ITEM = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/items/%s.json";
    private static final String CACHE_FILE = "collection-recipes.json";
    private static final int MAX_DEPTH = 6;

    /** Kennung -> Collection. Gefüllt aus Hypixels Liste */
    private static final Map<String, Collection> collections = new ConcurrentHashMap<>();
    /** Anzeigename (klein) -> Kennung */
    private static final Map<String, String> byName = new ConcurrentHashMap<>();

    /** Item-Kennung -> "COLLECTION_ID:Anzahl". Auf der Platte, damit es nur einmal geholt wird */
    private static final Map<String, String> resolved = new ConcurrentHashMap<>();
    /** Was gerade geholt wird - damit dasselbe Item nicht zweimal gleichzeitig läuft */
    private static final Set<String> pending = ConcurrentHashMap.newKeySet();
    private static volatile boolean cacheRead = false;
    private static volatile boolean cacheDirty = false;

    public static final RemoteMap<Collection> FEED = new RemoteMap<>(
            "collections",
            "https://api.hypixel.net/v2/resources/skyblock/collections",
            "collections.json",
            24 * 60 * 60 * 1000L,
            CollectionData::parseCollections);

    private CollectionData() {
    }

    public static void prefetch() {
        FEED.prefetch();
    }

    public static boolean ready() {
        return FEED.ready();
    }

    /** Alle Collections, nach Kategorie und Namen geordnet */
    public static List<Collection> all() {
        FEED.prefetch();
        List<Collection> out = new ArrayList<>(collections.values());
        out.sort((a, b) -> {
            int byCategory = a.category().compareTo(b.category());
            return byCategory != 0 ? byCategory : a.name().compareToIgnoreCase(b.name());
        });
        return out;
    }

    public static Collection byId(String id) {
        FEED.prefetch();
        return id == null ? null : collections.get(id);
    }

    /**
     * Die nächste Stufe zu einem Stand, oder null.
     *
     * Null heißt: Die Liste kennt die Collection nicht, der Stand ist unbekannt, oder es
     * gibt keine höhere Stufe mehr. Alle drei Fälle sind "nichts anzuzeigen" - eine
     * geratene Stufe wäre schlechter als keine.
     */
    public static Tier nextTier(String id, long total) {
        Collection collection = byId(id);
        if (collection == null || total < 0) return null;

        List<Long> tiers = collection.tiers();
        for (int i = 0; i < tiers.size(); i++) {
            long needed = tiers.get(i);
            if (needed > total) return new Tier(i + 1, needed, needed - total);
        }
        return null;
    }

    /** Die Stufen einer Collection, aufsteigend. Fehlen sie, bleibt die Liste leer */
    private static List<Long> readTiers(JsonObject body) {
        com.google.gson.JsonArray tiers = body.getAsJsonArray("tiers");
        if (tiers == null || tiers.isEmpty()) return List.of();

        List<Long> out = new ArrayList<>(tiers.size());
        for (JsonElement entry : tiers) {
            if (!entry.isJsonObject()) continue;
            JsonObject tier = entry.getAsJsonObject();
            if (tier.get("amountRequired") == null) continue;
            out.add(tier.get("amountRequired").getAsLong());
        }
        out.sort(Long::compare);
        return List.copyOf(out);
    }

    /** Der Anzeigename, oder die Kennung wenn die Liste sie nicht kennt */
    public static String nameOf(String id) {
        Collection collection = byId(id);
        return collection == null ? id : collection.name();
    }

    /** Die Kennung zu einem Namen aus dem Spiel, oder null */
    public static String idForName(String displayName) {
        if (displayName == null) return null;
        FEED.prefetch();
        return byName.get(displayName.trim().toLowerCase(Locale.ROOT));
    }

    private static Map<String, Collection> parseCollections(JsonObject root) {
        Map<String, Collection> out = new LinkedHashMap<>();
        JsonObject categories = root.getAsJsonObject("collections");
        if (categories == null) return out;

        byName.clear();
        for (Map.Entry<String, JsonElement> category : categories.entrySet()) {
            if (!category.getValue().isJsonObject()) continue;
            JsonObject items = category.getValue().getAsJsonObject().getAsJsonObject("items");
            if (items == null) continue;
            for (Map.Entry<String, JsonElement> item : items.entrySet()) {
                if (!item.getValue().isJsonObject()) continue;
                JsonObject body = item.getValue().getAsJsonObject();
                String name = body.has("name") ? body.get("name").getAsString() : item.getKey();
                out.put(item.getKey(), new Collection(item.getKey(), name, category.getKey(),
                        readTiers(body)));
                byName.put(name.toLowerCase(Locale.ROOT), item.getKey());
            }
        }
        collections.clear();
        collections.putAll(out);
        return out;
    }

    // ---- Umrechnung über die Rezepte ----

    /**
     * Was ein Stück dieses Items für die Collection bringt.
     *
     * Null heißt: noch nicht bekannt. Der Bauplan wird dann im Hintergrund geholt; beim
     * nächsten Mal steht die Antwort da. Kein Warten im Tick, keine halbe Zählung -
     * lieber einmal nichts als eine falsche Zahl.
     */
    public static Yield yieldOf(String itemId) {
        if (itemId == null || itemId.isBlank()) return null;
        readCache();

        String id = normalise(itemId);
        if (collections.containsKey(id)) return new Yield(id, 1);

        String cached = resolved.get(id);
        if (cached != null) {
            if (isNegative(cached)) return null; // schon geholt, ergab nichts
            int split = cached.lastIndexOf(':');
            try {
                return new Yield(cached.substring(0, split), Long.parseLong(cached.substring(split + 1)));
            } catch (RuntimeException e) {
                resolved.remove(id);
            }
        }

        if (mayAsk(id) && pending.add(id)) {
            LOOKUPS.execute(() -> {
                try {
                    Yield found = fetchYield(id, 0);
                    resolved.put(id, found == null ? negative() : found.collectionId() + ":" + found.amount());
                    cacheDirty = true;
                    scheduleWrite();
                    if (found != null) {
                        ShokiMod.LOGGER.info("[Collections] {} = {} x {}", id, found.amount(), found.collectionId());
                    }
                } catch (RuntimeException e) {
                    failedAt.put(id, System.currentTimeMillis());
                    ShokiMod.LOGGER.warn("[Collections] Bauplan von {} nicht lesbar: {}", id, e.toString());
                } finally {
                    pending.remove(id);
                }
            });
        }
        return null;
    }

    /**
     * Sammel-Collections: viele Items, eine Collection.
     *
     * Gemstones sind der Fall dafür. Saphir, Bernstein, Jade und die anderen zahlen alle
     * auf dieselbe Collection ein, und keiner ihrer Bäupläne führt dorthin. Die Regel
     * gilt nur für die unterste Stufe (Rough); die höheren finden von selbst dorthin,
     * weil ihr Bauplan sie in Rough zerlegt.
     */
    private static final Map<java.util.regex.Pattern, String> BASE_ALIASES = Map.of(
            java.util.regex.Pattern.compile("^ROUGH_[A-Z]+_GEM$"), "GEMSTONE_COLLECTION");

    /** Die Collection, auf die ein Item ohne eigenen Bauplan einzahlt, oder null */
    private static String aliasCollection(String itemId) {
        for (Map.Entry<java.util.regex.Pattern, String> entry : BASE_ALIASES.entrySet()) {
            if (entry.getKey().matcher(itemId).matches() && collections.containsKey(entry.getValue())) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** Holt den Bauplan und geht ihn hinunter, bis eine Collection erreicht ist */
    /**
     * Eine Stufe auf dem Weg nach oben: was dabei herauskommt, und wie viele der
     * Vorstufe eines davon ergeben.
     */
    public record Step(String itemId, long perStep) {
    }

    /**
     * Der Weg von einer Ware zu einer höheren, Stufe für Stufe.
     *
     * Von Bone zu Enchanted Bone Block sind das zwei Stufen - 160 Bones ergeben ein
     * Enchanted Bone, 160 davon einen Block. Wer nur bis zum Enchanted Bone will, bekommt
     * eine Stufe. Die leere Liste heißt "kein Weg" oder "noch nicht nachgesehen": Der
     * Bauplan wird im Hintergrund geholt und liegt danach auf der Platte.
     *
     * Die Stufen stehen in der Reihenfolge, in der man sie craftet.
     */
    public static List<Step> chain(String from, String to) {
        if (from == null || to == null || from.isBlank() || to.isBlank()) return List.of();
        String a = normalise(from);
        String b = normalise(to);
        if (a.equals(b)) return List.of();

        readCache();
        String key = a + ">" + b;
        String cached = resolved.get(key);
        if (cached != null && isNegative(cached)) return List.of();
        if (cached != null) {
            List<Step> steps = parseChain(cached);
            // Leer und leer sind zweierlei: "" heißt "es gibt keinen Weg", ein Text, der
            // sich nicht lesen lässt, heißt "alte Schreibweise" - die wird neu geholt
            if (!steps.isEmpty() || cached.isEmpty()) return steps;
            resolved.remove(key);
        }

        if (mayAsk(key) && pending.add(key)) {
            LOOKUPS.execute(() -> {
                try {
                    List<Step> found = fetchChain(a, b, 0);
                    resolved.put(key, found == null ? negative() : writeChain(found));
                    cacheDirty = true;
                    scheduleWrite();
                    if (found != null) ShokiMod.LOGGER.info("[Collections] {} -> {}: {}", a, b, found);
                } catch (RuntimeException e) {
                    failedAt.put(key, System.currentTimeMillis());
                    ShokiMod.LOGGER.warn("[Collections] Bauplan von {} nicht lesbar: {}", b, e.toString());
                } finally {
                    pending.remove(key);
                }
            });
        }
        return List.of();
    }

    /**
     * Wie viele Stück von {@code from} in einem {@code to} stecken - oder -1.
     *
     * Das Produkt aller Stufen dazwischen: 160 mal 160 sind die 25.600 Bones eines
     * Enchanted Bone Block. Minus eins heißt "die beiden haben nichts miteinander zu
     * tun" oder "der Bauplan wird gerade geholt".
     */
    public static long ratio(String from, String to) {
        if (from != null && from.equals(to)) return 1;

        List<Step> weg = chain(from, to);
        if (weg.isEmpty()) return -1;

        long gesamt = 1;
        for (Step step : weg) gesamt *= Math.max(1, step.perStep());
        return gesamt;
    }

    /** "ENCHANTED_BONE:160|ENCHANTED_BONE_BLOCK:160" */
    private static String writeChain(List<Step> steps) {
        StringBuilder text = new StringBuilder();
        for (Step step : steps) {
            if (!text.isEmpty()) text.append('|');
            text.append(step.itemId()).append(':').append(step.perStep());
        }
        return text.toString();
    }

    private static List<Step> parseChain(String text) {
        if (text == null || text.isEmpty()) return List.of();

        List<Step> out = new ArrayList<>();
        for (String teil : text.split("\\|")) {
            int doppelpunkt = teil.lastIndexOf(':');
            if (doppelpunkt <= 0) return List.of();
            try {
                out.add(new Step(teil.substring(0, doppelpunkt), Long.parseLong(teil.substring(doppelpunkt + 1))));
            } catch (NumberFormatException e) {
                return List.of();
            }
        }
        return List.copyOf(out);
    }

    /** Den Bauplan hinunter, bis die gesuchte Ware darin steht - und den Weg mitschreiben */
    private static List<Step> fetchChain(String from, String to, int depth) {
        if (depth >= MAX_DEPTH || from.equals(to)) return null;

        JsonObject item = fetchItem(to);
        if (item == null) return null;

        Map<String, Long> ingredients = new HashMap<>();
        long output = 1;
        collectIngredients(item.getAsJsonObject("recipe"), ingredients);
        if (ingredients.isEmpty() && item.has("recipes") && item.get("recipes").isJsonArray()) {
            for (JsonElement element : item.getAsJsonArray("recipes")) {
                if (!element.isJsonObject()) continue;
                JsonObject recipe = element.getAsJsonObject();
                Map<String, Long> single = new HashMap<>();
                collectIngredients(recipe, single);
                if (!single.isEmpty()) {
                    ingredients = single;
                    output = outputCount(recipe);
                    break;
                }
            }
        }
        if (ingredients.isEmpty()) return null;

        // Steht die gesuchte Ware direkt im Bauplan, ist der Weg eine einzige Stufe
        Long direkt = ingredients.get(from);
        if (direkt != null) return List.of(new Step(to, Math.max(1, direkt / Math.max(1, output))));

        // Sonst weiter über die Zutat, von der am meisten hineingeht
        Map.Entry<String, Long> main = null;
        for (Map.Entry<String, Long> entry : ingredients.entrySet()) {
            if (main == null || entry.getValue() > main.getValue()) main = entry;
        }
        if (main == null || main.getKey().equals(to)) return null;

        List<Step> davor = fetchChain(from, main.getKey(), depth + 1);
        if (davor == null) return null;

        List<Step> out = new ArrayList<>(davor);
        out.add(new Step(to, Math.max(1, main.getValue() / Math.max(1, output))));
        return out;
    }

    private static Yield fetchYield(String itemId, int depth) {
        if (depth >= MAX_DEPTH) return null;
        if (collections.containsKey(itemId)) return new Yield(itemId, 1);

        String alias = aliasCollection(itemId);
        if (alias != null) return new Yield(alias, 1);

        JsonObject item = fetchItem(itemId);
        if (item == null) return null;

        Map<String, Long> ingredients = new HashMap<>();
        long output = 1;
        collectIngredients(item.getAsJsonObject("recipe"), ingredients);
        if (ingredients.isEmpty() && item.has("recipes") && item.get("recipes").isJsonArray()) {
            for (JsonElement element : item.getAsJsonArray("recipes")) {
                if (!element.isJsonObject()) continue;
                JsonObject recipe = element.getAsJsonObject();
                Map<String, Long> single = new HashMap<>();
                collectIngredients(recipe, single);
                // Das erste brauchbare Rezept genügt; mehrere Wege enden beim selben Rohstoff
                if (!single.isEmpty()) {
                    ingredients = single;
                    output = outputCount(recipe);
                    break;
                }
            }
        }
        if (ingredients.isEmpty()) return null;

        // Der Rohstoff, von dem am meisten hineingeht, bestimmt die Collection
        Map.Entry<String, Long> main = null;
        for (Map.Entry<String, Long> entry : ingredients.entrySet()) {
            if (main == null || entry.getValue() > main.getValue()) main = entry;
        }
        if (main == null || main.getKey().equals(itemId)) return null;

        Yield base = fetchYield(main.getKey(), depth + 1);
        if (base == null) return null;
        // Ein Bauplan, der zwei Stück auswirft, bringt je Stück nur die Hälfte
        long perPiece = Math.max(1, base.amount() * main.getValue() / Math.max(1, output));
        return new Yield(base.collectionId(), perPiece);
    }

    /** Wie viele Stück ein Bauplan auswirft. Ohne Angabe eines */
    private static long outputCount(JsonObject recipe) {
        try {
            return recipe.has("count") && recipe.get("count").isJsonPrimitive()
                    ? Math.max(1, recipe.get("count").getAsLong()) : 1;
        } catch (RuntimeException e) {
            return 1;
        }
    }

    /** Die neun Felder eines Bauplans zusammenzählen: "HELIX_LOG:32" fünfmal ergibt 160 */
    private static void collectIngredients(JsonObject recipe, Map<String, Long> out) {
        if (recipe == null) return;
        for (String row : new String[]{"A", "B", "C"}) {
            for (int column = 1; column <= 3; column++) {
                JsonElement slot = recipe.get(row + column);
                if (slot == null || !slot.isJsonPrimitive()) continue;
                String text = slot.getAsString().trim();
                if (text.isEmpty()) continue;
                int split = text.lastIndexOf(':');
                String id = split < 0 ? text : text.substring(0, split);
                long amount = 1;
                if (split >= 0) {
                    try {
                        amount = Long.parseLong(text.substring(split + 1));
                    } catch (NumberFormatException e) {
                        id = text;
                    }
                }
                out.merge(normalise(id), amount, Long::sum);
            }
        }
    }

    /**
     * Das NEU-Repo schreibt Varianten mit Bindestrich (INK_SACK-3), Hypixel mit
     * Doppelpunkt (INK_SACK:3). Dieselbe Sache, zwei Schreibweisen.
     */
    private static String normalise(String id) {
        String out = id.trim().toUpperCase(Locale.ROOT);
        int dash = out.lastIndexOf('-');
        if (dash > 0 && dash < out.length() - 1 && Character.isDigit(out.charAt(dash + 1))) {
            out = out.substring(0, dash) + ":" + out.substring(dash + 1);
        }
        return out;
    }

    /**
     * Der Bauplan einer Ware aus dem NEU-Repo.
     *
     * Null heißt "die gibt es dort nicht" - das ist eine Antwort und wird gemerkt. Eine
     * Ausnahme heißt "gerade nicht erreichbar", und die wird nicht gemerkt: Sonst hätte
     * eine Minute ohne Netz zur Folge, dass eine Ware für immer als unumrechenbar gilt.
     * Genau das ist beim Prüfen passiert - zwölf Anfragen auf einmal, ein paar liefen
     * ins Leere, und danach stand für Rough-zu-Fine dauerhaft "weiß ich nicht".
     */
    private static JsonObject fetchItem(String itemId) {
        String url = String.format(NEU_ITEM, itemId.replace(":", "-"));
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .header("User-Agent", "ShokiMod")
                    .timeout(TIMEOUT)
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404) return null;
            if (response.statusCode() != 200) {
                throw new IllegalStateException("NEU repo answered " + response.statusCode());
            }
            return GSON.fromJson(response.body(), JsonObject.class);
        } catch (IOException e) {
            throw new IllegalStateException("NEU repo not reachable: " + e, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while reading the recipe of " + itemId, e);
        }
    }

    // ---- Ablage auf der Platte ----

    /**
     * Die Ablage einmal einlesen.
     *
     * Der schnelle Weg steht vor dem Schloss: {@link #chain} wird vom Zeichenfaden gerufen, und {@link #writeCache} hält das Schloss,
     * solange es die ganze Ablage auf die Platte schreibt. Wer hier nur "ist schon gelesen" fragen will und trotzdem auf das Schloss
     * wartet, steht so lange still, wie die Platte braucht - das war ein Standbild im Profit Tracker, jedes Mal, wenn im Hintergrund
     * ein Bauplan ankam.
     */
    private static void readCache() {
        if (cacheRead) return;
        readCacheOnce();
    }

    private static synchronized void readCacheOnce() {
        if (cacheRead) return;
        cacheRead = true;
        Path file = ModPaths.configDir().resolve(CACHE_FILE);
        if (!Files.exists(file)) return;
        try {
            JsonObject root = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), JsonObject.class);
            if (root == null) return;
            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                if (!entry.getValue().isJsonPrimitive()) continue;
                String value = entry.getValue().getAsString();
                // Ein "gibt es nicht" gilt nur zwei Tage. Für immer gemerkt, blieb eine Stufe
                // für immer unbekannt, wenn das Repo sie damals noch nicht führte - oder
                // wenn die Antwort an einem schlechten Tag ausfiel. Ältere Einträge und die
                // alte Schreibweise (leerer Text) fallen hier heraus und werden neu geholt
                if (isNegative(value) && !freshNegative(value)) continue;
                resolved.put(entry.getKey(), value);
            }
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.warn("[Collections] Rezept-Ablage nicht lesbar: {}", e.toString());
        }
    }

    private static synchronized void writeCache() {
        if (!cacheDirty) return;
        cacheDirty = false;
        try {
            Files.writeString(ModPaths.configDir().resolve(CACHE_FILE), GSON.toJson(resolved), StandardCharsets.UTF_8);
        } catch (IOException e) {
            ShokiMod.LOGGER.warn("[Collections] Rezept-Ablage nicht schreibbar: {}", e.toString());
        }
    }

    /**
     * Die Ablage bald schreiben - einmal für alles, was bis dahin ankommt.
     *
     * Vorher schrieb jeder fertige Bauplan die ganze Ablage neu: Beim ersten Blick auf einen großen Gesamtstand sind das
     * Tausende Antworten, also Tausende Schreibvorgänge hintereinander. Jetzt sammeln sie sich für ein paar Sekunden.
     */
    private static final java.util.concurrent.atomic.AtomicBoolean writeScheduled =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final long WRITE_DELAY_SECONDS = 5L;

    private static void scheduleWrite() {
        if (!writeScheduled.compareAndSet(false, true)) return;
        LOOKUPS.schedule(() -> {
            writeScheduled.set(false);
            writeCache();
        }, WRITE_DELAY_SECONDS, java.util.concurrent.TimeUnit.SECONDS);
    }

    /**
     * Wer die Baupläne holt: wenige Fäden, nicht einer je Frage.
     *
     * Vorher startete jede offene Frage einen eigenen Faden mit eigener Netzanfrage - beim ersten Blick auf einen großen
     * Gesamtstand waren das über dreitausend in einer Minute. Vier arbeiten die Fragen jetzt der Reihe nach ab.
     */
    private static final java.util.concurrent.ScheduledThreadPoolExecutor LOOKUPS = newLookupPool();

    private static java.util.concurrent.ScheduledThreadPoolExecutor newLookupPool() {
        java.util.concurrent.ScheduledThreadPoolExecutor pool = new java.util.concurrent.ScheduledThreadPoolExecutor(4, task -> {
            Thread thread = new Thread(task, "ShokiMod craft chain");
            thread.setDaemon(true);
            return thread;
        });
        pool.setRemoveOnCancelPolicy(true);
        return pool;
    }

    /** Wann ein Abruf zuletzt gescheitert ist - eine Minute lang wird nicht von vorn begonnen */
    private static final Map<String, Long> failedAt = new ConcurrentHashMap<>();
    private static final long RETRY_AFTER_MILLIS = 60_000L;

    /** Darf diese Frage jetzt gestellt werden? Nein, wenn sie gerade eben gescheitert ist (kein Netz, Repo gestört) */
    private static boolean mayAsk(String key) {
        Long failed = failedAt.get(key);
        if (failed == null) return true;
        if (System.currentTimeMillis() - failed >= RETRY_AFTER_MILLIS) {
            failedAt.remove(key);
            return true;
        }
        return false;
    }

    private static final String NEGATIVE = "!";
    private static final long NEGATIVE_DAYS = 2;

    /** "Geholt, ergab nichts" - mit dem Tag, damit es verfallen kann */
    private static String negative() {
        return NEGATIVE + (System.currentTimeMillis() / 86_400_000L);
    }

    private static boolean isNegative(String value) {
        return value.isEmpty() || value.startsWith(NEGATIVE);
    }

    private static boolean freshNegative(String value) {
        if (!value.startsWith(NEGATIVE)) return false;
        try {
            return System.currentTimeMillis() / 86_400_000L - Long.parseLong(value.substring(1)) <= NEGATIVE_DAYS;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Für den Diagnosebericht */
    public static String status() {
        return "collections: " + (FEED.ready() ? collections.size() + " known" : "EMPTY")
                + ", " + resolved.size() + " recipes cached";
    }
}
