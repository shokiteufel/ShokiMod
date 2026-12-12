package com.shokiteufel.shokimod.handler;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.BannerDesign;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.GuildEventsCategory;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.render.hud.SafariHud;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The guild events of the ShokiTeufelBot in the game.
 *
 * The bot stores its state as events.json (structure: feed.py in the bot project). The
 * mod fetches the file every N seconds - first from the PC of the bot operator (with the
 * shared key in the header), then from the gist as a backup. If neither answers,
 * the last state stays.
 *
 * Three things come from the file: the running event with all placements (the box
 * shows the top 3 and your own place), the overall leaderboard, and announcements.
 * Every announcement has an ID; the mod remembers which ones it has already shown,
 * and shows each exactly once as a banner - so the event start still arrives
 * when you only log in hours later.
 *
 * Fetching happens in its own thread; in the tick only the finished result is
 * taken over. Off means: no request, no thread, no box.
 */
public final class GuildEvents {

    private static final Gson GSON = new Gson();
    private static final Duration PRIMARY_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration FALLBACK_TIMEOUT = Duration.ofSeconds(6);
    private static final long RETRY_MILLIS = 30_000L;
    /** The bot's ten-minute block and the mod's slot in it: xx:x4:50 */
    private static final long SLOT_BLOCK_SECONDS = 600L;
    private static final long SLOT_OFFSET_SECONDS = 290L;
    /** For this long after the point in time it is still made up for */
    private static final long SLOT_GRACE_SECONDS = 120L;
    /** Safety net: the state was never older than this without a reason */
    private static final long STALE_MILLIS = 12 * 60 * 1000L;
    private static final int REMEMBERED_ANNOUNCEMENTS = 60;
    private static final int BANNER_COLOUR = 0x55FFFF;

    public record Row(String ign, double score, int rank) {
    }

    public record Event(String id, String name, String label, String reward, long start, long end, String status,
                        List<Row> standings) {
    }

    public record Upcoming(String id, String name, String label, String reward, long start, long end) {
    }

    /** An announcement carries everything for the banner with it: scoring, reward, period */
    public record Announcement(String id, String kind, String event, String label, String reward,
                               long start, long end, long at) {
    }

    /**
     * {@code events}: all running events; {@code event}: the one with the next end, or null;
     * {@code upcoming}: all scheduled ones, the next start first
     */
    public record Feed(long updated, List<Event> events, List<Upcoming> upcoming, List<Row> leaderboard,
                       List<Announcement> announcements, String origin) {

        public Event event() {
            return events.isEmpty() ? null : events.get(0);
        }

        public Upcoming next() {
            return upcoming.isEmpty() ? null : upcoming.get(0);
        }
    }

    private static final AtomicReference<Feed> pending = new AtomicReference<>(null);
    private static final AtomicBoolean fetching = new AtomicBoolean(false);
    private static volatile Feed current = null;
    private static volatile long attemptedAt = 0L;
    private static volatile long lastSlotSeconds = 0L;
    private static volatile long succeededAt = 0L;
    private static volatile String lastError = null;
    private static volatile String origin = "nothing loaded";

