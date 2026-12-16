package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SeaCreatures;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Counts your own sea creature catches: how many in total, how many of them
 * as Double Hook and how many as Cocoon.
 *
 * This is how Feesh reads it (Apache 2.0, Sleepy-Panda/Feesh), and this is how it is counted here:
 * "It's a Double Hook!" appears one line BEFORE the creature's message and applies to
 * exactly that one catch - which then counts double, and the Double Hook is noted
 * once. "CAUGHT! You cocooned a ...!" is a line of its own; it does not count as a
 * catch, only in the cocoon counter.
 *
 * Whatever is in the selection gets its own line, everything else ends up in "Others".
 * Party lines ("Party > ...") are never your own catch and match no pattern.
 */
public final class SeaCreatureTracker {

    private static final Pattern DOUBLE_HOOK = Pattern.compile("^It's a Double Hook!");
    private static final Pattern COCOONED = Pattern.compile("^CAUGHT! You cocooned (?:a|an) (?<name>.+)!$");

    /** The next catch comes double */
    private static boolean doubleHook = false;

    /**
     * The count of this session - it is not saved, a new game start begins
     * from scratch. The overall count (Total), on the other hand, is in the config.
     */
    private static final java.util.Map<String, Count> session = new java.util.HashMap<>();

    /**
     * The fishing time of the session. It only runs while catching: if there is no catch for longer than
     * "Pause after", the clock stops, and the waiting time since the last catch
     * does not count - as in the Profit Tracker. Otherwise a warp or a
     * coffee break would push down the rate.
     */
    private static final int PAUSE_MIN_SECONDS = 10;
    private static final int PAUSE_MAX_SECONDS = 60;
    private static long sessionActiveMillis = 0L;
    private static long lastCatchAt = 0L;
    /** [Pause] in the heading: the session counts neither time nor catches until [Resume]; Total goes on */
    private static boolean handPaused = false;

    /** A tally: catches (Double Hook counted twice), Double Hooks, Cocoons */
    public static final class Count {
        @com.google.gson.annotations.Expose
        public int total = 0;
        @com.google.gson.annotations.Expose
        public int dh = 0;
        @com.google.gson.annotations.Expose
        public int cc = 0;
    }

    /** A line in the box */
    public record Row(String name, int colour, Count count) {
    }

    private SeaCreatureTracker() {
    }

    private static ModConfig.SeaTrackerCategory cfg() {
        return ModConfig.INSTANCE.fishing.tracker;
    }

    public static boolean sessionView() {
        return cfg().view == ModConfig.SeaView.SESSION;
    }

    /** The tally that the box is currently showing */
    private static java.util.Map<String, Count> counts() {
        if (sessionView()) return session;
        return cfg().perArea ? cfg().areaCounts.computeIfAbsent(area(), k -> new java.util.HashMap<>()) : cfg().counts;
    }

    /** The area in which you are currently fishing (Area line of the tab list) */
    private static String area() {
        String map = GameState.Server.map;
        return map == null || map.isBlank() ? "Unknown" : map;
    }

    /** Book it: into the overall count and into the session */
    private static void bump(String name, boolean doppelt, boolean cocoon) {
        for (java.util.Map<String, Count> map : java.util.List.of(cfg().counts, session,
                cfg().areaCounts.computeIfAbsent(area(), k -> new java.util.HashMap<>()))) {
            if (handPaused && map == session) continue;
            Count count = map.computeIfAbsent(name, k -> new Count());
            if (cocoon) {
                count.cc++;
            } else {
                count.total += doppelt ? 2 : 1;
                if (doppelt) count.dh++;
            }
        }
        long now = System.currentTimeMillis();
        lastHookAt = now;
        if (!handPaused) markCatch(now, pauseAfterMillis(cfg().pauseAfterSeconds));
        ModConfig.INSTANCE.saveNow();
    }

    /** The "Pause after" setting in milliseconds, limited to the slider (10 to 60 s) - even if someone changes the config by hand */
    static long pauseAfterMillis(int seconds) {
        return Math.max(PAUSE_MIN_SECONDS, Math.min(PAUSE_MAX_SECONDS, seconds)) * 1000L;
    }

