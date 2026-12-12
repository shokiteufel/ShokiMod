package com.shokiteufel.shokimod.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What can be earned on the Bazaar through buy order and sell offer.
 *
 * The trade consists of two orders of your own: a buy order waits until someone
 * sells to it, a sell offer waits until someone buys from it. Between them lies
 * the spread, and it is the entire earnings.
 *
 * <p>The calculation is against the top of the order book, not against the averages from
 * quick_status: for an order of your own, all that counts is whom you have to outbid or
 * undercut. Whoever wants to get in line adds or subtracts 0.1 coins
 * - exactly that is in the calculation here, because with cheap goods this tenth is
 * half the spread.
 *
 * <p>Hypixel deducts a tax from the sale before the coins arrive. It depends
 * on the community upgrades and the Bazaar Flipper perk and is therefore in the
 * settings.
 *
 * <p>The turnover numbers tell whether a spread can be collected at all. A product
 * that changes hands twice a day can have the finest spread - the
 * order is never filled. Hypixel only keeps the total of the last seven days, the
 * daily value is one seventh of it.
 */
public final class BazaarFlips {

    /** The amount by which your own order has to outbid or undercut */
    public static final double STEP = 0.1;

    private BazaarFlips() {
    }

    /**
     * A product with everything needed for the decision.
     *
     * @param buyOrder   what your own buy order costs (highest order plus 0.1)
     * @param sellOffer  what your own offer brings in (cheapest offer minus 0.1)
     * @param profit     what is left per item after tax
     * @param bought     items bought per day
     * @param sold       items sold per day
     */
    public record Row(String id, String name, double buyOrder, double sellOffer,
                      double profit, long bought, long sold) {

        /** The profit relative to the investment, in percent */
        public double margin() {
            return buyOrder <= 0 ? 0 : profit / buyOrder * 100.0;
        }

        /**
         * What a day would yield if you could turn over the whole product.
         *
         * An upper limit, not a prediction: the smaller of the two amounts is
         * traded, because you have to buy just as much as you sell. In reality you share
         * them with everyone else who places the same order.
         */
        public double perDay() {
            return profit * Math.min(bought, sold);
        }
    }

    /**
     * All products where something is left between buy order and sell offer.
     *
     * @param taxPercent  the tax on the sale, in percent
     * @param minPerDay   how often the product has to change hands per day at least
     */
    public static List<Row> rows(double taxPercent, long minPerDay) {
        List<Row> out = new ArrayList<>();
        for (String id : BazaarLive.ids()) {
            Row row = rowFor(id, taxPercent);
            if (row == null) continue;
            if (row.bought() < minPerDay || row.sold() < minPerDay) continue;
            out.add(row);
        }
        out.sort((a, b) -> Double.compare(b.profit(), a.profit()));
        return out;
    }

    /** A single product, or null if nothing can be earned with it */
    public static Row rowFor(String id, double taxPercent) {
        double angebot = BazaarLive.cheapestOfferExact(id);
        double auftrag = BazaarLive.highestBidExact(id);
        if (angebot <= 0 || auftrag <= 0) return null;

        double kauf = buyAt(auftrag);
        double verkauf = sellAt(angebot);
        double profit = profitOf(angebot, auftrag, taxPercent);
        if (profit <= 0) return null;

        long gekauft = Math.max(0L, BazaarLive.boughtPerDay(id));
        long verkauft = Math.max(0L, BazaarLive.soldPerDay(id));
        return new Row(id, nameOf(id), kauf, verkauf, profit, gekauft, verkauft);
    }

    /**
     * The name of a Bazaar product - always one, never null.
     *
     * Hypixel's item list by far does not contain everything the Bazaar trades:
     * enchantments are called ENCHANTMENT_FEAST_1 there and are not in the list
     * at all, and neither is Essence. A missing name crashed the screen while
     * drawing - with 2,197 products this is not a fringe case but the
     * normal case. readableName builds it from the ID and knows the special cases.
     */
    public static String nameOf(String id) {
        // shortName asks the list first and only otherwise builds the name from the ID.
        // The other way round went wrong: the Bazaar trades ten products with the old
        // Minecraft IDs, in which a number after a colon states the variant
        // - LOG:3 is a Jungle Log, INK_SACK:4 Lapis. This number cannot be
        // resolved without the list, and it said "Log:3"
        String name = ItemNames.shortName(id);
        if (name != null && !name.isBlank()) return name;
        return String.valueOf(id);
    }

