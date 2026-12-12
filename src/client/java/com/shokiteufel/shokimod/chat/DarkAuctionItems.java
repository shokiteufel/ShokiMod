package com.shokiteufel.shokimod.chat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat > Dark Auction Item Display: In the Dark Auction Sirius first names the item ("First up we have a Nether Artifact, the starting bid is 50,000 Coins!") and
 * at the end only says "The highest bidder was Name with a bid of 25,950,000 Coins!" - here the name of the item follows the second line in grey.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code DarkAuctionItemDisplay}). The rule comes from there: The line with the starting bid ("First/Next up we have ...") is
 * remembered and stays; the next line with the highest bid or with "No one made any bids!" gets " (<item>)" appended in grey, and the remembered
 * item is forgotten afterwards (also on world change). The implementation is our own work: Java, patterns for the line without colour codes, the line is extended piece by piece
 * ({@link StyledText}), so that click and hover text remain.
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

    /** The line with the item after it, or null (not responsible, or without a remembered item) */
    StyledText line(StyledText cur) {
        String plain = cur.plain();
        // Both lines address Sirius: the cheap look before the patterns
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
