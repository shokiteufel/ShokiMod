package com.shokiteufel.shokimod.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * NPC Shop Values: what is something that a merchant offers worth, in coins per unit of currency spent?
 *
 * A feature of its own (not part of the 26.3 migration, the 26.3 switch does not touch it). The idea of showing in SkyMart how many coins one Copper brings is known from
 * SkyHanni ({@code SkyMartCopperPrice}, {@code PesthunterProfit}, LGPL-2.1); the implementation is our own work: pure Java without game classes, the costs are read from the
 * description of the items (line "Cost" and the lines below it), the prices come from outside ({@link Prices}).
 *
 * <p>The calculation per item: (value of the item - value of the other costs) / amount of currency. Value = Bazaar or lowest BIN, never the NPC price: an item without a Bazaar
 * and auction price does not make it into the list. The same applies when a raw material in the costs has no price - then the profit could not be calculated.
 */
public final class ShopValue {

    /** The merchants' currencies for which there is a list */
    public enum Currency {
        // Since Dec 8 the Garden currency is called Brass (previously Copper); both are read. normal() turns "Brass" into "bras" (plural s from five letters on)
        COPPER("Brass", "§c", "bras", "brass", "copper"),
        PESTS("Pest", "§2", "pest"),
        GREEN_CANDY("Green Candy", "§a", "green candy"),
        PURPLE_CANDY("Purple Candy", "§5", "purple candy"),
        AGATHA_COUPON("Agatha's Coupon", "§e", "agathas coupon"),
        MIRIA_COUPON("Miria's Coupon", "§e", "mirias coupon"),
        // "Bits" has four letters and keeps its s (normal() only trims from five on): the plural is therefore a key of its own, the singular too
        BITS("Bit", "§b", "bits", "bit"),
        // Grand Bakery: you pay with Kernels (request from the user, Dec 6, screenshot of the window). normal() turns "Kernels" into "kernel"
        KERNEL("Kernel", "§6", "kernel"),
        // Junker Joel (Backwater Bayou) takes Junk: three types, one list each. Plus a fourth for items that cost several types together (request from the user, Dec 5)
        RUSTY_COIN("Rusty Coin", "§6", "rusty coin"),
        BUSTED_BELT_BUCKLE("Busted Belt Buckle", "§e", "busted belt buckle"),
        OLD_LEATHER_BOOT("Old Leather Boot", "§a", "old leather boot"),
        // Moby (Glowing Mushroom Cave) takes Glowing Mushrooms (request from the user, Dec 14, screenshot of the window). An Enchanted Glowing Mushroom in the costs
        // counts as the 160 mushrooms it is crafted from (see unitsOf), so that everything stands in one list
        GLOWING_MUSHROOM("Glowing Mushroom", "§a", "glowing mushroom"),
        /** Not a means of payment, but the list of Junker Joel's items that cost two or three types of Junk together: coins per piece of Junk, no matter which type */
        JUNK_COMBINED("Junk (combined)", "§7");

        private final String label;
        private final List<String> keys;
        private final String colour;

        Currency(String label, String colour, String... keys) {
            this.label = label;
            this.keys = List.of(keys);
            this.colour = colour;
        }

        /** The name in the heading ("Coins per Copper") */
        public String label() {
            return label;
        }

        /** The colour code in which the amount of this currency is written */
        public String colour() {
            return colour;
        }

        /** Is this the name of this currency as it appears in a cost line? With and without plural s, without apostrophe, regardless of upper or lower case */
        public boolean matches(String costName) {
            return keys.contains(normal(costName));
        }

        /** This many Glowing Mushrooms are in one Enchanted Glowing Mushroom */
        static final int MUSHROOMS_PER_ENCHANTED = 160;

        /**
         * How many units of this currency one piece of this cost line is: 1 for the currency itself, 0 for everything else. Only the Glowing Mushroom has a second
         * form, the enchanted one, which counts as {@link #MUSHROOMS_PER_ENCHANTED}.
         */
        public long unitsOf(String costName) {
            if (matches(costName)) return 1;
            if (this == GLOWING_MUSHROOM && "enchanted glowing mushroom".equals(normal(costName))) return MUSHROOMS_PER_ENCHANTED;
            return 0;
        }

