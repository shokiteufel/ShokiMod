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
 * Which collections there are, and how much an item contributes to them.
 *
 * Two questions, two sources:
 *
 * First, the list of collections - Hypixel's own resource list, retrievable without a key.
 * For every ID (HELIX_LOG, INK_SACK:3) it names the in-game name
 * ("Helix Log", "Cocoa Beans") and the category.
 *
 * Second, the conversion. It is rarely the raw item that goes into the sack, but the
 * enchanted version: an Enchanted Helix Log counts as 160 Helix Log. This number is
 * nowhere stated as a number - it is hidden in the recipe. The NEU repo keeps the recipe
 * of every item, and the number falls out of it: five times 32 Helix Log yield an enchanted one.
 * For multiply enchanted things (Enchanted Diamond Block) it continues recursively.
 *
 * Only what actually occurs is fetched, and the result stays on disk.
 * Whoever chops Helix trees for an hour causes exactly one request.
 */
public final class CollectionData {

    /**
     * A collection: display name, category (FARMING, MINING, ...) and its tiers.
     *
     * The tiers are the amounts from which Hypixel gives the next reward - for
     * Cobblestone 50, 100, 250, 1000 and so on. They are in the same list as
     * name and category, so they cost no additional request.
     */
    public record Collection(String id, String name, String category, List<Long> tiers) {
    }

    /**
     * The next tier of a collection.
     *
     * @param tier    the number as it appears in the game
     * @param needed  how much is needed for it in total
     * @param missing how much of that is still missing
     */
    public record Tier(int tier, long needed, long missing) {
    }

    /** What an item contributes: this many units of this collection */
    public record Yield(String collectionId, long amount) {
    }

    private static final Gson GSON = new Gson();
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private static final String NEU_ITEM = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/items/%s.json";
    private static final String CACHE_FILE = "collection-recipes.json";
    private static final int MAX_DEPTH = 6;

    /** ID -> collection. Filled from Hypixel's list */
    private static final Map<String, Collection> collections = new ConcurrentHashMap<>();
    /** Display name (lowercase) -> ID */
    private static final Map<String, String> byName = new ConcurrentHashMap<>();

    /** Item ID -> "COLLECTION_ID:count". On disk, so that it is only fetched once */
    private static final Map<String, String> resolved = new ConcurrentHashMap<>();
    /** What is currently being fetched - so that the same item does not run twice at once */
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

    /** All collections, sorted by category and name */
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
     * The next tier for a given count, or null.
     *
     * Null means: the list does not know the collection, the count is unknown, or there
     * is no higher tier anymore. All three cases are "nothing to show" - a
     * guessed tier would be worse than none.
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

    /** The tiers of a collection, ascending. If they are missing, the list stays empty */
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

    /** The display name, or the ID if the list does not know it */
    public static String nameOf(String id) {
        Collection collection = byId(id);
        return collection == null ? id : collection.name();
    }

    /** The ID for a name from the game, or null */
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

    // ---- Conversion via the recipes ----

