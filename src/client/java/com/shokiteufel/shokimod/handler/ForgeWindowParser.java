package com.shokiteufel.shokimod.handler;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Read the window "The Forge" - without Minecraft classes, so that it can be tested with sample lines.
 *
 * Origin of the idea: SkyOcean (meowdding/SkyOcean, Forge Reminder, source under MIT) and the library SkyblockAPI (SkyblockAPI/SkyblockAPI, MIT, {@code ForgeAPI}), on which
 * it is built. The rules come from there: the window is called "The Forge"; the seven slots are in slots 10 to 16 of the window (slot 1 = 10, slot 7 = 16:
 * the first row inside, without the border); an occupied slot holds the item that is currently being forged (with SkyBlock ID), and its description contains
 * the line "Time Remaining: 2h 20m 24s". Without an item the slot is empty or locked. The implementation is our own work: Java, without a library, and as
 * there we store the end (now + remaining time), not the remaining time.
 *
 * The time in the window is to the second. The tab ({@link ForgeTab}) rounds up to the unit, from two hours on even down to full hours, and its display jumps
 * minute by minute while farming - the window is the exact source. A recording by the user from 09.11. shows "Time Remaining: 2h 20m 24s" for an item that the tab showed as "2h".
 *
 * Only the "Time Remaining:" of a running slot is confirmed (SkyblockAPI and the recording). How a FINISHED slot is described is not: SkyblockAPI finds no
 * time for it and forgets the slot. Here a slot with an item and a line with "collect" or "ready" counts as finished; everything else is UNKNOWN and is not
 * touched, but written to the log once ({@link ForgeWindow}).
 */
final class ForgeWindowParser {

    static final String TITLE = "The Forge";
    /** Slot 1 is in slot 10 of the window, slot 7 in 16 */
    static final int FIRST_CONTAINER_SLOT = 10;
    static final int LAST_CONTAINER_SLOT = 16;
    /** A window in which fewer slots are occupied is not filled yet: the server delivers the slots shortly after opening. The window has a border and buttons, even with an empty forge */
    static final int POPULATED_AT_LEAST = 10;

    private static final Pattern TIME_REMAINING = Pattern.compile("^Time Remaining:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern COLLECT = Pattern.compile("(?i)collect|ready");
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    private static final Pattern LEADING_COUNT = Pattern.compile("^\\d+\\s*x\\s+");
    private static final Pattern TRAILING_COUNT = Pattern.compile("\\s+x\\s*\\d+$");

    private ForgeWindowParser() {
    }

    /** What a slot in the window is. UNKNOWN: item present, but neither a time nor a hint to collect */
    enum Kind { RUNNING, READY, NONE, UNKNOWN }

    /**
     * A slot that was read.
     *
     * @param number      1 to 7
     * @param item        the name of the item, empty for NONE
     * @param remainingMs the remaining time to the second, only for RUNNING
     * @param raw         the lines of the description, separated by " | " - for the log if they are not understood
     */
    record Entry(int number, Kind kind, String item, long remainingMs, String raw) {
    }

    /** Is this the forge window? The title without color codes, ignoring upper and lower case */
    static boolean isForgeTitle(String title) {
        return title != null && TITLE.equalsIgnoreCase(COLOUR_CODE.matcher(title).replaceAll("").trim());
    }

    /** The forge slot (1 to 7) for a slot of the window; 0 if it does not belong to it */
    static int numberOf(int containerIndex) {
        if (containerIndex < FIRST_CONTAINER_SLOT || containerIndex > LAST_CONTAINER_SLOT) return 0;
        return containerIndex - FIRST_CONTAINER_SLOT + 1;
    }

    /** Is the window filled, so that an empty slot is really empty? Counts the occupied slots of the forge itself, without the backpack */
    static boolean populated(int filledSlots) {
        return filledSlots >= POPULATED_AT_LEAST;
    }

    /**
     * Read one slot of the window.
     *
     * @param containerIndex   the slot in the window (not in the backpack)
     * @param hasSkyBlockId    whether the item has a SkyBlock ID - border, buttons and empty slots have none
     * @param name             the name of the item without color codes
     * @param lore             the lines of its description without color codes
     * @return the slot, or null if the window slot does not belong to the forge
     */
    static Entry read(int containerIndex, boolean hasSkyBlockId, String name, List<String> lore) {
        int number = numberOf(containerIndex);
        if (number == 0) return null;
        if (!hasSkyBlockId) return new Entry(number, Kind.NONE, "", 0L, "");

        String item = name == null ? "" : name.trim();
        StringBuilder raw = new StringBuilder();
        boolean collect = false;
        long remaining = 0L;
        boolean timeLine = false;
        if (lore != null) {
            for (String line : lore) {
                String text = line == null ? "" : line.trim();
                if (text.isEmpty()) continue;
                if (raw.length() > 0) raw.append(" | ");
                raw.append(text);
                Matcher m = TIME_REMAINING.matcher(text);
                if (m.matches()) {
                    timeLine = true;
                    remaining = ForgeTab.durationOf(m.group(1));
                } else if (COLLECT.matcher(text).find()) {
                    collect = true;
                }
            }
        }
        // There is only a time while the item is running; "Time Remaining: 0s" is already finished
        if (timeLine && remaining > 0L) return new Entry(number, Kind.RUNNING, item, remaining, raw.toString());
        if (timeLine || collect) return new Entry(number, Kind.READY, item, 0L, raw.toString());
        return new Entry(number, Kind.UNKNOWN, item, 0L, raw.toString());
    }

    /**
     * The name of an item in a form that is the same between window and tab list: lowercase, without color codes, without a quantity before it ("2x ") or after it
     * (" x2") and without characters that are not letters or digits.
     */
    static String normal(String name) {
        if (name == null) return "";
        String text = COLOUR_CODE.matcher(name).replaceAll("").trim().toLowerCase(Locale.ROOT);
        text = LEADING_COUNT.matcher(text).replaceFirst("");
        text = TRAILING_COUNT.matcher(text).replaceFirst("");
        return text.replaceAll("[^a-z0-9]", "");
    }

    /** Is it the same item - according to {@link #normal}? Only equality: a name that is only CONTAINED is a different one ("Refined Diamond" and "Refined Diamond Block") */
    static boolean sameItem(String a, String b) {
        String x = normal(a);
        return !x.isEmpty() && x.equals(normal(b));
    }
}