        /** One of the three types of Junk from Junker Joel? */
        public boolean junk() {
            return this == RUSTY_COIN || this == BUSTED_BELT_BUCKLE || this == OLD_LEATHER_BOOT;
        }

        /** The list of items that cost several types of Junk together? It has no name of its own in the cost lines: {@link #matches} never hits */
        public boolean combined() {
            return this == JUNK_COMBINED;
        }
    }

    /** A merchant: what their window is called (without page number) and which lists they get */
    public record Shop(String name, List<Currency> currencies) {
    }

    /** One line of the costs: name and amount */
    public record Cost(String name, long amount) {
    }

    /** An item in the window: name, amount, identifiers for looking up the price, the costs from the description and the slot in the window (-1: unknown) */
    public record Offer(String name, String nameColour, int amount, List<String> priceIds, List<Cost> costs, int slot) {

        /** Without slot */
        public Offer(String name, String nameColour, int amount, List<String> priceIds, List<Cost> costs) {
            this(name, nameColour, amount, priceIds, costs, -1);
        }
    }

    /** One row of the list; {@code slot} is the slot of the item in the window (-1: unknown) - via it the item lights up when you hover over the row */
    public record Row(String name, String nameColour, int amount, long cost, double ratio, int slot) {

        /** Without slot */
        public Row(String name, String nameColour, int amount, long cost, double ratio) {
            this(name, nameColour, amount, cost, ratio, -1);
        }

        /** The full value of the item after deducting the raw materials: coins per currency times the costs - without raw materials the sale value of the item */
        public double total() {
            return ratio * cost;
        }
    }

    /** One list per currency */
    public record Section(Currency currency, List<Row> rows) {
    }

    /** Where the prices come from. A number up to zero means: unknown */
    public interface Prices {

        /** The value of an item, from the identifiers (Bazaar, otherwise lowest BIN) */
        double valueOfItem(List<String> candidates);

        /** Per item as the average when selling {@code amount} items; without a calculation of its own the same as for one */
        default double valueOfStack(List<String> candidates, long amount) {
            return valueOfItem(candidates);
        }

        /** The value of a raw material from a cost line, by its name */
        double valueOfName(String name);
    }

    private static final Pattern PAGE = Pattern.compile("^\\(\\d+/\\d+\\)\\s*");
    private static final Pattern COST_HEADER = Pattern.compile("^Costs?(?: to unlock)?:?(?:\\s+(.+))?$");
    private static final Pattern AMOUNT_FIRST = Pattern.compile("^([\\d,]+)x?\\s+(.+)$");
    private static final Pattern AMOUNT_LAST = Pattern.compile("^(.+?)\\s+x([\\d,]+)$");
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");

    private ShopValue() {
    }

    // ------------------------------------------------------------------ Window

    /** The title without colour codes and without the page number in front: "(1/2) SkyMart Farming Essentials" becomes "SkyMart Farming Essentials" */
    static String stripPage(String title) {
        if (title == null) return "";
        String clean = COLOUR_CODE.matcher(title).replaceAll("").trim();
        return PAGE.matcher(clean).replaceFirst("").trim();
    }