    /**
     * How much of a stretch of time since the last catch belongs to the fishing time: all of it as long as the
     * pause has not been reached - after that nothing, because then the clock was stopped, and the waiting time is
     * subtracted again.
     */
    static long countedMillis(long sinceLastCatchMillis, long pauseAfterMillis) {
        if (sinceLastCatchMillis <= 0L) return 0L;
        return sinceLastCatchMillis <= pauseAfterMillis ? sinceLastCatchMillis : 0L;
    }

    /** A catch at time {@code now}: the stretch since the last catch is added to the fishing time if the clock was running in the meantime */
    static void markCatch(long now, long pauseAfterMillis) {
        if (lastCatchAt > 0L) sessionActiveMillis += countedMillis(now - lastCatchAt, pauseAfterMillis);
        lastCatchAt = now;
    }

    /** The fishing time at time {@code now}; the current stretch since the last catch counts as long as the pause has not been reached */
    static long sessionMillisAt(long now, long pauseAfterMillis) {
        long running = lastCatchAt > 0L ? countedMillis(now - lastCatchAt, pauseAfterMillis) : 0L;
        return sessionActiveMillis + running;
    }

    public static boolean pausedByHand() {
        return handPaused;
    }

    /** [Pause] or [Resume] in the heading of the box */
    public static void togglePause() {
        togglePause(System.currentTimeMillis(), pauseAfterMillis(cfg().pauseAfterSeconds));
    }

    /** On a pause the time up to the click stays; on going on the clock runs at once, and without a catch the waiting time drops out again as always */
    static void togglePause(long now, long pauseAfterMillis) {
        handPaused = !handPaused;
        if (handPaused) sessionActiveMillis = sessionMillisAt(now, pauseAfterMillis);
        lastCatchAt = handPaused ? 0L : now;
    }

    /** Is the clock stopped because of a pause? Before the first catch there is nothing to pause */
    static boolean pausedAt(long now, long pauseAfterMillis) {
        if (handPaused) return true;
        boolean runs = lastCatchAt > 0L && now - lastCatchAt <= pauseAfterMillis;
        return (lastCatchAt > 0L || sessionActiveMillis > 0L) && !runs;
    }

    /** Active fishing time of this session; the current stretch since the last catch counts too */
    public static long sessionMillis() {
        return sessionMillisAt(System.currentTimeMillis(), pauseAfterMillis(cfg().pauseAfterSeconds));
    }

    /** Is the fishing time currently stopped (pause after inactivity, change of area or server)? The box then writes "(paused)" */
    public static boolean isPaused() {
        return pausedAt(System.currentTimeMillis(), pauseAfterMillis(cfg().pauseAfterSeconds));
    }

    /** The clock to zero: reset of the session, and the starting position for the tests */
    static void clockReset() {
        sessionActiveMillis = 0L;
        lastCatchAt = 0L;
        handPaused = false;
    }

    /** How often the rod has brought something in this session: a Double Hook counts two catches, but one cast */
    public static int sessionHooks() {
        int sum = 0;
        for (Count c : session.values()) sum += c.total - c.dh;
        return sum;
    }

    /** Hooks per hour - the sea creatures without Double Hooks and without Blood Shots */
    public static double hooksPerHour() {
        long millis = sessionMillis();
        return millis < 1000L ? 0.0 : sessionHooks() * 3_600_000.0 / millis;
    }

    /** Areas where there is nothing to fish - the box stays away there (as in Feesh) */
    private static final java.util.Set<String> NO_FISHING = java.util.Set.of(
            "The Rift", "Garden", "Kuudra's Hollow", "Dungeons", "Dungeon Hub", "The End",
            "Glacite Mineshafts", "Safari");
    /** This long after the last cast into water or lava the box stays */
    private static final long HIDE_AFTER_MILLIS = 5L * 60_000L;
    private static long lastHookAt = 0L;

    /**
     * Pure: is it recorded when the rod was last in the water? Only the box asks for it, and only with "Hide when idle" ({@link #shownNow}). Without the box or without the setting
     * the search for the rod (an entity query in a cube of 192 blocks when no rod is out) would be wasted on every tick.
     */
    static boolean watchesHook(boolean enabled, boolean showHud, boolean hideWhenIdle) {
        return enabled && showHud && hideWhenIdle;
    }

