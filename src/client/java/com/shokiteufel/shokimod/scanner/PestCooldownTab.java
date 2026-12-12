package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.handler.PestTimer;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The pest cooldown in the Garden, read from the "Pests" widget of the tab list (since 2.9.8).
 *
 * <p>As soon as the widget is on (/widget), Hypixel writes lines there under the heading "Pests:" such as
 *
 * <pre>
 * Pests: (3)
 *  Alive: 3
 *  Infested Plots: 4, 5
 *  Cooldown: 1m 58s
 * </pre>
 *
 * "Cooldown:" is the time still remaining until pests may spawn again - or "READY", or "MAX PESTS" if eight are already alive ("Alive: 8"). The patterns are those of
 * SkyHanni ({@code PestSpawnTimer}, REGEX-TEST lines: " Cooldown: READY", " Cooldown: 1m 58s", " Cooldown: 1m", " Cooldown: 58s", " Cooldown: MAX PESTS", " Alive: 8").
 * The search goes by the wording after the heading, not by the position in the list - Hypixel likes to shift its widgets by a column.
 *
 * <p>Only pure input is read: {@link #read} and {@link #parseCooldown} do not know the game. The result goes to {@link PestTimer}.
 */
public final class PestCooldownTab {

    /** At most this many pests are alive at the same time: then no more spawn */
    public static final int MAX_PESTS_ALIVE = 8;
    /** This many lines after the heading still belong to the widget */
    private static final int WIDGET_LINES = 6;

    private static final Pattern HEADER = Pattern.compile("^Pests:", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALIVE = Pattern.compile("^Alive:\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern COOLDOWN = Pattern.compile("^Cooldown:\\s*(.*)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME = Pattern.compile("^(?:(\\d{1,2})m)?\\s*(?:(\\d{1,2})s)?\\b");

    /** What the line says: this many seconds left, ready, or too many pests alive */
    public enum Kind {
        SECONDS, READY, MAX_PESTS
    }

    /** One reading; {@code seconds} only applies for {@link Kind#SECONDS} */
    public record Reading(Kind kind, int seconds) {
    }

    private PestCooldownTab() {
    }

    /** Pure: the reading from a "Cooldown: ..." line, or null if the line is not one or says nothing readable */
    static Reading parseCooldown(String line) {
        if (line == null) return null;
        Matcher m = COOLDOWN.matcher(line.trim());
        if (!m.find()) return null;
        String rest = m.group(1).trim();
        if (rest.toUpperCase(java.util.Locale.ROOT).startsWith("READY")) return new Reading(Kind.READY, 0);
        if (rest.toUpperCase(java.util.Locale.ROOT).startsWith("MAX PESTS")) return new Reading(Kind.MAX_PESTS, 0);
        Matcher t = TIME.matcher(rest);
        if (!t.find() || (t.group(1) == null && t.group(2) == null)) return null;
        int minutes = t.group(1) == null ? 0 : Integer.parseInt(t.group(1));
        int seconds = t.group(2) == null ? 0 : Integer.parseInt(t.group(2));
        return new Reading(Kind.SECONDS, minutes * 60 + seconds);
    }

    /** Pure: the number after "Alive:", or -1 */
    static int aliveOf(String line) {
        if (line == null) return -1;
        Matcher m = ALIVE.matcher(line.trim());
        if (!m.find()) return -1;
        try {
            return Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Pure: the reading from the lines of the tab list, or null if the widget is not in it or has no readable line. If eight pests are already alive ("Alive: 8"), that applies, even
     * if a "Cooldown:" line is there too (Hypixel sometimes sends the widget only partially - SkyHanni checks the same first).
     */
    static Reading read(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            String header = TabText.tidy(lines.get(i));
            if (!HEADER.matcher(header).find()) continue;
            int alive = -1;
            Reading cooldown = null;
            for (int j = i + 1; j < lines.size() && j <= i + WIDGET_LINES; j++) {
                String line = TabText.tidy(lines.get(j));
                if (line.isEmpty()) continue;
                int count = aliveOf(line);
                if (count >= 0) alive = count;
                Reading reading = parseCooldown(line);
                if (reading != null) cooldown = reading;
            }
            if (alive >= MAX_PESTS_ALIVE) return new Reading(Kind.MAX_PESTS, 0);
            return cooldown;
        }
        return null;
    }

    /** Called by the tab list poller: reads the widget and passes the reading to the timer */
    public static void processTabList(List<String> lines) {
        Reading reading = read(lines);
        if (reading != null) PestTimer.onReading(reading, System.currentTimeMillis());
    }
}
