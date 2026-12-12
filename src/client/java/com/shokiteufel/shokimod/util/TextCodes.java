package com.shokiteufel.shokimod.util;

/**
 * Remove colour and format codes ("§a", "§l") from a text without building a pattern on every call.
 *
 * <p>{@code String.replaceAll} compiles its pattern anew on every call. But window titles, sidebar lines and description lines are cleaned in every
 * tick, by up to ten handlers per tick (review of the tick handlers, 09.12.2026). The loops here deliver exactly the same as the patterns they replace
 * (the test compares them on random texts), and return a text without "§" unchanged - without creating anything.
 */
public final class TextCodes {

    private TextCodes() {
    }

    /**
     * The same as {@code text.replaceAll("§.", "")}: every "§" together with the character after it, no matter which (except a line terminator, which the dot of a pattern
     * does not match). Like the pattern, a character beyond the basic plane (a surrogate pair) counts as one character. A "§" at the end stays.
     */
    public static String strip(String text) {
        int first = text.indexOf('§');
        if (first < 0) return text;
        int length = text.length();
        StringBuilder out = null;
        int from = 0;
        for (int i = first; i < length - 1; i++) {
            if (text.charAt(i) != '§') continue;
            char next = text.charAt(i + 1);
            if (isLineEnd(next)) continue;
            int skip = Character.isHighSurrogate(next) && i + 2 < length && Character.isLowSurrogate(text.charAt(i + 2)) ? 2 : 1;
            if (out == null) out = new StringBuilder(length);
            out.append(text, from, i);
            i += skip;
            from = i + 1;
        }
        return out == null ? text : out.append(text, from, length).toString();
    }

    /**
     * The same as {@code text.replaceAll("(?i)§[0-9A-FK-OR]", "")}: only real colour and format codes (0-9, a-f, k-o, r, upper or lower case), any other
     * letter after a "§" stays.
     */
    public static String stripLegacy(String text) {
        int first = text.indexOf('§');
        if (first < 0) return text;
        int length = text.length();
        StringBuilder out = null;
        int from = 0;
        for (int i = first; i < length - 1; i++) {
            if (text.charAt(i) == '§' && isLegacyCode(text.charAt(i + 1))) {
                if (out == null) out = new StringBuilder(length);
                out.append(text, from, i);
                // The character after the "§" belongs to the code and cannot start a new one itself
                i++;
                from = i + 1;
            }
        }
        return out == null ? text : out.append(text, from, length).toString();
    }

    /** 0-9, a-f, k-o and r, upper or lower case */
    private static boolean isLegacyCode(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F')
                || (c >= 'k' && c <= 'o') || (c >= 'K' && c <= 'O') || c == 'r' || c == 'R';
    }

    /** What the dot of a pattern does not match: line terminators */
    private static boolean isLineEnd(char c) {
        return c == '\n' || c == '\r' || c == '\u0085' || c == ' ' || c == ' ';
    }
}
