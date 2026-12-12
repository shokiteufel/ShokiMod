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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/**
 * A lookup table from the network: key to value.
 *
 * Bazaar prices, lowest BINs and item names differ only in address
 * and response format - everything else is the same: only fetch as long as someone asks; never
 * wait in the tick; keep the last data on disk, so that something is already there right after
 * logging in. Hence one class, three instances.
 *
 * Fetching happens in a separate thread. Whoever looks something up triggers the reload,
 * but gets an answer immediately - "unknown" if need be.
 *
 * What happened last is in {@link #status()}: the tester sees the game, not
 * the code, and should still be able to say whether the list was there.
 */
public final class RemoteMap<V> {

    /** After a failure, do not knock again right away */
    private static final long RETRY_MILLIS = 2 * 60 * 1000L;
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private static final Gson GSON = new Gson();

    private final String name;
    private final String endpoint;
    private final String cacheFile;
    private final long refreshMillis;
    /** Turns the response into the table. Empty means: nothing usable */
    private final Function<JsonObject, Map<String, V>> parser;

    private final Map<String, V> entries = new ConcurrentHashMap<>();
    private final AtomicBoolean fetching = new AtomicBoolean(false);
    private volatile long attemptedAt = 0L;
    private volatile long succeededAt = 0L;
    private volatile String lastError = null;
    private volatile String origin = "nothing loaded";
    private volatile boolean cacheRead = false;

    public RemoteMap(String name, String endpoint, String cacheFile, long refreshMillis,
                     Function<JsonObject, Map<String, V>> parser) {
        this.name = name;
        this.endpoint = endpoint;
        this.cacheFile = cacheFile;
        this.refreshMillis = refreshMillis;
        this.parser = parser;
    }

    /** The value for a key, or null if the table does not carry it */
    public V get(String key) {
        if (key == null || key.isBlank()) return null;
        prefetch();
        return entries.get(key);
    }

    public boolean ready() {
        return !entries.isEmpty();
    }

    public int size() {
        return entries.size();
    }

    /** All keys, for matching inexact IDs. Unmodifiable */
    public java.util.Set<String> keys() {
        return java.util.Collections.unmodifiableSet(entries.keySet());
    }

    /**
     * Fetches again when the data is old enough - and always only once at a time.
     *
     * Meant for the tick: the first response takes seconds, exactly those in
     * which the first find after logging in drops.
     */
    public void prefetch() {
        if (!cacheRead) {
            cacheRead = true;
            readCache();
        }

        long now = System.currentTimeMillis();
        long age = now - attemptedAt;
        if (age < (entries.isEmpty() ? RETRY_MILLIS : refreshMillis)) return;
        if (!fetching.compareAndSet(false, true)) return;

        // The timestamp is set immediately, not only after the response: otherwise
        // every failed attempt would be followed right away by the next one
        attemptedAt = now;
        Thread worker = new Thread(this::fetch, "ShokiMod " + name);
        worker.setDaemon(true);
        worker.start();
    }

    /** One line for the diagnostic report: what is there, where from, and what last went wrong */
    public String status() {
        StringBuilder out = new StringBuilder(name).append(": ");
        if (entries.isEmpty()) {
            out.append("EMPTY");
        } else {
            out.append(entries.size()).append(" entries from ").append(origin);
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

    private void fetch() {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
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
                fail("response had no usable entries");
            }
        } catch (IOException | RuntimeException e) {
            fail(e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            fetching.set(false);
        }
    }

    private void fail(String reason) {
        lastError = reason;
        ShokiMod.LOGGER.warn("[ShokiMod] Could not load {}: {}", name, reason);
    }

    private boolean parse(String body, String from) {
        JsonObject root = GSON.fromJson(body, JsonObject.class);
        if (root == null) return false;

        Map<String, V> parsed = parser.apply(root);
        if (parsed == null || parsed.isEmpty()) return false;

        entries.putAll(parsed);
        origin = from;
        return true;
    }

    private void readCache() {
        Path file = ModPaths.configDir().resolve(cacheFile);
        if (!Files.exists(file)) return;

        try {
            parse(Files.readString(file, StandardCharsets.UTF_8), "disk cache");
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not read cached {}: {}", name, e.toString());
        }
    }

    private void writeCache(String body) {
        try {
            Files.writeString(ModPaths.configDir().resolve(cacheFile), body, StandardCharsets.UTF_8);
        } catch (IOException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Could not store {}: {}", name, e.toString());
        }
    }
}
