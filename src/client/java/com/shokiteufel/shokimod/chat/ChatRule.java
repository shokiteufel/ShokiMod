package com.shokiteufel.shokimod.chat;

import java.util.regex.Pattern;

/**
 * A rule that recognizes a chat line (without color codes): exact wording, at the start, by a word fragment or as a pattern for the whole line.
 *
 * The filter runs for every chat line, so every pattern is preceded by a cheap pre-filter: a word fragment that must be in every line
 * the pattern matches ({@code contains} costs a fraction of a pattern). The patterns are compiled once and live in {@code static final}.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code ChatFilter}): there the messages are lists of "exactly this line", "line matches this pattern",
 * "line starts like this" and "line contains that". The implementation is our own work: Java, one rule type instead of four lists, the pre-filter, and all patterns
 * against the plain text of the line instead of the version with color codes.
 */
public record ChatRule(Kind kind, String text, Pattern pattern) {

    public enum Kind {
        EXACT, STARTS_WITH, CONTAINS, REGEX
    }

    /** The line is exactly this text */
    public static ChatRule exact(String text) {
        return new ChatRule(Kind.EXACT, text, null);
    }

    /** The line starts with this text */
    public static ChatRule startsWith(String text) {
        return new ChatRule(Kind.STARTS_WITH, text, null);
    }

    /** The line contains this text */
    public static ChatRule contains(String text) {
        return new ChatRule(Kind.CONTAINS, text, null);
    }

    /** The whole line matches the pattern; {@code needle} must be in every line it matches (the pre-filter), empty means without */
    public static ChatRule regex(String needle, String regex) {
        return new ChatRule(Kind.REGEX, needle, Pattern.compile(regex));
    }

    /** A pattern without pre-filter */
    public static ChatRule regex(String regex) {
        return regex("", regex);
    }

    public boolean hits(String line) {
        switch (kind) {
            case EXACT:
                return line.equals(text);
            case STARTS_WITH:
                return line.startsWith(text);
            case CONTAINS:
                return line.contains(text);
            default:
                return (text.isEmpty() || line.contains(text)) && pattern.matcher(line).matches();
        }
    }

    /** Does one of the rules match? */
    public static boolean any(ChatRule[] rules, String line) {
        for (int i = 0; i < rules.length; i++) {
            if (rules[i].hits(line)) return true;
        }
        return false;
    }

    /** The rules of several groups one after another */
    public static ChatRule[] join(ChatRule[]... groups) {
        int n = 0;
        for (ChatRule[] g : groups) n += g.length;
        ChatRule[] out = new ChatRule[n];
        int at = 0;
        for (ChatRule[] g : groups) {
            System.arraycopy(g, 0, out, at, g.length);
            at += g.length;
        }
        return out;
    }
}
