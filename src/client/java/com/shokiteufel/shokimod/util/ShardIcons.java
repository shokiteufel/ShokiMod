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
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The head textures of the hunting shards.
 *
 * In the game a shard is a head with the face of the mob. Hypixel's item list and
 * the server pack do not know the shards; the NEU repo on GitHub does - but there
 * the Ghost Shard is named after its attribute, ATTRIBUTE_SHARD_VEIL, not
 * after the mob. The bridge is a table in the same repo that gives the NEU name for every
 * Bazaar ID (SHARD_GHOST).
 *
 * So two steps: the table once a day, then per shard, on first need,
 * its file with the texture. Both end up on disk and are not fetched again
 * after that. Everything runs in separate threads; whoever asks for a texture gets
 * an answer immediately - "not there yet" if need be.
 */
public final class ShardIcons {

    private static final String REPO = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/";
    private static final String TEXTURE_DIR = "shard-heads";
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private static final Gson GSON = new Gson();

    /** SkullOwner.Properties.textures[0].Value in the old NBT text of the repo */
    private static final Pattern TEXTURE_VALUE = Pattern.compile("Value:\"([A-Za-z0-9+/=]+)\"");

    /** Bazaar ID to NEU name, from constants/attribute_shards.json */
    public static final RemoteMap<String> INDEX = new RemoteMap<>(
            "shard index",
            REPO + "constants/attribute_shards.json",
            "shard-index.json",
            24 * 60 * 60 * 1000L,
            ShardIcons::parseIndex);

    private static final Map<String, String> textures = new ConcurrentHashMap<>();
    private static final Set<String> loading = ConcurrentHashMap.newKeySet();
    private static final Set<String> missing = ConcurrentHashMap.newKeySet();

    /** Resolved reversals: NEU name in the inventory to the Bazaar ID */
    private static final Map<String, String> bazaarByInternal = new ConcurrentHashMap<>();

    private ShardIcons() {
    }

    /**
     * The Bazaar ID for a shard from the inventory.
     *
     * In the inventory a shard is named after its attribute (ATTRIBUTE_SHARD_COCOON_CHANCE;1 is the
     * Primordial Shard), the Bazaar carries it by name (SHARD_PRIMORDIAL). Without this
     * bridge the box found no price for a shard that dropped into the inventory without a chat line.
     * Null as long as the table is not there yet or the shard is missing from it.
     */
    public static String bazaarIdOf(String internalId) {
        if (internalId == null || !internalId.startsWith("ATTRIBUTE_SHARD_")) return null;
        String cached = bazaarByInternal.get(internalId);
        if (cached != null) return cached;
        INDEX.prefetch();

        String bare = internalId.indexOf(';') > 0 ? internalId.substring(0, internalId.indexOf(';')) : internalId;
        for (String bazaar : INDEX.keys()) {
            String internal = INDEX.get(bazaar);
            if (internal == null) continue;
            String other = internal.indexOf(';') > 0 ? internal.substring(0, internal.indexOf(';')) : internal;
            if (other.equals(bare)) {
                bazaarByInternal.put(internalId, bazaar);
                return bazaar;
            }
        }
        return null;
    }

    /**
     * The Base64 texture of a shard, or null if it is not there yet.
     *
     * The first call triggers the loading; a later one then gets it.
     */
    public static String texture(String bazaarId) {
        if (bazaarId == null || !bazaarId.startsWith("SHARD_")) return null;

        String cached = textures.get(bazaarId);
        if (cached != null) return cached;
        if (missing.contains(bazaarId)) return null;

        String fromDisk = readDisk(bazaarId);
        if (fromDisk != null) {
            textures.put(bazaarId, fromDisk);
            return fromDisk;
        }

        String neuName = INDEX.get(bazaarId);
        if (neuName == null) return null;
        if (loading.add(bazaarId)) {
            Thread worker = new Thread(() -> fetchTexture(bazaarId, neuName), "ShokiMod shard head " + bazaarId);
            worker.setDaemon(true);
            worker.start();
        }
        return null;
    }

    private static void fetchTexture(String bazaarId, String neuName) {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(REPO + "items/" + neuName + ".json"))
                    .header("User-Agent", "ShokiMod")
                    .timeout(TIMEOUT)
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                ShokiMod.LOGGER.warn("[ShokiMod] No repo entry for {} ({}): HTTP {}", bazaarId, neuName, response.statusCode());
                missing.add(bazaarId);
                return;
            }

            JsonObject item = GSON.fromJson(response.body(), JsonObject.class);
            String nbt = item != null && item.has("nbttag") ? item.get("nbttag").getAsString() : "";
            Matcher matcher = TEXTURE_VALUE.matcher(nbt);
            if (!matcher.find()) {
                ShokiMod.LOGGER.warn("[ShokiMod] Repo entry for {} carries no head texture.", bazaarId);
                missing.add(bazaarId);
                return;
            }

            String texture = matcher.group(1);
            textures.put(bazaarId, texture);
            writeDisk(bazaarId, texture);
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not load head texture for {}: {}", bazaarId, e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            loading.remove(bazaarId);
        }
    }

    /** attributes[].bazaarName -> attributes[].internalName */
    private static Map<String, String> parseIndex(JsonObject root) {
        Map<String, String> out = new HashMap<>();
        if (!root.has("attributes") || !root.get("attributes").isJsonArray()) return out;

        JsonArray attributes = root.getAsJsonArray("attributes");
        for (JsonElement element : attributes) {
            if (!element.isJsonObject()) continue;
            JsonObject entry = element.getAsJsonObject();
            if (!entry.has("bazaarName") || !entry.has("internalName")) continue;

            String bazaar = entry.get("bazaarName").getAsString();
            String internal = entry.get("internalName").getAsString();
            if (!bazaar.isBlank() && !internal.isBlank()) out.put(bazaar, internal);
        }
        return out;
    }

    private static Path diskFile(String bazaarId) {
        return ModPaths.configDir().resolve(TEXTURE_DIR).resolve(bazaarId + ".txt");
    }

    private static String readDisk(String bazaarId) {
        Path file = diskFile(bazaarId);
        if (!Files.exists(file)) return null;
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8).trim();
            return text.isEmpty() ? null : text;
        } catch (IOException e) {
            return null;
        }
    }

    private static void writeDisk(String bazaarId, String texture) {
        try {
            Path file = diskFile(bazaarId);
            Files.createDirectories(file.getParent());
            Files.writeString(file, texture, StandardCharsets.UTF_8);
        } catch (IOException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not store head texture for {}: {}", bazaarId, e.toString());
        }
    }
}
