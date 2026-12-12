package com.shokiteufel.shokimod.util;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The calculation behind "Calendar real time": from the line "Starts in: 1d 14h 58m 9s" in the "Calendar and Events" screen to the point in time at which the event begins in real time.
 *
 * <p>Origin: Skyblocker ({@code DateCalculatorTooltip}, section {@code Events}). What was adopted is the rule (count the time until the start onto the current time, add 30 seconds
 * and truncate to the minute, i.e. round to the nearest minute; spelling "Wed Dec 2 2026 07:55"). The implementation is our own work: pure calculation without Minecraft, and the
 * reference point is remembered ({@link Baselines}) instead of being counted anew on every frame.
 */
public final class CalendarDates {

    /** The title of the screen with the events, without color codes */
    public static final String WINDOW_TITLE = "Calendar and Events";

    /** "Starts in: 1d 14h 58m 9s" - each of the four units may be missing, at least one must be there */
    private static final Pattern STARTS_IN = Pattern.compile("Starts in:\\s*(?:(\\d+)d)?\\s*(?:(\\d+)h)?\\s*(?:(\\d+)m)?\\s*(?:(\\d+)s)?");

    private static final long MINUTE = 60_000L;
    private static final DateTimeFormatter FORMAT_24 = DateTimeFormatter.ofPattern("EEE MMM d yyyy HH:mm", Locale.US);
    private static final DateTimeFormatter FORMAT_12 = DateTimeFormatter.ofPattern("EEE MMM d yyyy h:mm a", Locale.US);

    private CalendarDates() {
    }

    /** Is this the title of the calendar screen (color codes and margins do not matter)? */
    public static boolean isCalendarTitle(String title) {
        if (title == null) return false;
        return WINDOW_TITLE.equals(TextCodes.strip(title).trim());
    }

    /**
     * The seconds stated in a line "Starts in: ..." - or -1 if it is not such a line (or no number is there). The line must begin with it; what comes after
     * does not matter.
     */
    public static long secondsUntil(String line) {
        if (line == null) return -1;
        Matcher m = STARTS_IN.matcher(TextCodes.strip(line).trim());
        if (!m.lookingAt()) return -1;
        long days = number(m.group(1));
        long hours = number(m.group(2));
        long minutes = number(m.group(3));
        long seconds = number(m.group(4));
        if (days < 0 && hours < 0 && minutes < 0 && seconds < 0) return -1;
        return Math.max(days, 0) * 86_400L + Math.max(hours, 0) * 3_600L + Math.max(minutes, 0) * 60L + Math.max(seconds, 0);
    }

    private static long number(String digits) {
        if (digits == null) return -1;
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            // so many digits that it cannot be a time
            return -1;
        }
    }

    /** When it begins: {@code base} plus the seconds, rounded to the nearest full minute (like Skyblocker: add 30 seconds, truncate to the minute) */
    public static long startMillis(long base, long seconds) {
        long raw = base + seconds * 1000L + MINUTE / 2;
        return Math.floorDiv(raw, MINUTE) * MINUTE;
    }

    /** The point in time as text, for example "Wed Dec 2 2026 07:55" (24 hours) or "Wed Dec 2 2026 7:55 AM" */
    public static String format(long millis, boolean hour24, ZoneId zone) {
        DateTimeFormatter f = hour24 ? FORMAT_24 : FORMAT_12;
        return f.withZone(zone).format(java.time.Instant.ofEpochMilli(millis));
    }

    /**
     * The reference point per event: "Starts in: 1d 14h" applies from the moment at which the line was first visible, and the date should not shift just because you
     * keep the mouse on it longer. If the text of a line changes (Hypixel renews the time), the new moment applies from then on. A different screen starts over.
     */
    public static final class Baselines {

        /** The screen never shows more events; beyond that it is cleared */
        static final int MAX_ENTRIES = 128;

        private record Seen(String text, long at) {
        }

        private final Map<String, Seen> seen = new HashMap<>();
        private Object window;

        /** The moment from which {@code text} (the line "Starts in: ...") of the event {@code key} applies */
        public long baseFor(Object forWindow, String key, String text, long now) {
            if (forWindow != window) {
                seen.clear();
                window = forWindow;
            }
            Seen old = seen.get(key);
            if (old != null && old.text().equals(text)) return old.at();
            // A screen has only a few events; if the list grows anyway (keys that never recur), it is cleared instead of getting big
            if (seen.size() >= MAX_ENTRIES) seen.clear();
            seen.put(key, new Seen(text, now));
            return now;
        }

        /** Forget everything (screen closed) */
        public void clear() {
            seen.clear();
            window = null;
        }
    }
}
