package com.shokiteufel.shokimod.util;

import com.google.gson.Gson;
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
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The head textures of the pets as they lie in the inventory: BABY_YETI;3.
 *
 * A pet is a head with the face of the animal. Hypixel's item list does not carry pets;
 * the NEU repo has a file per pet and rarity under items/BABY_YETI;3.json, in
 * whose NBT the texture is. The same procedure as for the hunting shards (ShardIcons):
 * fetch in the background on first need, put it on disk, never fetch it again after that.
 *
 * Not every rarity has its own file in the repo. The face is the same at all tiers,
 * so for a missing file the search jumps to the other tiers.
 */
public final class PetHeads {

    private static final String REPO = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/items/";
    private static final String TEXTURE_DIR = "pet-heads";
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private static final Gson GSON = new Gson();
    private static final Pattern TEXTURE_VALUE = Pattern.compile("Value:\"([A-Za-z0-9+/=]+)\"");
    /** A pet in the inventory: name in uppercase, semicolon, rarity 0 to 5 */
    private static final Pattern PET_ID = Pattern.compile("^([A-Z0-9_]+);([0-5])$");

    private static final Map<String, String> textures = new ConcurrentHashMap<>();
    private static final Set<String> loading = ConcurrentHashMap.newKeySet();
    private static final Set<String> missing = ConcurrentHashMap.newKeySet();
    /** Pet -> earliest time for the next attempt after the network failed (no find, but also no "does not exist") */
    private static final Map<String, Long> retryAt = new ConcurrentHashMap<>();
    private static final long RETRY_MILLIS = 30_000L;

    private PetHeads() {
    }

    /**
     * Is this the ID of a pet?
     *
     * Books, runes and attribute shards also carry a semicolon, but with other
     * prefixes and suffixes - they are filtered out here.
     */
    public static boolean isPet(String itemId) {
        if (itemId == null) return false;
        if (itemId.startsWith("ENCHANTMENT_") || itemId.startsWith("ATTRIBUTE_SHARD_")
                || itemId.startsWith("POTION_") || itemId.contains("_RUNE;")) {
            return false;
        }
        return PET_ID.matcher(itemId).matches();
    }

    /** The name without rarity, "BABY YETI" instead of BABY_YETI;3 - that is how PetIcons keys it */
    public static String nameOf(String itemId) {
        Matcher m = PET_ID.matcher(itemId == null ? "" : itemId);
        return m.matches() ? m.group(1).replace('_', ' ') : "";
    }

    /** The Base64 texture, or null as long as it is not there yet. The first call triggers the loading */
    public static String texture(String petId) {
        if (!isPet(petId)) return null;
        String cached = textures.get(petId);
        if (cached != null) return cached;
        if (missing.contains(petId)) return null;
        Long again = retryAt.get(petId);
        if (again != null && System.currentTimeMillis() < again) return null;

        String fromDisk = readDisk(petId);
        if (fromDisk != null) {
            textures.put(petId, fromDisk);
            return fromDisk;
        }
        if (loading.add(petId)) {
            Thread worker = new Thread(() -> fetch(petId), "ShokiMod pet head " + petId);
            worker.setDaemon(true);
            worker.start();
        }
        return null;
    }

    /** Whether the search is finished, with or without a find - otherwise a placeholder image would stay forever */
    public static boolean settled(String petId) {
        return textures.containsKey(petId) || missing.contains(petId);
    }

    private static void fetch(String petId) {
        try {
            Matcher m = PET_ID.matcher(petId);
            if (!m.matches()) return;
            String name = m.group(1);
            int tier = Integer.parseInt(m.group(2));

            HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
            // First the own tier, then the others: the face is the same
            int[] order = new int[6];
            order[0] = tier;
            int n = 1;
            for (int t = 0; t < 6; t++) {
                if (t != tier) order[n++] = t;
            }
            boolean networkFailed = false;
            for (int t : order) {
                boolean[] failed = new boolean[1];
                String texture = fetchOne(client, name + ";" + t, failed);
                if (texture != null) {
                    textures.put(petId, texture);
                    retryAt.remove(petId);
                    writeDisk(petId, texture);
                    return;
                }
                networkFailed |= failed[0];
            }
            if (networkFailed) {
                // The network failed (for some players the handshake with GitHub aborts): that is not an answer. Remembered as "does not
                // exist", the pet would stay without an image until restart
                retryAt.put(petId, System.currentTimeMillis() + RETRY_MILLIS);
                ShokiMod.LOGGER.warn("[ShokiMod] Pet head {} not loaded (network), trying again in {} s", petId, RETRY_MILLIS / 1000L);
            } else {
                ShokiMod.LOGGER.warn("[ShokiMod] No head texture found for pet {}", petId);
                missing.add(petId);
            }
        } catch (RuntimeException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not load pet head {}: {}", petId, e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            loading.remove(petId);
        }
    }

    /** @param failed becomes true if the response failed because of the network rather than because the file does not exist */
    private static String fetchOne(HttpClient client, String file, boolean[] failed) throws InterruptedException {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(REPO + file.replace(";", "%3B") + ".json"))
                    .header("User-Agent", "ShokiMod").timeout(TIMEOUT).GET().build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404) return null;
            if (response.statusCode() != 200) {
                failed[0] = true;
                return null;
            }
            JsonObject item = GSON.fromJson(response.body(), JsonObject.class);
            String nbt = item != null && item.has("nbttag") ? item.get("nbttag").getAsString() : "";
            Matcher matcher = TEXTURE_VALUE.matcher(nbt);
            return matcher.find() ? matcher.group(1) : null;
        } catch (IOException | RuntimeException e) {
            failed[0] = true;
            return null;
        }
    }

    private static Path diskFile(String petId) {
        return ModPaths.configDir().resolve(TEXTURE_DIR).resolve(petId.replace(';', '_') + ".txt");
    }

    private static String readDisk(String petId) {
        Path file = diskFile(petId);
        if (!Files.exists(file)) return null;
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8).trim();
            return text.isEmpty() ? null : text;
        } catch (IOException e) {
            return null;
        }
    }

    private static void writeDisk(String petId, String texture) {
        try {
            Path file = diskFile(petId);
            Files.createDirectories(file.getParent());
            Files.writeString(file, texture, StandardCharsets.UTF_8);
        } catch (IOException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not store pet head {}: {}", petId, e.toString());
        }
    }
}