    /** Every tick: is your own rod currently in water or lava? Then that is noted */
    public static void tick(net.minecraft.client.Minecraft client) {
        if (client == null || client.player == null) return;
        ModConfig.SeaTrackerCategory c = cfg();
        if (!watchesHook(c.enabled, c.showHud, c.hideWhenIdle)) return;
        net.minecraft.world.entity.projectile.FishingHook hook = OwnHook.of(client.player);
        if (hook != null && (hook.isInWater() || hook.isInLava())) lastHookAt = System.currentTimeMillis();
    }

    /**
     * Should the box be showing right now?
     *
     * As in Feesh: only in an area where you can fish, and only if a rod has been in the water or in the lava within the last
     * five minutes. An open window (inventory,
     * HUD editor) always shows it, so that you can click and move it.
     */
    public static boolean shownNow() {
        if (!cfg().hideWhenIdle) return true;
        if (net.minecraft.client.Minecraft.getInstance().gui.screen() != null) return true;
        if (NO_FISHING.contains(GameState.Server.map)) return false;
        return lastHookAt > 0L && System.currentTimeMillis() - lastHookAt <= HIDE_AFTER_MILLIS;
    }

    /** Change of area or server: the fishing time stops and continues with the next catch; the waiting time since the last catch does not count */
    public static void pauseNow() {
        lastCatchAt = 0L;
        lastHookAt = 0L;
    }

    /** Switches between Total and Session - the click on the heading */
    public static void toggleView() {
        cfg().view = sessionView() ? ModConfig.SeaView.TOTAL : ModConfig.SeaView.SESSION;
        ModConfig.INSTANCE.saveNow();
    }

    // ------------------------------------------------------------------ HPH?

    private static final Pattern PARTY_LINE = Pattern.compile(
            "^(?:Party|\u041f\u0430\u0440\u0442\u0438\u044f|\u041a\u043e\u043c\u043f\u0430\u043d\u0438\u044f) > (?:\\[[^\\]]*\\] )?(?<player>[A-Za-z0-9_]+): (?<text>.+)$");
    private static final Pattern HPH_ASK = Pattern.compile("^(?i:hph\\??)$");
    /** At least this much fishing time and this many hooks before a number says anything */
    private static final long HPH_MIN_MILLIS = 60_000L;
    private static final int HPH_MIN_HOOKS = 10;
    /** If several ask, the mod answers only once */
    private static final long HPH_COOLDOWN_MILLIS = 8_000L;
    private static long lastAnswerAt = 0L;

    /** If someone in the party asks "HPH?", the answer goes into party chat */
    private static void answerHph(String plain) {
        if (!cfg().answerHph) return;
        Matcher party = PARTY_LINE.matcher(plain.trim());
        if (!party.matches() || !HPH_ASK.matcher(party.group("text").trim()).matches()) return;

        net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
        if (client == null || client.player == null || client.getConnection() == null) return;
        // Your own question is answered too; the answer itself does not match "HPH?", so there is no loop

        long now = System.currentTimeMillis();
        if (now - lastAnswerAt < HPH_COOLDOWN_MILLIS) return;
        lastAnswerAt = now;

        String text;
        if (cfg().enabled && sessionHooks() >= HPH_MIN_HOOKS && sessionMillis() >= HPH_MIN_MILLIS) {
            text = "HPH: " + Math.round(hooksPerHour()) + " hooks/h (" + Math.round(perHour())
                    + " SC/h, " + (sessionMillis() / 60_000L) + " min)";
        } else {
            text = "to less Hooks to post \uD83D\uDE1E";
        }
        PartyChat.send(client.getConnection(), text);
    }

    /** Sea creatures per hour: Double Hooks are already counted twice, Blood Shots are added */
    public static double perHour() {
        long millis = sessionMillis();
        if (millis < 1000L) return 0.0;
        int sum = 0;
        for (Count c : session.values()) sum += c.total + c.cc;
        return sum * 3_600_000.0 / millis;
    }

    public static void onChatMessage(String plain) {
        if (plain == null || plain.isEmpty()) return;
        // The answer also applies with the tracker switched off: then it says that there is nothing
        answerHph(plain);
        if (!cfg().enabled) return;
        String text = plain.trim();

        if (DOUBLE_HOOK.matcher(text).find()) {
            doubleHook = true;
            return;
        }

        Matcher cocoon = COCOONED.matcher(text);
        if (cocoon.matches()) {
            SeaCreatures.Creature creature = SeaCreatures.byName(cocoon.group("name"));
            if (creature != null) bump(creature.name(), false, true);
            return;
        }

        SeaCreatures.Creature caught = SeaCreatures.caughtIn(text);
        if (caught == null) return;
        boolean doppelt = doubleHook;
        doubleHook = false;
        bump(caught.name(), doppelt, false);
    }

