package com.shokiteufel.shokimod.garden;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A visitor's offer in the Garden, read from the window that opens when you click them.
 *
 * Source of the idea: SkyHanni (LGPL-2.1, {@code VisitorApi}, {@code VisitorTooltipParser}, {@code GardenVisitorTooltip}, {@code UtilsPatterns}). The facts come from
 * there: the window has the visitor's sign in slot 13 (four lines, the last one "Offers Accepted: N"), the "Accept Offer" button in slot 29 and "Refuse Offer" in slot
 * 33; the description of the former contains "Items Required:" with the required items ("Enchanted Carrot x3"), after an empty line "Rewards:" with
 * "+20 Copper", "+15 Garden Experience" and possibly items, and "Click to give!" once you have everything. A line names an item with an amount either
 * after it ("Name x3") or before it ("8x Name"); a book is called "Turbo-Cacti I Book", its item "Turbo-Cacti I". The implementation is our own work: Java, the matching
 * runs against the text without colour codes, everything here is pure (no game state).
 */
public final class VisitorOffer {

    /** Slot with the visitor's sign */
    public static final int INFO_SLOT = 13;
    /** Slot with the "Accept Offer" button */
    public static final int ACCEPT_SLOT = 29;
    /** Slot with the "Refuse Offer" button */
    public static final int REFUSE_SLOT = 33;

    public static final String ACCEPT_NAME = "Accept Offer";
    public static final String REFUSE_NAME = "Refuse Offer";
    static final String ITEMS_HEADER = "Items Required:";
    static final String READY_LINE = "Click to give!";

    /** "Enchanted Carrot x3": the name, then " x" and the amount at the end */
    private static final Pattern AMOUNT_BEHIND = Pattern.compile("^(?<name>.+?) x(?<amount>[\\d,]+)$");
    /** "8x Enchanted Pork" or "+8 Name": the amount in front, possibly with k or m */
    private static final Pattern AMOUNT_BEFORE = Pattern.compile("^\\+?(?<amount>\\d[\\d.,]*[km]?)x? (?<name>.+)$");
    private static final Pattern BOOK = Pattern.compile("^(?<name>.* [IVX]+) Book$");
    /** The Garden currency: since 08.12. "Brass", before that "Copper" - both are read */
    private static final Pattern COPPER = Pattern.compile("^\\+?(?<amount>[\\d,]+) (?:Brass|Copper)(?: .*)?$");
    private static final Pattern GARDEN_EXP = Pattern.compile("^\\+?(?<amount>[\\d,]+) Garden Experience$");
    private static final Pattern OFFERS_ACCEPTED = Pattern.compile("^Offers Accepted: (?<amount>\\d+)$");

    /** An item with an amount: the name without colour codes and the number (one if not given) */
    public record ItemAmount(String name, int amount) {
    }

    /**
     * What the description of "Accept Offer" says.
     *
     * @param required     the required items in the order of the description
     * @param rewards      the items under "Rewards:" (without Copper and Garden Experience)
     * @param copper       the Copper reward, or -1 if the description names none
     * @param gardenExp    the Garden Experience, or -1
     * @param readyToGive  does it say "Click to give!" there - do you have everything with you?
     */
    public record Parsed(Map<String, Integer> required, List<ItemAmount> rewards, int copper, int gardenExp, boolean readyToGive) {

        public boolean hasCopper() {
            return copper >= 0;
        }
    }

    private VisitorOffer() {
    }

    /** A line without colour codes and margin, without the heart behind the rewards of a "charmed" visitor */
    static String clean(String raw) {
        if (raw == null) return "";
        return stripMarker(raw.replaceAll("§.", "").trim());
    }

    /**
     * Removes the character that Hypixel puts behind a reward: a heart ("Visitors' Gratitude ♥"). Up to 2.5.14 that meant only {@code ❤} (U+2764, SkyHanni's
     * character); Hypixel may just as well write {@code ♥} (U+2665) or a heart with a variation selector (U+FE0F), and then the name no longer matched any reward - it
     * stayed unrecognised and nothing was blocked. So now every character of the kind "symbol" at the end is dropped, along with whitespace and variation selectors before it.
     * Letters, digits and punctuation ("Click to give!", "Rewards:", "Dedication IV") stay.
     */
    static String stripMarker(String text) {
        if (text == null) return "";
        int end = text.length();
        while (end > 0) {
            int codePoint = text.codePointBefore(end);
            if (!isMarker(codePoint)) break;
            end -= Character.charCount(codePoint);
        }
        return text.substring(0, end).trim();
    }

