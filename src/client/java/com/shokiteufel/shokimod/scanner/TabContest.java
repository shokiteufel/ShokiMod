package com.shokiteufel.shokimod.scanner;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Miria's contest from the tab list.
 *
 * Nothing is grouped here: the tab list arrives unordered, in the recording the
 * header line and the content were six places apart. So each line has to be recognizable by its
 * own shape, not by its neighborhood.
 *
 * Hypixel also writes other contests into the same lines - in the Garden that is
 * Jacob's. It carries its own numbers and its own remaining time; therefore only
 * what names the host expected here is taken over.
 */
public final class TabContest {

    private static final java.util.regex.Pattern COLOUR_CODE = java.util.regex.Pattern.compile("§.");

    /** Whose contest this panel carries. Everything else is ignored */
    public static final String HOST = "Miria";

    private static final Pattern HEADER = Pattern.compile("(?<who>[A-Za-z]+)'s Contest:");
    /**
     * The same heading in the sidebar - there with the remaining time behind it.
     * This is Hypixel's own figure and thus the only reliable source for it.
     */
    private static final Pattern SIDEBAR_HEADER =
            Pattern.compile("(?<who>[A-Za-z]+)'s Contest\\s+(?<time>[\\dhms ]+)");
    /** Before the first bracket Hypixel only shows the collected amount */
    private static final Pattern COLLECTED = Pattern.compile("Collected (?<amount>[\\d,.]+)");
    /** As soon as you are in a bracket: "UNCOMMON with 362" */
    private static final Pattern BRACKET = Pattern.compile("(?<bracket>[A-Z]{4,}) with (?<amount>[\\d,.]+)");
    /** And what the next one costs: "Rare requires +638" */
    private static final Pattern NEXT = Pattern.compile("(?<next>[A-Za-z]+) requires \\+(?<needed>[\\d,.]+)");

    /** This long the last read remaining time stays valid, even without a new match */
    private static final long TIME_STICKY_MILLIS = 5000L;

    private static boolean active = false;
    private static String bracket = "";
    private static String amount = "";
    private static String next = "";
    private static String needed = "";
    private static String time = "";
    private static long timeSeenAt = 0L;

    private TabContest() {
    }

    public static boolean isActive() {
        return active;
    }

    /** The reached bracket, empty as long as you are in none */
    public static String bracket() {
        return bracket;
    }

    /** Your own amount - from the bracket line, otherwise from "Collected" */
    public static String amount() {
        return amount;
    }

    public static String next() {
        return next;
    }

    public static String needed() {
        return needed;
    }

    /**
     * Remaining time as Hypixel writes it in the sidebar ("0m35s"). Empty if unknown.
     *
     * The value holds for a few seconds: Hypixel rewrites the sidebar continuously,
     * and the line is repeatedly missing for a moment. If it then immediately counted as
     * unknown, the clock would constantly switch back and forth between this figure and its
     * own calculation - and because the two differ slightly, the display
     * jitters.
     */
    public static String time() {
        return System.currentTimeMillis() - timeSeenAt < TIME_STICKY_MILLIS ? time : "";
    }

    public static void reset() {
        active = false;
        bracket = "";
        amount = "";
        next = "";
        needed = "";
        time = "";
        timeSeenAt = 0L;
    }

    /**
     * The sidebar carries the same contest, but with remaining time - and in
     * display order, unlike the tab list.
     */
    public static void processSidebar(List<String> lines) {
        for (String raw : lines) {
            String line = COLOUR_CODE.matcher(raw).replaceAll("").trim();
            Matcher header = SIDEBAR_HEADER.matcher(line);
            if (header.matches() && HOST.equalsIgnoreCase(header.group("who"))) {
                time = header.group("time").trim();
                timeSeenAt = System.currentTimeMillis();
                return;
            }
        }
        // No match does not mean "gone" - the line can be missing for a moment.
        // The value ages out on its own, see time()
    }

    public static void processTabList(List<String> lines) {
        boolean foundHeader = false;
        String foundBracket = "";
        String foundAmount = "";
        String foundNext = "";
        String foundNeeded = "";

        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;

            Matcher header = HEADER.matcher(line);
            if (header.matches()) {
                // A foreign host makes the whole list unusable: the numbers
                // below it then belong to its contest, not to ours
                if (!HOST.equalsIgnoreCase(header.group("who"))) {
                    foundHeader = false;
                    break;
                }
                foundHeader = true;
                continue;
            }

            Matcher inBracket = BRACKET.matcher(line);
            if (foundBracket.isEmpty() && inBracket.matches()) {
                foundBracket = inBracket.group("bracket");
                foundAmount = inBracket.group("amount");
                continue;
            }

            Matcher collected = COLLECTED.matcher(line);
            if (foundAmount.isEmpty() && collected.matches()) {
                foundAmount = collected.group("amount");
                continue;
            }

            Matcher upcoming = NEXT.matcher(line);
            if (foundNext.isEmpty() && upcoming.matches()) {
                foundNext = upcoming.group("next");
                foundNeeded = upcoming.group("needed");
            }
        }

        active = foundHeader;
        // Without a header line no contest is running; then the numbers do not belong here either
        bracket = foundHeader ? foundBracket : "";
        amount = foundHeader ? foundAmount : "";
        next = foundHeader ? foundNext : "";
        needed = foundHeader ? foundNeeded : "";
    }
}
