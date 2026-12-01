package com.shokiteufel.shokimod.util;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Das Rechnen hinter "Calendar real time": aus der Zeile "Starts in: 1d 14h 58m 9s" im Fenster "Calendar and Events" den Zeitpunkt, an dem das Ereignis in echt beginnt.
 *
 * <p>Herkunft: Skyblocker ({@code DateCalculatorTooltip}, Abschnitt {@code Events}). Uebernommen ist die Regel (die Zeit bis zum Beginn zur jetzigen Uhrzeit zaehlen, 30 Sekunden
 * dazu und auf die Minute abschneiden, also auf die naechste Minute runden; Schreibweise "Wed Dec 2 2026 07:55"). Die Umsetzung ist eigene Arbeit: reines Rechnen ohne Minecraft, und der
 * Bezugspunkt wird gemerkt ({@link Baselines}), statt bei jedem Bild neu zu zaehlen.
 */
public final class CalendarDates {

    /** Der Titel des Fensters mit den Ereignissen, ohne Farbcodes */
    public static final String WINDOW_TITLE = "Calendar and Events";

    /** "Starts in: 1d 14h 58m 9s" - jede der vier Einheiten darf fehlen, mindestens eine muss da sein */
    private static final Pattern STARTS_IN = Pattern.compile("Starts in:\\s*(?:(\\d+)d)?\\s*(?:(\\d+)h)?\\s*(?:(\\d+)m)?\\s*(?:(\\d+)s)?");

    private static final long MINUTE = 60_000L;
    private static final DateTimeFormatter FORMAT_24 = DateTimeFormatter.ofPattern("EEE MMM d yyyy HH:mm", Locale.US);
    private static final DateTimeFormatter FORMAT_12 = DateTimeFormatter.ofPattern("EEE MMM d yyyy h:mm a", Locale.US);

    private CalendarDates() {
    }

    /** Ist das der Titel des Kalender-Fensters (Farbcodes und Raender stoeren nicht)? */
    public static boolean isCalendarTitle(String title) {
        if (title == null) return false;
        return WINDOW_TITLE.equals(title.replaceAll("§.", "").trim());
    }

    /**
     * Die Sekunden, die in einer Zeile "Starts in: ..." stehen - oder -1, wenn es keine solche Zeile ist (oder keine Zahl da steht). Die Zeile muss damit anfangen; was dahinter kommt,
     * stoert nicht.
     */
    public static long secondsUntil(String line) {
        if (line == null) return -1;
        Matcher m = STARTS_IN.matcher(line.replaceAll("§.", "").trim());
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
            // so viele Ziffern, dass es keine Zeit sein kann
            return -1;
        }
    }

    /** Wann es anfaengt: {@code base} plus die Sekunden, auf die naechste ganze Minute gerundet (wie Skyblocker: 30 Sekunden dazu, auf die Minute abschneiden) */
    public static long startMillis(long base, long seconds) {
        long raw = base + seconds * 1000L + MINUTE / 2;
        return Math.floorDiv(raw, MINUTE) * MINUTE;
    }

    /** Der Zeitpunkt als Text, zum Beispiel "Wed Dec 2 2026 07:55" (24 Stunden) oder "Wed Dec 2 2026 7:55 AM" */
    public static String format(long millis, boolean hour24, ZoneId zone) {
        DateTimeFormatter f = hour24 ? FORMAT_24 : FORMAT_12;
        return f.withZone(zone).format(java.time.Instant.ofEpochMilli(millis));
    }

    /**
     * Der Bezugspunkt je Ereignis: "Starts in: 1d 14h" gilt von dem Augenblick an, in dem die Zeile erstmals zu sehen war, und das Datum soll sich nicht verschieben, nur weil man
     * laenger mit der Maus darauf bleibt. Aendert sich der Text einer Zeile (Hypixel erneuert die Zeit), gilt ab da der neue Augenblick. Ein anderes Fenster beginnt von vorn.
     */
    public static final class Baselines {

        /** Mehr Ereignisse zeigt das Fenster nie; darueber wird geleert */
        static final int MAX_ENTRIES = 128;

        private record Seen(String text, long at) {
        }

        private final Map<String, Seen> seen = new HashMap<>();
        private Object window;

        /** Der Augenblick, ab dem {@code text} (die Zeile "Starts in: ...") des Ereignisses {@code key} gilt */
        public long baseFor(Object forWindow, String key, String text, long now) {
            if (forWindow != window) {
                seen.clear();
                window = forWindow;
            }
            Seen old = seen.get(key);
            if (old != null && old.text().equals(text)) return old.at();
            // Ein Fenster hat nur wenige Ereignisse; waechst die Liste trotzdem (Schluessel, die nie wiederkehren), wird sie geleert statt gross
            if (seen.size() >= MAX_ENTRIES) seen.clear();
            seen.put(key, new Seen(text, now));
            return now;
        }

        /** Alles vergessen (Fenster zu) */
        public void clear() {
            seen.clear();
            window = null;
        }
    }
}
