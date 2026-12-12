package com.shokiteufel.shokimod.chat;

/**
 * Chat (part 4) > Translator: the last messages that carry a click to translate. The click of the chat line calls {@code /shoki translateline <number>}; the
 * number says which text it means, so that the whole text is not in the command (it could be read there, would be too long and could be split wrongly).
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code TranslatorCommand}): There the text itself is in the command ({@code /shtranslate <text>}). The implementation is original work:
 * Java, a ring of one hundred entries; an older number is forgotten.
 */
public final class TranslateLines {

    /** How many messages the mod keeps */
    static final int CAPACITY = 100;
    /** A longer message is not remembered (Hypixel allows less; it protects against a huge request) */
    static final int MAX_LENGTH = 1000;

    private static final String[] TEXTS = new String[CAPACITY];
    private static int next = 0;

    private TranslateLines() {
    }

    /** Remembers the text and returns its number (never negative, always counts on) */
    public static synchronized int remember(String text) {
        String t = text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) : text;
        int id = next++;
        TEXTS[id % CAPACITY] = t;
        // A number that is more than a hundred numbers back has fallen out of the ring (get checks this)
        return id;
    }

    /** The text for a number, or null if it has already been forgotten (or the number never existed) */
    public static synchronized String get(int id) {
        if (id < 0 || id >= next || next - id > CAPACITY) return null;
        return TEXTS[id % CAPACITY];
    }

    /** Forget everything (the tests) */
    static synchronized void clear() {
        java.util.Arrays.fill(TEXTS, null);
        next = 0;
    }
}
