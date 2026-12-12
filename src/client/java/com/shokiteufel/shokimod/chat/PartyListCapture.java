package com.shokiteufel.shokimod.chat;

/**
 * The window in which the answer to the mod's own silent {@code /party list} is hidden (see {@code PartySync}). Pure: no Minecraft types.
 *
 * <p>Origin of the idea: Skysoft ({@code PartyDisplay}): the mod queries the list itself to know the names, and hides the answer - it is not meant for the player.
 * Hypixel's answer stands between two separator lines: "Party Members (3)", plus "Party Leader: ...", "Party Moderators: ...", "Party Members: ..." with blank lines in between - or
 * "You are not currently in a party.". Only what belongs to it is hidden: the two separator lines, the lines of the list, the blank lines in between and the "no party" message.
 * Other chat that comes in between stays. The window is short ({@code windowMillis}); if no answer arrives, it ends by itself, and never more is hidden than
 * two separator lines enclose.
 *
 * <p>The lines are read by {@link PartyRoster} BEFORE hiding (the chat path calls the readers first); only what the mod has already seen is hidden.
 */
public final class PartyListCapture {

    private boolean active = false;
    private long expiresAtMillis = 0;
    private int separators = 0;

    /** The query has been sent: from now on the answer is hidden, for {@code windowMillis} */
    public synchronized void start(long now, long windowMillis) {
        active = true;
        expiresAtMillis = now + windowMillis;
        separators = 0;
    }

    /** Hide nothing any more */
    public synchronized void stop() {
        active = false;
        separators = 0;
    }

    /** Is the window waiting for an answer? The cheap question before every chat line */
    public synchronized boolean isActive() {
        return active;
    }

    /** A separator line from Hypixel: only dashes (or the bars "▬"), at least ten */
    static boolean isSeparator(String line) {
        if (line.length() < 10) return false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c != '-' && c != '▬') return false;
        }
        return true;
    }

    /**
     * Should this chat line (plain text) be hidden? Only while the window is open: the first separator line, then everything that belongs to the list, until the second separator line arrives
     * (after that the window is closed).
     */
    public synchronized boolean hides(String plain, long now) {
        if (!active) return false;
        if (now > expiresAtMillis) {
            stop();
            return false;
        }
        String line = plain == null ? "" : plain.trim();
        if (isSeparator(line)) {
            separators++;
            if (separators >= 2) stop();
            return true;
        }
        // Before the first separator line it is other chat; in between only what belongs to the answer
        if (separators == 0) return false;
        return line.isEmpty() || PartyRoster.isPartyListLine(line) || PartyRoster.isNotInPartyLine(line);
    }
}
