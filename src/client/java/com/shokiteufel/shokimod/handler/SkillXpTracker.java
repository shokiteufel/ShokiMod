package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.SkillXpCategory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Counts how much experience each skill (Fishing, Farming, Mining ...) has brought in this session, and converts it to a per-hour figure.
 *
 * The numbers come from the action bar: on every gain it shows "+3,909.8 Fishing (1,846,023,505/0)" - the gain, the name,
 * followed by current amount and target of the level (for a maxed skill the target is 0). Hypixel sends the same bar several times
 * while it is shown (in the recording of 09.11. the same line 114 times); therefore every gain is counted only once: a new one when
 * current amount or target have changed compared with the last one of this skill.
 *
 * The time per skill is the active time: between two gains the interval counts, but at most the configured pause (default 60 s) -
 * being AFK in between or doing something else does not push down the rate. The current stretch since the last gain counts too,
 * here also up to the pause. There is no file for this: the state applies to this session and goes with the reset or on exit.
 */
public final class SkillXpTracker {

    /** "+3,909.8 Fishing (1,846,023,505/0)" - anything may come before and after the word, the bar also carries health and mana */
    private static final Pattern GAIN = Pattern.compile("\\+([\\d,]+(?:\\.\\d+)?)\\s+([A-Za-z]+)\\s+\\(([\\d,.]+)/([\\d,.]+)\\)");
    /** There are no more skills than this; the limit protects against a bar that looks different every time */
    private static final int MAX_SKILLS = 24;
    /** A rate only says something once counting has gone on this long */
    static final long MIN_ACTIVE_FOR_RATE_MS = 5_000L;

    /**
     * The bar shows two gains in quick succession only with the last one (on a Double Hook both catches arrive at the same moment),
     * but the current amount after it rises by both. If it rises by more than the gain shown between two bars with the same target, the
     * difference counts - but only if the bars are no farther apart than this window and the difference is not absurdly large
     * (different profile, long pause). In Schiggy's recording of 09.11.: Fishing 271.760 shown versus 323.200 by the current amount, in 12 of 68
     * gains the amount had risen twice as far as shown.
     */
    static final long STAND_FENSTER_MS = 15_000L;
    static final double STAND_MAX_FAKTOR = 10.0;
    /** The current amount is rounded to whole numbers, the gain has one decimal place: below that it is the same */
    static final double STAND_TOLERANZ = 1.0;

    /** A detected gain: {@code key} is "current/target" of the bar, so that the same bar does not count twice */
    record Gain(String skill, double xp, String key, double stand, double ziel) {
    }

    /** A line of the box: the skill, its experience, the active time and the rate per hour (0 while too little has been counted) */
    public record Row(String skill, double xp, long activeMs, double perHour) {
    }

    private static final class Entry {
        double xp;
        long activeMs;
        long lastAt;
        String lastKey = "";
        double lastStand;
        double lastZiel;
    }

    private static final Map<String, Entry> entries = new LinkedHashMap<>();

    /** [Pause] in the heading: neither experience nor time counts until [Resume] */
    private static boolean handPaused = false;

    private SkillXpTracker() {
    }

    private static SkillXpCategory cfg() {
        return ModConfig.INSTANCE.skillXp;
    }

    /** The pause in milliseconds, clamped to 10 to 600 seconds */
    static long gapMillis() {
        return Math.max(10, Math.min(SkillXpCategory.MAX_IDLE_SECONDS, cfg().idleSeconds)) * 1000L;
    }

    // ------------------------------------------------------------------ Reading