    /**
     * What one piece of this item brings for the collection.
     *
     * Null means: not known yet. The recipe is then fetched in the background; the
     * next time the answer is there. No waiting in the tick, no half counting
     * - better nothing for once than a wrong number.
     */
    public static Yield yieldOf(String itemId) {
        if (itemId == null || itemId.isBlank()) return null;
        readCache();

        String id = normalise(itemId);
        if (collections.containsKey(id)) return new Yield(id, 1);

        String cached = resolved.get(id);
        if (cached != null) {
            if (isNegative(cached)) return null; // already fetched, yielded nothing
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
                    ShokiMod.LOGGER.warn("[Collections] Recipe of {} not readable: {}", id, e.toString());
                } finally {
                    pending.remove(id);
                }
            });
        }
        return null;
    }

    /**
     * Pooled collections: many items, one collection.
     *
     * Gemstones are the case for this. Sapphire, Amber, Jade and the others all pay
     * into the same collection, and none of their recipes leads there. The rule
     * only applies to the lowest tier (Rough); the higher ones find their way there by themselves,
     * because their recipe breaks them down into Rough.
     */
    private static final Map<java.util.regex.Pattern, String> BASE_ALIASES = Map.of(
            java.util.regex.Pattern.compile("^ROUGH_[A-Z]+_GEM$"), "GEMSTONE_COLLECTION");

    /** The collection that an item without its own recipe pays into, or null */
    private static String aliasCollection(String itemId) {
        for (Map.Entry<java.util.regex.Pattern, String> entry : BASE_ALIASES.entrySet()) {
            if (entry.getKey().matcher(itemId).matches() && collections.containsKey(entry.getValue())) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** Fetches the recipe and walks down it until a collection is reached */
    /**
     * One step on the way up: what comes out of it, and how many of the
     * previous stage yield one of them.
     */
    public record Step(String itemId, long perStep) {
    }

    /**
     * The way from one product to a higher one, step by step.
     *
     * From Bone to Enchanted Bone Block there are two steps - 160 Bones yield one
     * Enchanted Bone, 160 of those one block. Whoever only wants to get to Enchanted Bone gets
     * one step. The empty list means "no way" or "not looked up yet": the
     * recipe is fetched in the background and is on disk afterwards.
     *
     * The steps are in the order in which you craft them.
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
            // Empty and empty are two different things: "" means "there is no way", a text that
            // cannot be read means "old spelling" - that one is fetched again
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
                    ShokiMod.LOGGER.warn("[Collections] Recipe of {} not readable: {}", b, e.toString());
                } finally {
                    pending.remove(key);
                }
            });
        }
        return List.of();
    }

    /**
     * How many pieces of {@code from} are in one {@code to} - or -1.
     *
     * The product of all steps in between: 160 times 160 are the 25,600 Bones of an
     * Enchanted Bone Block. Minus one means "the two have nothing to do with each
     * other" or "the recipe is currently being fetched".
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

    /** Down the recipe until the product searched for is in it - and record the way */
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

        // If the product searched for is directly in the recipe, the way is a single step
        Long direkt = ingredients.get(from);
        if (direkt != null) return List.of(new Step(to, Math.max(1, direkt / Math.max(1, output))));

        // Otherwise continue via the ingredient of which the most goes in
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
                // The first usable recipe is enough; several ways end at the same raw material
                if (!single.isEmpty()) {
                    ingredients = single;
                    output = outputCount(recipe);
                    break;
                }
            }
        }
        if (ingredients.isEmpty()) return null;

        // The raw material of which the most goes in determines the collection
        Map.Entry<String, Long> main = null;
        for (Map.Entry<String, Long> entry : ingredients.entrySet()) {
            if (main == null || entry.getValue() > main.getValue()) main = entry;
        }
        if (main == null || main.getKey().equals(itemId)) return null;

        Yield base = fetchYield(main.getKey(), depth + 1);
        if (base == null) return null;
        // A recipe that outputs two pieces brings only half per piece
        long perPiece = Math.max(1, base.amount() * main.getValue() / Math.max(1, output));
        return new Yield(base.collectionId(), perPiece);
    }

    /** How many pieces a recipe outputs. Without a statement, one */
    private static long outputCount(JsonObject recipe) {
        try {
            return recipe.has("count") && recipe.get("count").isJsonPrimitive()
                    ? Math.max(1, recipe.get("count").getAsLong()) : 1;
        } catch (RuntimeException e) {
            return 1;
        }
    }

    /** Add up the nine slots of a recipe: "HELIX_LOG:32" five times yields 160 */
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
     * The NEU repo writes variants with a hyphen (INK_SACK-3), Hypixel with a
     * colon (INK_SACK:3). Same thing, two spellings.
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
     * The recipe of a product from the NEU repo.
     *
     * Null means "it does not exist there" - that is an answer and is remembered. An
     * exception means "currently not reachable", and that is not remembered: otherwise
     * a minute without network would result in a product being considered unconvertible forever.
     * Exactly that happened during testing - twelve requests at once, a few came
     * up empty, and after that Rough-to-Fine permanently said "I don't know".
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

    // ---- Storage on disk ----

    /**
     * Read in the storage once.
     *
     * The fast path comes before the lock: {@link #chain} is called by the render thread, and {@link #writeCache} holds the lock
     * while it writes the whole storage to disk. Whoever only wants to ask "has it been read already" here and still waits for the
     * lock stands still for as long as the disk takes - that was a freeze in the Profit Tracker, every time a recipe
     * arrived in the background.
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
                // A "does not exist" is only valid for two days. Remembered forever, a tier stayed
                // unknown forever if the repo did not have it back then - or
                // if the answer failed on a bad day. Older entries and the
                // old spelling (empty text) drop out here and are fetched again
                if (isNegative(value) && !freshNegative(value)) continue;
                resolved.put(entry.getKey(), value);
            }
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.warn("[Collections] Recipe storage not readable: {}", e.toString());
        }
    }

    private static synchronized void writeCache() {
        if (!cacheDirty) return;
        cacheDirty = false;
        try {
            Files.writeString(ModPaths.configDir().resolve(CACHE_FILE), GSON.toJson(resolved), StandardCharsets.UTF_8);
        } catch (IOException e) {
            ShokiMod.LOGGER.warn("[Collections] Recipe storage not writable: {}", e.toString());
        }
    }

    /**
     * Write the storage soon - once for everything that arrives until then.
     *
     * Before, every finished recipe rewrote the whole storage: at the first look at a large grand total these are
     * thousands of answers, so thousands of write operations one after another. Now they accumulate for a few seconds.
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
     * Who fetches the recipes: a few threads, not one per question.
     *
     * Before, every open question started its own thread with its own network request - at the first look at a large
     * grand total that was over three thousand in one minute. Four now work through the questions one after another.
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

    /** When a request last failed - for one minute it is not started from scratch */
    private static final Map<String, Long> failedAt = new ConcurrentHashMap<>();
    private static final long RETRY_AFTER_MILLIS = 60_000L;

    /** May this question be asked now? No, if it just failed (no network, repo disrupted) */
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

    /** "Fetched, yielded nothing" - with the day, so that it can expire */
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

    /** For the diagnostic report */
    public static String status() {
        return "collections: " + (FEED.ready() ? collections.size() + " known" : "EMPTY")
                + ", " + resolved.size() + " recipes cached";
    }
}
