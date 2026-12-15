package com.shokiteufel.shokimod.scanner;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The rewards of a Starlyn or farming contest, claimed in the menu: "STARLYN CONTEST REWARDS CLAIMED", below it "REWARDS" and one indented
 * line per item ("Miria's Coupon x780", "+17 First-Class Safari Ticket").
 *
 * <p>They were earned long before and are no find of this moment. The coupons drop straight into the sack, whose message half a minute later
 * listed them as a gain: they were in the profit tracker, and Rare Loot told the party "LOOTSHARE DROP! 780x Miria's Coupon" (user, 15.12.).
 * As with a Bazaar claim (see {@link BazaarZeile}) the amounts are set aside here, and whoever sees the items afterwards deducts them.
 */
final class ContestRewards {

    private static final Pattern START = Pattern.compile("^[A-Z][A-Z' ]* CONTEST REWARDS CLAIMED!?$");
    private static final Pattern COLOUR = Pattern.compile("§.");
    private static final Pattern AMOUNT_BEHIND = Pattern.compile("^(.+?) x([\\d,]+)$");
    private static final Pattern AMOUNT_BEFORE = Pattern.compile("^\\+?([\\d,]+)x? (.+)$");
    /** All lines come at once; a later indented line belongs to something else */
    private static final long BLOCK_NANOS = 2_000_000_000L;

    private boolean open;
    private long since;

    /** What was claimed and how much */
    record Reward(String name, int amount) {
    }

    /**
     * Takes every chat line in order.
     *
     * @param line the line without trimming: the list is indented, the first line at the left margin ends it
     * @return the claimed item, or null if the line names none
     */
    Reward read(String line, long nanos) {
        if (line == null) return null;
        String text = COLOUR.matcher(line).replaceAll("").trim();
        if (START.matcher(text).matches()) {
            open = true;
            since = nanos;
            return null;
        }
        if (!open || text.isEmpty()) return null;
        if (nanos - since > BLOCK_NANOS || !Character.isWhitespace(line.charAt(0))) {
            open = false;
            return null;
        }
        Matcher behind = AMOUNT_BEHIND.matcher(text);
        if (behind.matches()) return reward(behind.group(1), behind.group(2));
        Matcher before = AMOUNT_BEFORE.matcher(text);
        if (before.matches()) return reward(before.group(2), before.group(1));
        // A single piece stands there without an amount ("Agatha's Prize")
        return text.equals("REWARDS") ? null : new Reward(text, 1);
    }

    void clear() {
        open = false;
    }

    private static Reward reward(String name, String amount) {
        try {
            int n = Integer.parseInt(amount.replace(",", ""));
            return n > 0 ? new Reward(name.trim(), n) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
