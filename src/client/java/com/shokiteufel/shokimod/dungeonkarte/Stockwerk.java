package com.shokiteufel.shokimod.dungeonkarte;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The floor from the sidebar: "The Catacombs (F5)" is 5, "(M7)" (Master) 7, "(E)" the entrance 0 */
public final class Stockwerk {

    private static final Pattern KLAMMER = Pattern.compile("\\((?:[FM](\\d)|(E))\\)");

    private Stockwerk() {
    }

    /** The floor of a line without color codes; null if it contains no indication */
    public static Integer aus(String zeile) {
        if (zeile == null) return null;
        Matcher m = KLAMMER.matcher(zeile);
        if (!m.find()) return null;
        return m.group(2) != null ? Integer.valueOf(0) : Integer.valueOf(m.group(1));
    }
}
