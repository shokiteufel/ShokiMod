package com.shokiteufel.shokimod.chat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat > Dark Auction Item Display: Sirius nennt in der Dark Auction erst das Stück ("First up we have a Nether Artifact, the starting bid is 50,000 Coins!") und
 * sagt am Ende nur "The highest bidder was Name with a bid of 25,950,000 Coins!" - hier steht der Name des Stücks hinter der zweiten Zeile in Grau.
 *
 * Herkunft der Idee: SkyHanni (LGPL-2.1, {@code DarkAuctionItemDisplay}). Von dort stammt die Regel: Die Zeile mit dem Startgebot ("First/Next up we have ...") wird
 * gemerkt und bleibt stehen; die nächste Zeile mit dem höchsten Gebot oder mit "No one made any bids!" bekommt " (<Stück>)" in Grau angehängt, und das gemerkte
 * Stück ist danach vergessen (auch beim Weltwechsel). Die Umsetzung ist eigene Arbeit: Java, Muster für die Zeile ohne Farbcodes, die Zeile wird Stück für Stück
 * ({@link StyledText}) verlängert, sodass Klick und Text beim Zeigen bleiben.
 */
final class DarkAuctionItems {

    private static final Pattern NEXT = Pattern.compile(
            "\\[NPC] Sirius: (?:First|Next) up we have an? (?<item>[^,]+), the starting bid is [\\d,]+ Coins!");
    private static final Pattern BID = Pattern.compile(
            "\\[NPC] Sirius: (?:The highest bidder was \\w+ with a bid of [\\d,]+ Coins!|No one made any bids!.*)");

    private String lastItem = null;

    void reset() {
        lastItem = null;
    }

    /** Die Zeile mit dem Stück dahinter, oder null (nicht zuständig, oder ohne gemerktes Stück) */
    StyledText line(StyledText cur) {
        String plain = cur.plain();
        // Beide Zeilen sprechen Sirius an: der billige Blick vor den Mustern
        if (!plain.startsWith("[NPC] Sirius:")) return null;
        Matcher next = NEXT.matcher(plain);
        if (next.matches()) {
            lastItem = next.group("item");
            return null;
        }
        if (lastItem == null || !BID.matcher(plain).matches()) return null;
        String item = lastItem;
        lastItem = null;
        return cur.append(StyledText.ofLegacy("§7 (" + item + ")"));
    }
}
