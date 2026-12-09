package com.shokiteufel.shokimod.scanner;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Die Chatzeile, mit der Hypixel das Abholen eines Basar-Kaufauftrags meldet:
 * "[Bazaar] Claimed 29,760x Ink Sac worth 72,912,000 coins bought for 2,450 each!".
 *
 * <p>Die Ware landet bei einem Spieler mit Sack-Aufnahme direkt im Sack ("[Sacks] +29,760 items. (Last 5s.)" einige Sekunden später) und
 * sah für den Profit-Tracker wie ein Fund aus: Sie stand im Kasten, und Rare Loot teilte sie in die Gilde ("RARE DROP! 29760x Ink Sac",
 * Cobnick, 09.12.). Gekaufte Ware ist nie Beute - wie bei einer Craft-Zeile (siehe {@link CraftZeile}) wird sie hier vorgemerkt, und die
 * nächste Sack-Meldung zieht sie ab.
 *
 * <p>Nicht gemeint ist die Abholung von Münzen eines Verkaufs ("Claimed 1,234 coins from selling ..."): Sie hat kein "Nx" vor dem Namen.
 */
final class BazaarZeile {

    /** "[Bazaar] Claimed 29,760x Ink Sac worth 72,912,000 coins bought for 2,450 each!" - der Preis darf auch "4.8M" lauten */
    private static final Pattern GEHOLT = Pattern.compile(
            "^\\[Bazaar] Claimed ([\\d,]+)x (.+?) worth [\\d,.]+[kKmMbB]? coins bought for [\\d,.]+[kKmMbB]? each!?$");

    private BazaarZeile() {
    }

    /** Was beim Abholen eines Kaufauftrags ankam und wie viel */
    record Geholt(String name, int menge) {
    }

    /** Die Angaben einer Abhol-Zeile (ohne Farbcodes); null, wenn die Zeile keine ist */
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