    /** The merchant for a window title, or null if it is none of those with a list */
    public static Shop shopOf(String title) {
        String name = stripPage(title).replace('’', '\'');
        if (name.startsWith("SkyMart")) return new Shop("SkyMart", List.of(Currency.COPPER));
        // The Bits Shop (Elizabeth): the first page is called "Community Shop", the subpages "Bits Shop - Sacks", "Bits Shop - Stacking Enchants" and so on
        if (name.startsWith("Bits Shop")) return new Shop("Bits Shop", List.of(Currency.BITS));
        return switch (name) {
            case "Community Shop" -> new Shop("Bits Shop", List.of(Currency.BITS));
            case "Pesthunter's Wares" -> new Shop(name, List.of(Currency.PESTS));
            case "Fear Mongerer" -> new Shop(name, List.of(Currency.GREEN_CANDY, Currency.PURPLE_CANDY));
            case "Agatha's Shop" -> new Shop(name, List.of(Currency.AGATHA_COUPON));
            case "Miria's Shop" -> new Shop(name, List.of(Currency.MIRIA_COUPON));
            // Junker Joel: one list per type of Junk, plus the items with a composite price (window title according to the user's screenshot, Dec 5)
            case "Junker Joel" -> new Shop(name, List.of(Currency.RUSTY_COIN, Currency.BUSTED_BELT_BUCKLE, Currency.OLD_LEATHER_BOOT, Currency.JUNK_COMBINED));
            // Grand Bakery: one list, coins per Kernel (window title according to the user's screenshot, Dec 6)
            case "Grand Bakery" -> new Shop(name, List.of(Currency.KERNEL));
            // Moby: one list, coins per Glowing Mushroom (window title according to the user's screenshot, Dec 14)
            case "Moby" -> new Shop(name, List.of(Currency.GLOWING_MUSHROOM));
            default -> null;
        };
    }

    // ------------------------------------------------------------------ Costs

    /** Lowercase, without apostrophe, without plural s ("Agatha's Coupons" becomes "agathas coupon") */
    static String normal(String name) {
        if (name == null) return "";
        String s = COLOUR_CODE.matcher(name).replaceAll("").replace("'", "").replace("’", "").trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        return s.length() > 4 && s.endsWith("s") ? s.substring(0, s.length() - 1) : s;
    }