    /**
     * The name under which Hypixel finds the product in the Bazaar.
     *
     * Not the same as in the display: there it says "Sunset 1", because that fits into one
     * line - but /bz searches by the name from the item list. If there is none,
     * the displayed one remains, and the search at least leads close to it.
     */
    public static String searchName(String id) {
        String roemisch = bookSearchName(id);
        if (roemisch != null) return roemisch;
        String name = ItemNames.displayName(id);
        return name == null || name.isBlank() ? nameOf(id) : name;
    }

    /** "I" to "X" - enchantment levels do not go any further */
    private static final String[] ROEMISCH =
            {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    /**
     * The search name of a book, or null if the ID is not one.
     *
     * "Chimera 5" is displayed, because that fits into one line and is readable.
     * But the Bazaar searches by the name as it appears in the game, and there the
     * level is a Roman numeral: "Chimera V". With the Arabic one /bz finds nothing, and
     * the screen opened empty.
     */
    static String bookSearchName(String id) {
        if (id == null || !id.startsWith("ENCHANTMENT_")) return null;
        int strich = id.lastIndexOf('_');
        if (strich <= 0 || strich + 1 >= id.length()) return null;
        int zahl;
        try {
            zahl = Integer.parseInt(id.substring(strich + 1));
        } catch (NumberFormatException e) {
            return null;   // an ID without a level at the end is not a book
        }
        if (zahl < 1 || zahl >= ROEMISCH.length) return null;

        String name = SkyBlockItems.readableName(id);
        // readableName appends the level as a number - that gets replaced
        int letzte = name.lastIndexOf(' ');
        String stamm = letzte > 0 ? name.substring(0, letzte) : name;
        return inGameSpelling(stamm) + " " + ROEMISCH[zahl];
    }

    /** Books whose in-game name has a punctuation mark that the ID does not know (ENCHANTMENT_ULTIMATE_BOBBIN_TIME_3 is "Bobbin' Time III") */
    private static final Map<String, String> PUNCTUATED_BOOKS = Map.of(
            "Bobbin Time", "Bobbin' Time",
            "Counter Strike", "Counter-Strike",
            "Triple Strike", "Triple-Strike");

    /**
     * The name of the book without level, as it appears in the Bazaar.
     *
     * <p>The Bazaar search looks at the name as it is: "Bobbin Time III" found nothing (user report Dec 11, picture: empty screen with the query "Bobbin Time III"),
     * because the book is called "Bobbin' Time". The punctuation mark cannot be read from the ID, it is listed here in a table. The Turbo books get their hyphen
     * ("Turbo-Wheat V", {@code BazaarIds} writes it that way too); the rest is in {@link #PUNCTUATED_BOOKS}.
     */
    static String inGameSpelling(String stem) {
        String fixed = PUNCTUATED_BOOKS.get(stem);
        if (fixed != null) return fixed;
        if (stem.startsWith("Turbo ")) return "Turbo-" + stem.substring("Turbo ".length());
        return stem;
    }

    /** What your own buy order has to cost to be ahead of the highest one */
    public static double buyAt(double hoechsterAuftrag) {
        return hoechsterAuftrag + STEP;
    }

    /** What your own offer has to cost to be ahead of the cheapest one */
    public static double sellAt(double guenstigstesAngebot) {
        return guenstigstesAngebot - STEP;
    }

    /**
     * What is left per item after tax, or 0 if nothing is left.
     *
     * If your own offer is below your own order, there is no spread: both
     * sides of the book are then directly adjacent, and whoever wants to get in between
     * has no room.
     */
    public static double profitOf(double guenstigstesAngebot, double hoechsterAuftrag, double taxPercent) {
        double kauf = buyAt(hoechsterAuftrag);
        double verkauf = sellAt(guenstigstesAngebot);
        if (verkauf <= kauf) return 0;
        double profit = verkauf * (1.0 - taxPercent / 100.0) - kauf;
        return Math.max(0, profit);
    }

    /** Prices on the Bazaar have two decimal places - none of it is cut off */
    public static String coins(double wert) {
        if (Math.abs(wert) >= 100_000) return ItemValue.format((long) Math.round(wert));
        String text = String.format(java.util.Locale.ROOT, "%.1f", wert);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }
}
