package com.shokiteufel.shokimod.scanner;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The chat line with which Hypixel reports claiming a Bazaar buy order:
 * "[Bazaar] Claimed 29,760x Ink Sac worth 72,912,000 coins bought for 2,450 each!".
 *
 * <p>For a player with sack pickup the goods land directly in the sack ("[Sacks] +29,760 items. (Last 5s.)" a few seconds later) and
 * looked like a find to the profit tracker: they were in the box, and Rare Loot shared them with the guild ("RARE DROP! 29760x Ink Sac",
 * Cobnick, 09.12.). Bought goods are never loot - as with a craft line (see {@link CraftZeile}) they are noted here in advance, and the
 * next sack message deducts them.
 *
 * <p>Not meant is claiming the coins of a sale ("Claimed 1,234 coins from selling ..."): it has no "Nx" before the name.
 */
final class BazaarZeile {

    /** "[Bazaar] Claimed 29,760x Ink Sac worth 72,912,000 coins bought for 2,450 each!" - the price may also read "4.8M" */
    private static final Pattern GEHOLT = Pattern.compile(
            "^\\[Bazaar] Claimed ([\\d,]+)x (.+?) worth [\\d,.]+[kKmMbB]? coins bought for [\\d,.]+[kKmMbB]? each!?$");

    private BazaarZeile() {
    }

    /** What arrived when claiming a buy order and how much */
    record Geholt(String name, int menge) {
    }

    /** The details of a claim line (without color codes); null if the line is not one */
    static Geholt lesen(String zeile) {
        if (zeile == null) return null;
        Matcher m = GEHOLT.matcher(zeile.trim());
        if (!m.matches()) return null;
        String name = m.group(2).trim();
        if (name.isEmpty()) return null;
        int menge;
        try {
            menge = Integer.parseInt(m.group(1).replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
        return menge > 0 ? new Geholt(name, menge) : null;
    }
}
