package com.shokiteufel.shokimod.handler;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Read the Forge widget of the tab list - without Minecraft classes, so that it can be tested with sample lines.
 *
 * Hypixel writes it like this: a line "Forges:", below it one line per slot "1) EMPTY", "3) LOCKED" or
 * "2) Refined Diamond: 2h 15m", for a finished item "2) Refined Diamond: Ready!". There are seven slots;
 * 3 to 7 are locked until Heart of the Mountain 3 to 7. The format was taken from Skyblocker's ForgeWidget
 * (see CREDITS.md) and has not yet been seen on Hypixel here - that is why {@link ForgeTracker} reports lines it does not understand
 * to the log.
 *
 * The time there is rounded UP to the minute ("1h 14m" means more than 1h 13m and at most 1h 14m): a freshly inserted item
 * immediately shows the full duration ("2h"; seven out of seven slots in both of Schiggy's tests on 09.11.), and a change to "1h 13m"
 * comes exactly at the moment the remaining time reaches 1h 13m. Under a minute the tab shows seconds ("4s", "8s", "10s"). And the
 * time does not always run in real time: while ghost farming with the Gauntlet the display jumped by one minute every 21 to 27 seconds
 * (recording, 13:17 to 13:25), at rest every 60. {@link ForgeTracker} measures this pace from the changes and factors it into the time in
 * between; {@link #erstSchaetzung} and {@link #nachWechsel} provide the anchor points.
 */
final class ForgeTab {

    static final int MAX_SLOTS = 7;

    private static final String HEADER = "Forges:";
    private static final Pattern SLOT = Pattern.compile("^(\\d)\\)\\s+(.+)$");
    private static final Pattern DURATION_PART = Pattern.compile("(\\d+)\\s*([dhms])");

    private ForgeTab() {
    }

    /** What a slot currently is. UNKNOWN: the line is there, but its format is new to us */
    enum Kind { EMPTY, LOCKED, READY, RUNNING, UNKNOWN }

    /**
     * A slot that was read.
     *
     * @param number  1 to 7
     * @param item    the item, empty for EMPTY and LOCKED
     * @param shownMs the displayed remaining time, only for RUNNING
     * @param raw     the line without the number - for the log if it is not understood
     */
    record Slot(int number, Kind kind, String item, long shownMs, String raw) {
    }

    /** The slots from the lines of the tab list (without color codes). Empty if the widget is not there */
    static List<Slot> parse(List<String> lines) {
        List<Slot> out = new ArrayList<>();
        if (lines == null) return out;

        int start = -1;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line != null && line.trim().startsWith(HEADER)) {
                start = i + 1;
                break;
            }
        }
        if (start < 0) return out;

        for (int i = start; i < lines.size(); i++) {
            String line = lines.get(i);
            Matcher m = SLOT.matcher(line == null ? "" : line.trim());
            // The widget ends with the first line that is not a slot line
            if (!m.matches()) break;
            int number = Integer.parseInt(m.group(1));
            if (number < 1 || number > MAX_SLOTS) break;
            out.add(slot(number, m.group(2).trim()));
        }
        return out;
    }

    private static Slot slot(int number, String rest) {
        if (rest.equalsIgnoreCase("LOCKED")) return new Slot(number, Kind.LOCKED, "", 0L, rest);
        if (rest.equalsIgnoreCase("EMPTY")) return new Slot(number, Kind.EMPTY, "", 0L, rest);

        // Split at the last ": ": the item could contain a colon itself, the time never does
        int cut = rest.lastIndexOf(": ");
        if (cut <= 0) return new Slot(number, Kind.UNKNOWN, "", 0L, rest);
        String item = rest.substring(0, cut).trim();
        String time = rest.substring(cut + 2).trim();
        if (item.isEmpty()) return new Slot(number, Kind.UNKNOWN, "", 0L, rest);
        if (time.equalsIgnoreCase("Ready!") || time.equalsIgnoreCase("Ready")) {
            return new Slot(number, Kind.READY, item, 0L, rest);
        }
        long shown = durationOf(time);
        return shown > 0L ? new Slot(number, Kind.RUNNING, item, shown, rest) : new Slot(number, Kind.UNKNOWN, item, 0L, rest);
    }

    /** "1d 2h 3m 4s" in milliseconds, 0 if nothing is recognized */
    static long durationOf(String text) {
        long total = 0L;
        Matcher m = DURATION_PART.matcher(text == null ? "" : text);
        while (m.find()) {
            long n = Long.parseLong(m.group(1));
            total += switch (m.group(2)) {
                case "d" -> n * 86_400_000L;
                case "h" -> n * 3_600_000L;
                case "m" -> n * 60_000L;
                default -> n * 1000L;
            };
        }
        return total;
    }

    /**
     * The resolution of a displayed time: minutes if it is in full minutes, seconds if seconds are included. A display
     * of N minutes means: more than N - 1 minutes and at most N. From one day on, hours count.
     */
    static long unitOf(long shownMs) {
        if (shownMs % 60_000L != 0L) return 1000L;
        if (nurStunden(shownMs)) return 3_600_000L;
        if (shownMs < 86_400_000L) return 60_000L;
        return shownMs % 3_600_000L != 0L ? 60_000L : shownMs % 86_400_000L != 0L ? 3_600_000L : 86_400_000L;
    }

    /**
     * From two hours on the tab only shows full hours - and rounds DOWN, not up: in the recording of 09.11. (17:03 to 17:19) it showed
     * "2h" the whole time, while the forge window said "Time Remaining: 2h 20m 24s". So "2h" means: at least two, less than
     * three hours. Under two hours it shows hours and minutes again, and there it rounds up ("1h 59m").
     */
    static boolean nurStunden(long shownMs) {
        return shownMs >= 7_200_000L && shownMs < 86_400_000L && shownMs % 3_600_000L == 0L;
    }

    /**
     * The first estimate of the remaining time when the tab list now says {@code shownMs}.
     *
     * The true remaining time lies in (shown - unit, shown]. A previous estimate that lies within it stays; if it lies above, the
     * upper limit applies; without a usable estimate (nothing known, or it was below) the middle applies. The first change of the display
     * then pins down the time exactly.
     */
    static long erstSchaetzung(long previousRest, long shownMs) {
        long unit = unitOf(shownMs);
        if (nurStunden(shownMs)) {
            // Rounded down: the true remaining time lies in [shown, shown + 1h). A previous estimate within it stays, one above it is treated as the upper
            // limit, otherwise the middle
            long upper = shownMs + unit;
            if (previousRest >= shownMs && previousRest < upper) return previousRest;
            if (previousRest >= upper) return upper - 1L;
            return shownMs + unit / 2;
        }
        long lower = Math.max(0L, shownMs - unit);
        if (previousRest > lower && previousRest <= shownMs) return previousRest;
        if (previousRest > shownMs) return shownMs;
        return shownMs - unit / 2;
    }

    /**
     * The remaining time at the moment the display changed to {@code shownMs}: exactly this time - minus the delay with
     * which the tab reports the change (it delivers the lines about three seconds apart, so on average one and a half too late; with a
     * seconds display, half a second).
     */
    static long nachWechsel(long shownMs) {
        return Math.max(0L, shownMs - Math.min(1500L, unitOf(shownMs) / 2));
    }

    /**
     * Like {@link #nachWechsel(long)}, with the previous value: with the rounded-down hour display, "3h" changes to "2h" when the remaining time falls below
     * three hours - so the change happens at {@code shown + 1h}, not at {@code shown}.
     */
    static long nachWechsel(long vorherMs, long shownMs) {
        if (nurStunden(shownMs) && vorherMs >= shownMs + 3_600_000L) {
            return shownMs + 3_600_000L - 1500L;
        }
        return nachWechsel(shownMs);
    }

    /**
     * The bounds within which the remaining time lies as long as the tab says {@code shownMs}: {lower, upper}. Rounded up for minutes and seconds
     * (shown - unit, shown], rounded down for the hour display from two hours on [shown, shown + 1h).
     */
    static long[] spanne(long shownMs) {
        if (nurStunden(shownMs)) {
            return new long[] {shownMs, shownMs + unitOf(shownMs)};
        }
        return new long[] {Math.max(0L, shownMs - unitOf(shownMs)), shownMs};
    }
}