    private static long number(String text) {
        try {
            return Long.parseLong(text.replace(",", ""));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** One cost line: "250 Copper", "10x Green Candy", "Enchanted Fig Log x24" or just a name (amount 1); null if there is nothing to read */
    static Cost readCostLine(String line) {
        if (line == null) return null;
        String text = COLOUR_CODE.matcher(line).replaceAll("").trim();
        if (text.isEmpty()) return null;
        Matcher first = AMOUNT_FIRST.matcher(text);
        if (first.matches()) {
            long amount = number(first.group(1));
            return amount > 0 ? new Cost(first.group(2).trim(), amount) : null;
        }
        Matcher last = AMOUNT_LAST.matcher(text);
        if (last.matches()) {
            long amount = number(last.group(2));
            return amount > 0 ? new Cost(last.group(1).trim(), amount) : null;
        }
        return new Cost(text, 1);
    }

    /**
     * The costs from the description (lines without colour codes): they stand after the last line "Cost", one per line, up to the blank line or until a "Click ..." comes;
     * also "Cost: 250 Copper" in one line. Empty if there is no cost line.
     */
    public static List<Cost> readCosts(List<String> lore) {
        if (lore == null || lore.isEmpty()) return List.of();
        int header = -1;
        for (int i = lore.size() - 1; i >= 0; i--) {
            String line = lore.get(i);
            if (line != null && COST_HEADER.matcher(line.trim()).matches()) {
                header = i;
                break;
            }
        }
        if (header < 0) return List.of();

        List<Cost> out = new ArrayList<>(3);
        Matcher inline = COST_HEADER.matcher(lore.get(header).trim());
        if (inline.matches() && inline.group(1) != null) {
            Cost cost = readCostLine(inline.group(1));
            return cost == null ? List.of() : List.of(cost);
        }
        for (int i = header + 1; i < lore.size(); i++) {
            String line = lore.get(i) == null ? "" : lore.get(i).trim();
            if (line.isEmpty() || line.startsWith("Click") || line.startsWith("Right Click") || line.startsWith("Left Click")) break;
            Cost cost = readCostLine(line);
            if (cost != null) out.add(cost);
        }
        return out;
    }

    // ------------------------------------------------------------------ Calculation

    private static boolean isCoins(String name) {
        String n = normal(name);
        return n.equals("coin") || n.equals("skyblock coin");
    }

    private static boolean isAnyCurrency(String name) {
        for (Currency c : Currency.values()) {
            if (c.matches(name)) return true;
        }
        return false;
    }

    /**
     * The list for one currency: all items that cost this currency and have a price, by coins per currency, the best first, at most {@code limit}.
     *
     * @param subtractMaterials whether the other costs (raw materials, coins) are deducted from the value; a raw material without a price or another currency then drops the item
     */
    public static List<Row> rank(Currency currency, List<Offer> offers, Prices prices, boolean subtractMaterials, int limit) {
        List<Row> rows = new ArrayList<>();
        if (currency == null || offers == null || prices == null || limit <= 0) return rows;
        for (Offer offer : offers) {
            Row row = rowOf(currency, offer, prices, subtractMaterials);
            if (row != null) rows.add(row);
        }
        rows.sort(Comparator.comparingDouble(Row::ratio).reversed().thenComparing(Row::name));
        return rows.size() > limit ? new ArrayList<>(rows.subList(0, limit)) : rows;
    }

    private static boolean isJunkName(String name) {
        for (Currency c : Currency.values()) {
            if (c.junk() && c.matches(name)) return true;
        }
        return false;
    }

    private static Row rowOf(Currency currency, Offer offer, Prices prices, boolean subtractMaterials) {
        long spent = 0;
        for (Cost cost : offer.costs()) {
            spent += cost.amount() * currency.unitsOf(cost.name());
        }
        // Junk (Junker Joel): if an item costs two or three types together, it appears only in the combined list (coins per piece of Junk, no matter which type) and not in the
        // individual ones - not even when the other costs are not deducted: the other type would otherwise be missing unnoticed
        if (currency.junk() || currency.combined()) {
            int kinds = 0;
            long total = 0;
            long otherKinds = 0;
            for (Currency junk : Currency.values()) {
                if (!junk.junk()) continue;
                long sum = 0;
                for (Cost cost : offer.costs()) {
                    if (junk.matches(cost.name())) sum += cost.amount();
                }
                if (sum <= 0) continue;
                kinds++;
                total += sum;
                if (junk != currency) otherKinds += sum;
            }
            if (currency.combined()) {
                if (kinds < 2) return null;
                spent = total;
            } else if (otherKinds > 0) {
                return null;
            }
        }
        if (spent <= 0) return null;

        double unit = prices.valueOfItem(offer.priceIds());
        if (unit <= 0) return null;
        double value = unit * Math.max(1, offer.amount());

        if (subtractMaterials) {
            for (Cost cost : offer.costs()) {
                if (currency.unitsOf(cost.name()) > 0) continue;
                // In the combined list all types of Junk are the currency, not raw materials
                if (currency.combined() && isJunkName(cost.name())) continue;
                if (isCoins(cost.name())) {
                    value -= cost.amount();
                    continue;
                }
                // Another currency has no price in coins: the item could not be calculated
                if (isAnyCurrency(cost.name())) return null;
                double material = prices.valueOfName(cost.name());
                if (material <= 0) return null;
                value -= material * cost.amount();
            }
        }
        double ratio = value / spent;
        if (ratio <= 0) return null;
        return new Row(offer.name(), offer.nameColour(), Math.max(1, offer.amount()), spent, ratio, offer.slot());
    }

    // ------------------------------------------------------------------ Display

    /** The heading of a list: "Coins per Copper:" */
    public static String heading(Currency currency) {
        return "§eCoins per " + currency.label() + "§f:";
    }

    /**
     * One row of the list: rank, name (with amount from 2 on), the costs in parentheses, then the full value of the item and in parentheses what one unit of the currency brings
     * ("1. Torrhus Ring (30): 1.6m (53k)") - with {@code bold} the full value in bold. Sorted by the value per unit.
     */
    public static String line(Currency currency, Row row, int rank, boolean bold) {
        String amount = row.amount() > 1 ? " §8x" + row.amount() : "";
        return "§7" + rank + ". " + row.nameColour() + row.name() + amount
                + " §7(" + currency.colour() + String.format(Locale.US, "%,d", row.cost()) + "§7)§f: §6" + (bold ? "§l" : "") + ItemValue.format(row.total())
                + " §7(§6" + ItemValue.format(row.ratio()) + "§7)";
    }

    /** The note when there was nothing to calculate for a currency */
    public static final String NOTHING = "§7Nothing with a price on this page";
}
