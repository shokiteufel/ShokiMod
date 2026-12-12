package com.shokiteufel.shokimod.scanner;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The chat line with which Hypixel reports a craft: "You Supercrafted Whale Bait x1,298!". The result usually lands directly in the sack
 * ("[Sacks] +1,298 items, -10,384 items. (Last 5s.)" five seconds later) and looked like a find to the profit tracker -
 * but self-made goods are never loot (Schiggy, 09.11., 14:00: 1,298 Whale Bait in the tracker).
 */
final class CraftZeile {

    /** "You Supercrafted Whale Bait x1,298!" - the amount is missing for a single item */
    private static final Pattern GECRAFTET = Pattern.compile("^You (?:Super)?[Cc]rafted (.+?)(?: x([\\d,]+))?!?$");

    private CraftZeile() {
    }

    /** What was crafted and how much */
    record Gecraftet(String name, int menge) {
    }

    /** The details of a craft line (without color codes); null if the line is not one */
    static Gecraftet lesen(String zeile) {
        if (zeile == null) return null;
        Matcher m = GECRAFTET.matcher(zeile.trim());
        if (!m.matches()) return null;
        String name = m.group(1).trim();
        if (name.isEmpty()) return null;
        int menge = 1;
        if (m.group(2) != null) {
            try {
                menge = Integer.parseInt(m.group(2).replace(",", ""));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return menge > 0 ? new Gecraftet(name, menge) : null;
    }
}