    /** The gain line of an action bar (without colour codes); null if there is none in it */
    static Gain parse(String plain) {
        if (plain == null || plain.indexOf('+') < 0) return null;
        Matcher m = GAIN.matcher(plain);
        if (!m.find()) return null;
        try {
            double xp = Double.parseDouble(m.group(1).replace(",", ""));
            if (xp <= 0.0) return null;
            return new Gain(m.group(2), xp, m.group(3) + "/" + m.group(4),
                    Double.parseDouble(m.group(3).replace(",", "")), Double.parseDouble(m.group(4).replace(",", "")));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** An action bar has arrived (the text without colour codes). With the tracker switched off it is not even read */
    public static void onActionBar(String plain) {
        onActionBar(plain, System.currentTimeMillis());
    }

    static synchronized void onActionBar(String plain, long now) {
        Gain gain = parse(plain);
        if (gain == null) return;
        Entry entry = entries.get(gain.skill());
        if (handPaused) {
            // Only remember the bar, so that it does not count afterwards
            if (entry != null) entry.lastKey = gain.key();
            return;
        }
        if (entry == null) {
            if (entries.size() >= MAX_SKILLS) return;
            entry = new Entry();
            entries.put(gain.skill(), entry);
        }
        // The same bar again: already counted
        if (gain.key().equals(entry.lastKey)) return;
        double add = gain.xp();
        // Same target, shortly after the last bar, and the current amount has risen further than shown: there were gains in between
        if (entry.lastAt > 0L && now - entry.lastAt <= STAND_FENSTER_MS && gain.ziel() == entry.lastZiel && gain.stand() > entry.lastStand) {
            double diff = gain.stand() - entry.lastStand;
            if (diff > gain.xp() + STAND_TOLERANZ && diff <= gain.xp() * STAND_MAX_FAKTOR) add = diff;
        }
        entry.lastKey = gain.key();
        entry.lastStand = gain.stand();
        entry.lastZiel = gain.ziel();
        entry.xp += add;
        if (entry.lastAt > 0L) entry.activeMs += Math.min(Math.max(0L, now - entry.lastAt), gapMillis());
        entry.lastAt = now;
    }

    // ------------------------------------------------------------------ Showing

    private static long active(Entry e, long now) {
        // The current stretch since the last gain counts up to the pause
        return e.activeMs + (e.lastAt > 0L ? Math.min(Math.max(0L, now - e.lastAt), gapMillis()) : 0L);
    }

    /** The skills of this session, those with the most experience first */
    public static synchronized List<Row> rows(long now) {
        List<Row> out = new ArrayList<>();
        for (Map.Entry<String, Entry> e : entries.entrySet()) {
            Entry v = e.getValue();
            long active = active(v, now);
            double perHour = active >= MIN_ACTIVE_FOR_RATE_MS ? v.xp * 3_600_000.0 / active : 0.0;
            out.add(new Row(e.getKey(), v.xp, active, perHour));
        }
        out.sort(Comparator.comparingDouble(Row::xp).reversed());
        return out;
    }

    /** How long the tracker has been working in this session: the longest active time of a skill */
    public static synchronized long longestActiveMs(long now) {
        long longest = 0L;
        for (Entry e : entries.values()) longest = Math.max(longest, active(e, now));
        return longest;
    }

    public static synchronized boolean hasRows() {
        return !entries.isEmpty();
    }

    // ------------------------------------------------------------------ Pausing

    public static synchronized boolean pausedByHand() {
        return handPaused;
    }

    /** [Pause] or [Resume] in the heading of the box */
    public static void togglePause() {
        togglePause(System.currentTimeMillis());
    }

    /** On a pause the time up to the click stays. Afterwards the clock of each skill goes on with its next gain: which one is trained then is not known before */
    static synchronized void togglePause(long now) {
        handPaused = !handPaused;
        if (!handPaused) return;
        for (Entry e : entries.values()) {
            e.activeMs = active(e, now);
            e.lastAt = 0L;
        }
    }

    // ------------------------------------------------------------------ Resetting

    public static synchronized void reset() {
        entries.clear();
        handPaused = false;
    }

    /** The reset button: ask first */
    public static void askReset() {
        com.shokiteufel.shokimod.gui.ResetConfirm.ask("Skill XP tracker",
                "Clears the experience of every skill in this session and its timers.", SkillXpTracker::reset);
    }
}