    // ------------------------------------------------------------------ Display

    /** The sum over all creatures - including those that are not shown individually */
    public static Count total() {
        Count sum = new Count();
        for (Count c : counts().values()) {
            sum.total += c.total;
            sum.dh += c.dh;
            sum.cc += c.cc;
        }
        return sum;
    }

    /** The chosen creatures with a catch, sorted by rarity (Mythic first) */
    public static List<Row> rows() {
        List<Row> out = new ArrayList<>();
        for (SeaCreatures.Creature creature : SeaCreatures.all()) {
            Count count = counts().get(creature.name());
            if (count == null || !picked(creature)) continue;
            if (cfg().onlyThisArea && !SeaCreatures.availableIn(creature.name(), GameState.Server.map)) continue;
            out.add(new Row(creature.name(), 0xFF000000 | creature.colour(), count));
        }
        // By rarity: Mythic first, then Legendary, Epic ...; within that the most frequent
        out.sort(Comparator.comparingInt((Row r) -> rarityRank(r.name())).reversed()
                .thenComparing(Comparator.comparingInt((Row r) -> r.count().total).reversed()));
        return out;
    }

    private static int rarityRank(String name) {
        SeaCreatures.Creature creature = SeaCreatures.byName(name);
        if (creature == null) return -1;
        return switch (creature.rarity()) {
            case "UNCOMMON" -> 1;
            case "RARE" -> 2;
            case "EPIC" -> 3;
            case "LEGENDARY" -> 4;
            case "MYTHIC" -> 5;
            default -> 0;
        };
    }

    /** Everything that is not shown individually, added up - null if there is nothing */
    public static Count others() {
        Count sum = new Count();
        for (var entry : counts().entrySet()) {
            SeaCreatures.Creature creature = SeaCreatures.byName(entry.getKey());
            // A name the list no longer knows belongs to "Others" and nowhere else
            if (creature != null && picked(creature)) continue;
            sum.total += entry.getValue().total;
            sum.dh += entry.getValue().dh;
            sum.cc += entry.getValue().cc;
        }
        return sum.total == 0 && sum.cc == 0 ? null : sum;
    }

    // ------------------------------------------------------------------ Selection

    /**
     * Does this creature get its own line?
     *
     * Without an entry the default applies: the rare ones yes, the others end up in
     * "Others". A creature that Hypixel adds later thus behaves correctly by itself,
     * instead of being missing until someone maintains the list.
     */
    public static boolean picked(SeaCreatures.Creature creature) {
        return cfg().mobs.getOrDefault(creature.name(), creature.rare());
    }

    public static void togglePicked(SeaCreatures.Creature creature) {
        cfg().mobs.put(creature.name(), !picked(creature));
        ModConfig.INSTANCE.saveNow();
    }

    /** Resets the view currently shown - the overall count or the session */
    public static void reset() {
        if (sessionView()) {
            session.clear();
            clockReset();
        } else {
            counts().clear();
        }
        doubleHook = false;
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Empty everything: the session including the clock, the overall count and the counts of all areas ("Total per area" keeps a separate one per area) - not just the view that is currently open.
     * Without saving; the part of {@link #resetEverything} that can be tested without a disk.
     */
    static void clearAll() {
        session.clear();
        clockReset();
        cfg().counts.clear();
        cfg().areaCounts.clear();
        doubleHook = false;
    }

    /** The reset of all trackers ({@code /shoki resettrackers}, {@link TrackerResetAll}): session, Total and every area. The question is asked there, not here */
    public static void resetEverything() {
        clearAll();
        ModConfig.INSTANCE.saveNow();
    }

    /** The reset button, in the box as in the settings: ask first - and say which view it affects */
    public static void askReset() {
        com.shokiteufel.shokimod.gui.ResetConfirm.ask("Sea creature tracker",
                sessionView() ? "Clears the counts of this session and its timer." : "Sets the total counts back to zero.",
                SeaCreatureTracker::reset);
    }
}
