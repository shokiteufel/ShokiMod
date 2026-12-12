package com.shokiteufel.shokimod.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Inventory > Search overlay: the rules, pure (no Minecraft types) - which sign is a search sign, where it was opened, what is suggested, how the text gets onto the two lines
 * of the sign and how the history is kept.
 *
 * <p>Origin of the idea: Skyblocker (LGPL-3.0, {@code SearchOverManager}, {@code LocalPlayerMixin}, read from the clone, as of 23.11.2026). From there come the markers and
 * the limits: Hypixel's search sign has "Enter query" in the fourth line, the input takes the first two lines (up to fifteen characters each); where it was opened is told by
 * the title of the window behind it ("Auction", "Cosmetics", "Bazaar"). The implementation is original work.
 */
public final class SearchOverlayRules {

    /** Where the search happens */
    public enum Place {
        AUCTION,
        BAZAAR
    }

    /** The input fills two lines of this many characters each */
    public static final int SIGN_LINE = 15;
    /** This is how long the search may be: two lines of the sign */
    public static final int MAX_SEARCH = 30;

    private static final String QUERY_PROMPT = "enter query";

    private SearchOverlayRules() {
    }

    /** Is this a SkyBlock search sign? {@code lines} are the four lines of the sign; the fourth carries "Enter query" */
    public static boolean isSearchSign(String[] lines) {
        if (lines == null || lines.length < 4 || lines[3] == null) return false;
        return QUERY_PROMPT.equalsIgnoreCase(lines[3].trim());
    }

    /**
     * Where was the sign opened - and should the overlay take it over?
     *
     * @param title    the title of the window behind the sign (Bazaar, Auction House ...)
     * @param bazaar   setting "Enable for Bazaar"
     * @param auction  setting "Enable for Auction House"
     * @param cosmetic setting "Enable for Ironman Cosmetics Auction House"
     * @return the place, or null if the sign stays untouched
     */
    public static Place placeFor(String title, boolean bazaar, boolean auction, boolean cosmetic) {
        if (title == null) return null;
        if (auction && title.contains("Auction") || cosmetic && title.contains("Cosmetics")) return Place.AUCTION;
        if (bazaar && title.contains("Bazaar")) return Place.BAZAAR;
        return null;
    }

    /**
     * The suggestions for the input: names in which it occurs (upper and lower case ignored) - first those that start with it, then those in which a word starts with it, then the rest;
     * within a group the order of the list is kept (which is alphabetical).
     *
     * @param names the names, alphabetically
     * @param max   at most this many; 0 or less: none
     */
    public static List<String> suggestions(Collection<String> names, String search, int max) {
        if (names == null || search == null || max <= 0) return List.of();
        String needle = search.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return List.of();
        List<String> prefix = new ArrayList<>();
        List<String> word = new ArrayList<>();
        List<String> inside = new ArrayList<>();
        for (String name : names) {
            if (name == null) continue;
            String lower = name.toLowerCase(Locale.ROOT);
            int at = lower.indexOf(needle);
            if (at < 0) continue;
            if (at == 0) prefix.add(name);
            else if (lower.charAt(at - 1) == ' ') word.add(name);
            else inside.add(name);
        }
        List<String> out = new ArrayList<>(Math.min(max, prefix.size() + word.size() + inside.size()));
        for (List<String> group : List.of(prefix, word, inside)) {
            for (String name : group) {
                if (out.size() >= max) return out;
                out.add(name);
            }
        }
        return out;
    }

    /**
     * The search split onto the two input lines of the sign: up to fifteen characters into the first, otherwise split at the last space before that - never in the middle of a word. A word without
     * a space that is longer is cut off after fifteen characters. What does not fit into the second line is dropped.
     *
     * @return two lines: the first and the second (empty if one is enough)
     */
    public static String[] splitForSign(String search) {
        String s = search == null ? "" : search;
        if (s.length() <= SIGN_LINE) return new String[] {s, ""};
        int index = s.lastIndexOf(' ', SIGN_LINE);
        if (index == -1) return new String[] {s.substring(0, SIGN_LINE), ""};
        return new String[] {s.substring(0, index), s.substring(index + 1, Math.min(index + SIGN_LINE + 1, s.length())).trim()};
    }

    /**
     * The search as it is sent to the sign. If it starts with "null", Skyblocker puts it in quotation marks (its comment: the search does not work if the input
     * from the sign contains "null" - meant are items like "Null Ovoid"); the same here, untested in the game.
     */
    public static String forSign(String search) {
        String s = search == null ? "" : search.trim();
        return s.toLowerCase(Locale.ROOT).startsWith("null") ? "\"" + s + "\"" : s;
    }

    /**
     * The input that a sign already carries: the first two lines, with a space in between (setting "Keep previous searches").
     */
    public static String previousSearch(String first, String second) {
        String a = first == null ? "" : first;
        String b = second == null ? "" : second;
        if (b.isEmpty()) return a;
        return a.endsWith(" ") ? a + b : a + " " + b;
    }

    /**
     * The history after a search: the new one at the front (if it is already in there, it moves to the front instead of appearing twice), no longer than {@code length}. Returns a new list;
     * the old one stays as it is. An empty search changes nothing.
     */
    public static List<String> addToHistory(List<String> history, String search, int length) {
        List<String> out = new ArrayList<>();
        if (history != null) out.addAll(history);
        if (search == null || search.isBlank()) return trim(out, length);
        out.remove(search);
        out.add(0, search);
        return trim(out, length);
    }

    private static List<String> trim(List<String> list, int length) {
        int keep = Math.max(0, length);
        return list.size() > keep ? new ArrayList<>(list.subList(0, keep)) : list;
    }
}
