package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The status of the visitors in the Garden, read from the tab list.
 *
 * Hypixel writes it there itself as soon as the widget is switched on:
 *
 * <pre>
 * Visitors: (3)
 * Next Visitor: 3m 27s
 * </pre>
 *
 * If the queue is full, "Queue Full!" appears after "Next Visitor:" instead - then
 * no further one comes until one has been served. And whoever has not unlocked the visitors yet
 * reads "Not Unlocked!" there.
 *
 * As with the traps: if the widget is missing, everything here stays empty. Once per world there is then
 * a note in the log, otherwise one would wait forever for a warning that never comes.
 */
public final class GardenVisitors {

    /** This many have fit into the queue so far: the default of the setting */
    public static final int DEFAULT_CAPACITY = 6;
    /** Smallest and largest queue that can be set */
    public static final int MIN_CAPACITY = 5;
    public static final int MAX_CAPACITY = 10;

    /** "Visitors: (3)" - how many are currently waiting */
    private static final Pattern VISITORS = Pattern.compile("Visitors:\\s*\\((\\d+)\\)", Pattern.CASE_INSENSITIVE);
    /** "Next Visitor: 3m 27s" or "Next Visitor: Queue Full!" */
    private static final Pattern NEXT = Pattern.compile("Next Visitor:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    /** This long the widget is awaited before the note goes into the log */
    private static final long HINT_AFTER_MILLIS = 60_000L;

    private static int count = 0;
    private static boolean queueFull = false;
    private static boolean notUnlocked = false;
    private static boolean seen = false;
    private static long firstAskedAt = 0L;
    private static boolean hinted = false;
    private static boolean loggedOdd = false;

    private GardenVisitors() {
    }

    /** The space in the queue according to the setting - no more visitors come */
    public static int capacity() {
        return clampCapacity(ModConfig.INSTANCE.garden.visitors.queueSize);
    }

    /** Adjust a number to the range the queue can have */
    public static int clampCapacity(int size) {
        return Math.max(MIN_CAPACITY, Math.min(MAX_CAPACITY, size));
    }

    /** How many visitors are currently waiting */
    public static int count() {
        return count;
    }

    /** Does it say "Queue Full!"? Then it is full, even if the number looks smaller */
    public static boolean queueFull() {
        return queueFull;
    }

    /** Does it say "Not Unlocked!"? Then there is nothing to warn about here */
    public static boolean notUnlocked() {
        return notUnlocked;
    }

    /** Has the line already appeared in the tab list once? */
    public static boolean available() {
        return seen;
    }

    /**
     * Looks for the two lines in the tab list.
     *
     * The search is by wording, not by position - Hypixel likes to shift its widgets
     * by a column.
     */
    public static void processTabList(List<String> lines) {
        boolean found = false;
        for (String raw : lines) {
            String line = TabText.tidy(raw);
            if (line.isEmpty()) continue;

            Matcher visitors = VISITORS.matcher(line);
            if (visitors.find()) {
                count = number(visitors.group(1));
                found = true;
                continue;
            }

            Matcher next = NEXT.matcher(line);
            if (next.find()) {
                String text = next.group(1).trim().toLowerCase(Locale.ROOT);
                queueFull = text.contains("queue full");
                notUnlocked = text.contains("not unlocked");
                found = true;
            }
        }

        if (found) {
            seen = true;
            hinted = false;
            return;
        }
        logUnreadable(lines);
        // Nothing found: either the player is not in the Garden, or the widget is off.
        // After a minute in the Garden the second is the more likely explanation
        if (firstAskedAt == 0L) firstAskedAt = System.currentTimeMillis();
    }

    /**
     * If the tab list contains something about visitors that was not recognized, it goes into the log once per
     * world - including character codes.
     */
    private static void logUnreadable(List<String> lines) {
        if (loggedOdd) return;
        for (String raw : lines) {
            if (raw == null || !raw.toLowerCase(Locale.ROOT).contains("visitor")) continue;

            loggedOdd = true;
            ShokiMod.LOGGER.info("[Visitors] A tab line mentions visitors but was not read: \"{}\"", TabText.codes(raw));
            return;
        }
    }

    private static int number(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Has the search in the Garden gone on long enough without a line having come? */
    public static boolean waitingForWidget() {
        return !seen && firstAskedAt > 0L && System.currentTimeMillis() - firstAskedAt >= HINT_AFTER_MILLIS;
    }

    /** Once per world: the note that the widget is missing */
    public static void hintIfMissing() {
        if (seen || hinted || firstAskedAt == 0L) return;
        if (System.currentTimeMillis() - firstAskedAt < HINT_AFTER_MILLIS) return;

        hinted = true;
        ShokiMod.LOGGER.info("[Visitors] No \"Visitors:\" line in the tab list - "
                + "switch the widget on in Hypixel's tab settings, otherwise the reminder has nothing to read");
    }

    public static void reset() {
        count = 0;
        queueFull = false;
        notUnlocked = false;
        seen = false;
        firstAskedAt = 0L;
        hinted = false;
        loggedOdd = false;
    }
}
