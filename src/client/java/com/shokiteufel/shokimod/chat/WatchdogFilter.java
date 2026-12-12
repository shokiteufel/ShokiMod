package com.shokiteufel.shokimod.chat;

/**
 * Chat Filter Types > Watchdog: the message in which Hypixel brags about how many players have been banned.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code WatchdogHider}). The rule comes from there: The block starts with "[WATCHDOG ANNOUNCEMENT]" and ends
 * with an empty line; at most ten lines. The implementation is original work: Java. Difference: SkyHanni recognizes start and end by two
 * differently colored empty lines and subsequently deletes the empty line BEFORE the block; in plain text both look the same, and there is no subsequent
 * deletion here - the empty line before it stays (the "Empty" switch hides it), and the end is the first empty line after the
 * first text.
 */
final class WatchdogFilter {

    private static final String ANNOUNCEMENT = "[WATCHDOG ANNOUNCEMENT]";
    private static final int MAX_LINES = 10;
    private static final long MAX_MS = 5000L;

    private boolean inside = false;
    private boolean sawText = false;
    private int lines = 0;
    private long startedAt = 0L;

    void reset() {
        inside = false;
        sawText = false;
        lines = 0;
    }

    /** One line; null means the filter has nothing to say about it */
    ChatVerdict line(String line, long now) {
        if (inside && now - startedAt > MAX_MS) reset();
        if (!inside) {
            if (!line.equals(ANNOUNCEMENT)) return null;
            inside = true;
            sawText = false;
            lines = 1;
            startedAt = now;
            return ChatVerdict.HIDE;
        }
        lines++;
        if (line.isBlank()) {
            if (sawText || lines > MAX_LINES) reset();
        } else {
            sawText = true;
            if (lines > MAX_LINES) reset();
        }
        return ChatVerdict.HIDE;
    }
}
