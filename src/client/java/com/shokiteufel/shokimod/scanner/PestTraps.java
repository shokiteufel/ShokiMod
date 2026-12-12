package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.ShokiMod;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The state of the pest traps in the Garden, read from the tab list.
 *
 * Hypixel writes it there itself as soon as the widget is switched on:
 *
 * <pre>
 * Pest Traps: 2/3
 * Full Traps: #1, #2
 * No Bait: None
 * </pre>
 *
 * This way nobody has to calculate how long a trap takes until the next pest.
 * Such a calculation would be a mere claim anyway: the time depends on the
 * bait and on the trap, and how much each of them contributes is written nowhere. The
 * tab list instead says what is actually inside - and that is always right.
 *
 * If the widget is missing, everything here stays empty. Once per world a note then appears in the
 * log; without it you could wait forever for a reminder that never comes because the
 * game does not send the number at all.
 */
public final class PestTraps {

    // The search is within the line text, not against the whole line: a preceding character or a
    // spelling in capitals should not break the detection
    /** "Pest Traps: 2/3" - how many traps are placed, and how many could be placed */
    private static final Pattern TRAPS = Pattern.compile("Pest Traps:\\s*(\\d+)\\s*/\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    /** "Full Traps: None" or "Full Traps: #1, #2" */
    private static final Pattern FULL = Pattern.compile("Full Traps:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    /** "No Bait: None" or "No Bait: #3" */
    private static final Pattern NO_BAIT = Pattern.compile("No Bait:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER = Pattern.compile("#(\\d+)");
    /** This long the widget is waited for before the note goes into the log */
    private static final long HINT_AFTER_MILLIS = 60_000L;

    private static int placed = 0;
    private static int maximum = 0;
    private static final List<Integer> full = new ArrayList<>();
    private static final List<Integer> withoutBait = new ArrayList<>();
    private static boolean seen = false;
    private static long firstAskedAt = 0L;
    private static boolean hinted = false;
    private static boolean loggedOdd = false;

    private PestTraps() {
    }

    /** How many traps are currently full */
    public static int fullCount() {
        return full.size();
    }

    /** Which ones - for the line "#1, #2" in the reminder */
    public static List<Integer> fullTraps() {
        return List.copyOf(full);
    }

    /** Traps without bait. They catch nothing, no matter how long you wait */
    public static List<Integer> trapsWithoutBait() {
        return List.copyOf(withoutBait);
    }

    public static int placed() {
        return placed;
    }

    public static int maximum() {
        return maximum;
    }

    /** Has the line been in the tab list before? */
    public static boolean available() {
        return seen;
    }

    /**
     * Looks for the three lines in the tab list.
     *
     * The list comes without colour codes and in screen order; the search goes
     * by the wording, not by the position - Hypixel likes to shift its widgets
     * by a column.
     */
    public static void processTabList(List<String> lines) {
        boolean found = false;
        for (int i = 0; i < lines.size(); i++) {
            String line = TabText.tidy(lines.get(i));
            if (line.isEmpty()) continue;

            Matcher traps = TRAPS.matcher(line);
            if (traps.find()) {
                placed = number(traps.group(1));
                maximum = number(traps.group(2));
                found = true;
                continue;
            }

            Matcher fullLine = FULL.matcher(line);
            if (fullLine.find()) {
                collect(fullLine.group(1), full);
                found = true;
                continue;
            }

            Matcher bait = NO_BAIT.matcher(line);
            if (bait.find()) {
                collect(bait.group(1), withoutBait);
                found = true;
            }
        }

        if (found) {
            seen = true;
            hinted = false;
            return;
        }
        logUnreadable(lines);
        // Nothing found: either the player is not in the Garden, or the widget
        // is off. After a minute in the Garden the second is the more likely
        // explanation, and it should not go unmentioned
        if (firstAskedAt == 0L) firstAskedAt = System.currentTimeMillis();
    }

    /**
     * If the tab list says something about traps that was not recognised, it goes into the log
     * once per world - including character codes. Without that one could only guess what Hypixel really
     * writes there when the warning fails to appear.
     */
    private static void logUnreadable(List<String> lines) {
        if (loggedOdd) return;
        for (String raw : lines) {
            if (raw == null || !raw.toLowerCase(java.util.Locale.ROOT).contains("trap")) continue;

            loggedOdd = true;
            ShokiMod.LOGGER.info("[Pests] A tab line mentions traps but was not read: \"{}\"", TabText.codes(raw));
            return;
        }
    }

    /** "None" means none; otherwise the numbers are there */
    private static void collect(String text, List<Integer> out) {
        out.clear();
        if (text.equalsIgnoreCase("None")) return;

        Matcher numbers = NUMBER.matcher(text);
        while (numbers.find()) out.add(number(numbers.group(1)));
    }

    private static int number(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Has the Garden been searched long enough without a line coming? */
    public static boolean waitingForWidget() {
        return !seen && firstAskedAt > 0L && System.currentTimeMillis() - firstAskedAt >= HINT_AFTER_MILLIS;
    }

    /**
     * Once per world: the note that the widget is missing.
     *
     * Called by the reminder, so that it only appears where someone is waiting for the
     * numbers.
     */
    public static void hintIfMissing() {
        if (seen || hinted || firstAskedAt == 0L) return;
        if (System.currentTimeMillis() - firstAskedAt < HINT_AFTER_MILLIS) return;

        hinted = true;
        ShokiMod.LOGGER.info("[Pests] No \"Pest Traps:\" line in the tab list - "
                + "switch the widget on in Hypixel's tab settings, otherwise the reminder has nothing to read");
    }

    public static void reset() {
        placed = 0;
        maximum = 0;
        full.clear();
        withoutBait.clear();
        seen = false;
        firstAskedAt = 0L;
        hinted = false;
        loggedOdd = false;
    }
}