    private static boolean isMarker(int codePoint) {
        // Whitespace (including the non-breaking space), variation selectors and the joiner that can accompany a heart
        if (Character.isWhitespace(codePoint) || codePoint == 0x00A0 || codePoint == 0x202F) return true;
        if (codePoint == 0xFE0E || codePoint == 0xFE0F || codePoint == 0x200D) return true;
        return Character.getType(codePoint) == Character.OTHER_SYMBOL;
    }

    private static long number(String text) {
        try {
            return Long.parseLong(text.replace(",", ""));
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    /** An amount such as "8", "1,000", "1.5k" or "2m" as a whole number; -1 if it cannot be read */
    static int amountOf(String text) {
        if (text == null || text.isEmpty()) return -1;
        double factor = 1.0;
        String digits = text;
        char last = text.charAt(text.length() - 1);
        if (last == 'k') {
            factor = 1_000.0;
            digits = text.substring(0, text.length() - 1);
        } else if (last == 'm') {
            factor = 1_000_000.0;
            digits = text.substring(0, text.length() - 1);
        }
        try {
            double value = Double.parseDouble(digits.replace(",", "")) * factor;
            if (value < 0 || value > Integer.MAX_VALUE) return -1;
            return (int) Math.round(value);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * A line with an item and its amount, or null for an empty line. If not given, the amount is one.
     * "Enchanted Carrot x3", "8x Enchanted Pork" and "Dedication IV" are all three lines of this kind.
     */
    public static ItemAmount parseItem(String line) {
        String text = clean(line);
        if (text.isEmpty()) return null;
        Matcher behind = AMOUNT_BEHIND.matcher(text);
        if (behind.matches()) {
            int amount = amountOf(behind.group("amount"));
            if (amount > 0) return new ItemAmount(bookName(behind.group("name").trim()), amount);
        }
        Matcher before = AMOUNT_BEFORE.matcher(text);
        if (before.matches()) {
            int amount = amountOf(before.group("amount"));
            if (amount > 0) return new ItemAmount(bookName(before.group("name").trim()), amount);
        }
        return new ItemAmount(bookName(text), 1);
    }

    /** "Turbo-Cacti I Book" is the item "Turbo-Cacti I" (the Bazaar writes it that way too) */
    private static String bookName(String name) {
        Matcher book = BOOK.matcher(name);
        return book.matches() ? book.group("name") : name;
    }

    /** Read the lines of the description of "Accept Offer". The lines are without colour codes and trimmed (empty ones stay empty) */
    public static Parsed parse(List<String> lore) {
        Map<String, Integer> required = new LinkedHashMap<>();
        List<ItemAmount> rewards = new ArrayList<>();
        int copper = -1;
        int gardenExp = -1;
        boolean ready = false;
        // 0: before the list, 1: in the list of required items, 2: under "Rewards:", 3: after it
        int section = 0;
        if (lore != null) {
            for (String raw : lore) {
                String line = clean(raw);
                if (line.equals(READY_LINE)) {
                    ready = true;
                    continue;
                }
                if (line.contains("Rewards")) {
                    section = 2;
                    continue;
                }
                if (line.equals(ITEMS_HEADER)) {
                    section = 1;
                    continue;
                }
                if (line.isEmpty()) {
                    // An empty line ends the list; after the rewards there is nothing that counts any more
                    if (section == 1) section = 0;
                    else if (section == 2) section = 3;
                    continue;
                }
                if (section == 1) {
                    ItemAmount item = parseItem(line);
                    if (item != null) required.put(item.name(), item.amount());
                } else if (section == 2) {
                    Matcher c = COPPER.matcher(line);
                    if (c.matches()) {
                        copper = (int) Math.max(0L, number(c.group("amount")));
                        continue;
                    }
                    Matcher g = GARDEN_EXP.matcher(line);
                    if (g.matches()) {
                        gardenExp = (int) Math.max(0L, number(g.group("amount")));
                        continue;
                    }
                    ItemAmount item = parseItem(line);
                    if (item != null) rewards.add(item);
                }
            }
        }
        return new Parsed(required, List.copyOf(rewards), copper, gardenExp, ready);
    }

    /** Is this a visitor's sign? Four lines, the last one "Offers Accepted: N" (SkyHanni: {@code isVisitorInfo}) */
    public static boolean isInfoLore(List<String> lore) {
        if (lore == null || lore.size() != 4) return false;
        return OFFERS_ACCEPTED.matcher(clean(lore.get(3))).matches();
    }

    /** How many offers you have already completed for this visitor, or -1 */
    public static int offersAccepted(List<String> lore) {
        if (!isInfoLore(lore)) return -1;
        Matcher m = OFFERS_ACCEPTED.matcher(clean(lore.get(3)));
        return m.matches() ? (int) number(m.group("amount")) : -1;
    }
}