    private GuildEvents() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(GuildEvents::tick);
    }

    private static GuildEventsCategory cfg() {
        return ModConfig.INSTANCE.guild.events;
    }

    /** The last fetched state, or null */
    public static Feed current() {
        return current;
    }

    /**
     * Is an event currently running?
     *
     * Only what is not over yet is counted. The feed can be old - if the bot is
     * off, the last state stays, and it would contain an event that ended long
     * ago. Without this look at the end the box would then remain, with "Ends in: now".
     */
    public static boolean eventRunning() {
        Feed feed = current;
        if (feed == null) return false;
        long jetzt = System.currentTimeMillis() / 1000L;
        for (Event e : feed.events()) {
            if (e.end() > jetzt) return true;
        }
        return false;
    }

    /**
     * Is an event announced that has not started yet?
     *
     * Only starts in the future count - an event whose start has passed is listed with
     * the next feed among the running ones and is counted there.
     */
    public static boolean eventAnnounced() {
        Feed feed = current;
        if (feed == null) return false;
        long jetzt = System.currentTimeMillis() / 1000L;
        for (Upcoming u : feed.upcoming()) {
            if (u.start() > jetzt) return true;
        }
        return false;
    }

    /**
     * Should the box be visible right now?
     *
     * A running event always; an announced one only if the setting "Show
     * announced" wants it. This single place decides, so that drawing and content never
     * drift apart.
     */
    public static boolean panelWanted() {
        return eventRunning() || (cfg().showUpcoming && eventAnnounced());
    }

    public static boolean everLoaded() {
        return current != null;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.guildEvents()) return;
        // The tick already runs in the main menu, where Minecraft is still binding the item registry.
        // A banner there would not only be pointless - it shot down the client
        // ("Components not bound yet" while building the dragon head). Only work once in the world
        if (client.level == null || client.player == null) return;

        Feed fresh = pending.getAndSet(null);
        if (fresh != null) apply(client, fresh);
        startDueEvents(client);

        long now = System.currentTimeMillis();
        if (!due(now)) return;
        if (!fetching.compareAndSet(false, true)) return;
        attemptedAt = now;

        String primary = cfg().primaryUrl == null ? "" : cfg().primaryUrl.trim();
        String fallback = cfg().fallbackUrl == null ? "" : cfg().fallbackUrl.trim();
        String key = cfg().sharedKey == null ? "" : cfg().sharedKey.trim();
        if (primary.isEmpty() && fallback.isEmpty()) {
            fetching.set(false);
            lastError = "no URL configured";
            return;
        }
        Thread worker = new Thread(() -> fetch(primary, fallback, key), "ShokiMod guild events");
        worker.setDaemon(true);
        worker.start();
    }

    /**
     * Is it time for a new query?
     *
     * In step with the bot: it writes its state every tenth minute at xx:x4:00 and
     * updates Discord at xx:x5:00. The mod fetches in between, at xx:x4:50 - ten
     * seconds before the channel, and with fresh numbers. If it misses that point (game
     * paused, server reloaded), the safety net kicks in after twelve minutes.
     *
     * Without tick binding the configured interval simply applies.
     */
    private static boolean due(long now) {
        if (current == null && lastError != null && now - attemptedAt < RETRY_MILLIS) return false;
        if (!cfg().syncToBot) {
            return now - attemptedAt >= Math.max(15, cfg().refreshSeconds) * 1000L;
        }

        long seconds = now / 1000L;
        long slot = (seconds / SLOT_BLOCK_SECONDS) * SLOT_BLOCK_SECONDS + SLOT_OFFSET_SECONDS;
        if (slot > seconds) slot -= SLOT_BLOCK_SECONDS;
        if (lastSlotSeconds < slot && seconds - slot <= SLOT_GRACE_SECONDS) {
            lastSlotSeconds = slot;
            return true;
        }
        return now - attemptedAt >= STALE_MILLIS;
    }

    /** First the PC, then the gist - the first one to answer wins */
    private static void fetch(String primary, String fallback, String key) {
        try {
            String firstError = null;
            if (!primary.isEmpty()) {
                try {
                    pending.set(load(primary, key, PRIMARY_TIMEOUT, "primary"));
                    return;
                } catch (IOException | RuntimeException e) {
                    firstError = "primary: " + e.getMessage();
                }
            }
            if (!fallback.isEmpty()) {
                try {
                    // A changing parameter bypasses the cache of the gist host (otherwise up to 5 minutes old)
                    String fresh = fallback + (fallback.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis();
                    pending.set(load(fresh, "", FALLBACK_TIMEOUT, "fallback"));
                    if (firstError != null) lastError = firstError + " (fallback answered)";
                    return;
                } catch (IOException | RuntimeException e) {
                    lastError = (firstError == null ? "" : firstError + "; ") + "fallback: " + e.getMessage();
                    return;
                }
            }
            lastError = firstError;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            fetching.set(false);
        }
    }

    private static Feed load(String url, String key, Duration timeout, String from) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder().connectTimeout(timeout).build();
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", "ShokiMod")
                .timeout(timeout)
                .GET();
        if (!key.isEmpty()) request.header("X-ShokiMod-Key", key);
        HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
        Feed feed = parse(response.body(), from);
        if (feed == null) throw new IOException("no usable JSON");
        return feed;
    }

    /** Reads the file tolerantly: missing fields are empty, not fatal */
    static Feed parse(String body, String from) {
        JsonObject root = GSON.fromJson(body, JsonObject.class);
        if (root == null) return null;

        List<Event> events = new ArrayList<>();
        if (root.has("events") && root.get("events").isJsonArray()) {
            for (JsonElement element : root.getAsJsonArray("events")) {
                if (element.isJsonObject()) events.add(eventOf(element.getAsJsonObject()));
            }
        } else if (root.has("event") && root.get("event").isJsonObject()) {
            // Older bot versions only know one event
            events.add(eventOf(root.getAsJsonObject("event")));
        }
        List<Upcoming> upcoming = new ArrayList<>();
        if (root.has("upcoming") && root.get("upcoming").isJsonArray()) {
            for (JsonElement element : root.getAsJsonArray("upcoming")) {
                if (element.isJsonObject()) upcoming.add(upcomingOf(element.getAsJsonObject()));
            }
        } else if (root.has("next") && root.get("next").isJsonObject()) {
            upcoming.add(upcomingOf(root.getAsJsonObject("next")));
        }
        List<Announcement> announcements = new ArrayList<>();
        if (root.has("announcements") && root.get("announcements").isJsonArray()) {
            for (JsonElement element : root.getAsJsonArray("announcements")) {
                if (!element.isJsonObject()) continue;
                JsonObject a = element.getAsJsonObject();
                announcements.add(new Announcement(str(a, "id"), str(a, "kind"), str(a, "event"), str(a, "label"),
                        str(a, "reward"), lng(a, "start"), lng(a, "end"), lng(a, "at")));
            }
        }
        return new Feed(lng(root, "updated"), Collections.unmodifiableList(events), Collections.unmodifiableList(upcoming),
                rows(root.has("leaderboard") ? root.getAsJsonArray("leaderboard") : null, "points"),
                Collections.unmodifiableList(announcements), from);
    }

    private static Upcoming upcomingOf(JsonObject n) {
        return new Upcoming(str(n, "id"), str(n, "name"), str(n, "label"), str(n, "reward"), lng(n, "start"), lng(n, "end"));
    }

    private static Event eventOf(JsonObject e) {
        return new Event(str(e, "id"), str(e, "name"), str(e, "label"), str(e, "reward"), lng(e, "start"),
                lng(e, "end"), str(e, "status"), rows(e.getAsJsonArray("standings"), "score"));
    }

    private static List<Row> rows(JsonArray array, String valueField) {
        List<Row> out = new ArrayList<>();
        if (array == null) return out;
        for (JsonElement element : array) {
            if (!element.isJsonObject()) continue;
            JsonObject r = element.getAsJsonObject();
            out.add(new Row(str(r, "ign"), dbl(r, valueField), (int) lng(r, "rank")));
        }
        return Collections.unmodifiableList(out);
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    private static long lng(JsonObject o, String key) {
        try {
            return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsLong() : 0L;
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static double dbl(JsonObject o, String key) {
        try {
            return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsDouble() : 0.0;
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    /** In the tick: take over the new state, show unseen announcements as banners */
    private static void apply(Minecraft client, Feed feed) {
        current = feed;
        origin = feed.origin();
        succeededAt = System.currentTimeMillis();
        lastError = null;
        SafariHud.invalidate(SafariHud.Panel.GUILD);

        GuildEventsCategory cfg = cfg();
        if (cfg.seenAnnouncements == null) cfg.seenAnnouncements = new ArrayList<>();
        boolean firstContact = cfg.seenAnnouncements.isEmpty();
        boolean changed = false;
        for (Announcement a : feed.announcements()) {
            if (a.id().isEmpty() || cfg.seenAnnouncements.contains(a.id())) continue;
            cfg.seenAnnouncements.add(a.id());
            changed = true;
            // On the very first contact do not replay the whole past -
            // only what still belongs to a running event
            if (firstContact && !belongsToRunning(a, feed)) continue;
            showAnnouncement(client, a, feed);
        }
        while (cfg.seenAnnouncements.size() > REMEMBERED_ANNOUNCEMENTS) cfg.seenAnnouncements.remove(0);
        if (changed) ModConfig.INSTANCE.saveNow();
    }

    /**
     * The start does not wait for the next query: the mod knows the scheduled events
     * including their start time and shows the banner itself as soon as the clock says so. The ID is the same
     * as that of the bot announcement, so it does not appear again later.
     */
    private static void startDueEvents(Minecraft client) {
        Feed feed = current;
        if (feed == null || feed.upcoming().isEmpty()) return;
        long nowSeconds = System.currentTimeMillis() / 1000L;
        GuildEventsCategory cfg = cfg();
        boolean changed = false;
        for (Upcoming u : feed.upcoming()) {
            if (u.start() <= 0 || u.start() > nowSeconds || u.id().isEmpty()) continue;
            String id = u.id() + ":start";
            if (cfg.seenAnnouncements.contains(id)) continue;
            cfg.seenAnnouncements.add(id);
            changed = true;
            showAnnouncement(client, new Announcement(id, "start", u.name(), u.label(), u.reward(), u.start(), u.end(), nowSeconds), feed);
            SafariHud.invalidate(SafariHud.Panel.GUILD);
        }
        if (changed) ModConfig.INSTANCE.saveNow();
    }

    private static boolean belongsToRunning(Announcement a, Feed feed) {
        for (Event e : feed.events()) {
            if (a.id().startsWith(e.id() + ":")) return true;
        }
        return false;
    }

    private static Event eventNamed(Feed feed, String name) {
        for (Event e : feed.events()) {
            if (e.name().equalsIgnoreCase(name)) return e;
        }
        return null;
    }

    /**
     * The big banner: name in the heading, below it scoring and reward, in the
     * third line the duration. At the end your own place instead.
     */
    private static void showAnnouncement(Minecraft client, Announcement a, Feed feed) {
        GuildEventsCategory cfg = cfg();
        String reward = a.reward().isBlank() ? "" : "  |  Reward: " + a.reward();
        if ("start".equals(a.kind()) && cfg.startBanner) {
            banner("Guild Event: " + a.event(), a.label() + reward, "Duration: " + span(a.start(), a.end()));
        } else if ("end".equals(a.kind()) && cfg.endBanner) {
            Row own = ownRow(client, eventNamed(feed, a.event()));
            String place = own == null ? a.label() : "Your place: #" + own.rank();
            banner("Guild Event ended: " + a.event(), place + reward, "Results in Discord");
        }
    }

    private static void banner(String headline, String line, String tag) {
        BannerDesign design = ModConfig.INSTANCE.chat.banner.designOrDefault(cfg().bannerDesign);
        DropBanner.show(design, headline, line, tag, BANNER_COLOUR, dragonHead());
    }

    /**
     * The dragon head for the banner, or null.
     *
     * A second safeguard besides the check in {@link #tick}: an image is an image - it must
     * under no circumstances terminate the client. Without an image the banner only draws the text.
     */
    private static ItemStack dragonHead() {
        try {
            return new ItemStack(Items.DRAGON_HEAD);
        } catch (RuntimeException e) {
            ShokiMod.LOGGER.warn("[ShokiMod] Banner icon not ready yet: {}", e.toString());
            return null;
        }
    }

    /** "5d 2h", "3h 30m", "45m" */
    public static String span(long startSeconds, long endSeconds) {
        long left = Math.max(0, endSeconds - startSeconds);
        long days = left / 86400, hours = (left % 86400) / 3600, minutes = (left % 3600) / 60;
        if (days > 0) return days + "d" + (hours > 0 ? " " + hours + "h" : "");
        if (hours > 0) return hours + "h" + (minutes > 0 ? " " + minutes + "m" : "");
        return Math.max(1, minutes) + "m";
    }

    /** Button in the settings: the start banner with an example */
    public static void testBanner() {
        banner("Guild Event: Kill Ender Dragon", "Mob kills: Dragon  |  Reward: 10M Coins", "Duration: 5d");
    }

    /** Your own place in the running event, or null if not taking part */
    public static Row ownRow(Minecraft client, Event event) {
        if (event == null || client.player == null) return null;
        String me = client.getUser() == null ? "" : client.getUser().getName();
        for (Row row : event.standings()) {
            if (row.ign().equalsIgnoreCase(me)) return row;
        }
        return null;
    }

    /** A line for the diagnostic report */
    public static String status() {
        StringBuilder out = new StringBuilder("guild events: ");
        if (!FeatureGate.guildEvents()) return out.append("off").toString();
        Feed feed = current;
        if (feed == null) out.append("NO DATA");
        else out.append(feed.event() == null ? "no running event" : "event " + feed.event().name())
                .append(" from ").append(origin)
                .append(", ").append(feed.leaderboard().size()).append(" leaderboard rows");
        if (succeededAt > 0) out.append(", last success ").append((System.currentTimeMillis() - succeededAt) / 1000L).append("s ago");
        if (attemptedAt > 0) out.append(", last attempt ").append((System.currentTimeMillis() - attemptedAt) / 1000L).append("s ago");
        if (lastError != null) out.append(", last error: ").append(lastError);
        return out.toString();
    }
}
