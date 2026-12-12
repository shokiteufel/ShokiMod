package com.shokiteufel.shokimod.garden;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleFunction;
import java.util.function.ToDoubleFunction;
import java.util.function.UnaryOperator;

/**
 * The text of the shopping list of the visitors ("Visitor Shopping List") and the rule for where it is shown.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code GardenVisitorShoppingList}, {@code ShoppingListConfig}). From there come the structure - a header line with the sum
 * of the prices, below it every item with amount and price, then the new visitors (without a known offer), then the remaining ones by name - and the rules: visitors who
 * have already been accepted or refused do not count; whoever was removed from the list (click on the name, struck through) does not count in the sum, but is still
 * shown. The list is shown in the Garden (only on the plot of the barn if "Only when Close" is on), in the Bazaar Alley in the Hub and, with "Farming Areas", on the Farming Islands
 * and on the farm in the Hub. The implementation is original work: Java, everything here is pure (prices and number format come in as functions); there are neither amounts in the sack
 * nor Super Craft nor the preview that SkyHanni has.
 */
public final class ShoppingListText {

    /** The area of the island "Garden" in the tab list */
    public static final String MAP_GARDEN = "Garden";
    public static final String MAP_HUB = "Hub";
    public static final String MAP_FARMING_ISLANDS = "The Farming Islands";
    /** The zone (from the sidebar) in the Bazaar Alley and on the farm in the Hub */
    public static final String ZONE_BAZAAR_ALLEY = "Bazaar Alley";
    public static final String ZONE_FARM = "Farm";

    static final String TITLE = "§7Visitor Shopping List:";

    /**
     * The finished lines (with color codes; an empty one is a blank line) and for each where a click goes.
     *
     * @param visitorAt for each line the name of the visitor whose name is there, otherwise null
     * @param itemAt    for each line the name of the item whose line it is, otherwise null
     */
    public record Built(List<String> lines, List<String> visitorAt, List<String> itemAt) {

        public boolean isEmpty() {
            return lines.isEmpty();
        }
    }

    private ShoppingListText() {
    }

    /** A number with thousands separators, like the amount in the list ("1,280") */
    static String amount(int value) {
        return String.format(Locale.US, "%,d", value);
    }

    /**
     * Build the list.
     *
     * @param book      the visitors
     * @param showPrice with prices (header line and per item)
     * @param unitPrice purchase price of an item by name, below zero: unknown (then no price is shown there)
     * @param format    writes a sum in short form ("12.3k")
     */
    public static Built build(VisitorBook book, boolean showPrice, ToDoubleFunction<String> unitPrice, DoubleFunction<String> format) {
        return build(book, showPrice, unitPrice, format, UnaryOperator.identity());
    }

    /**
     * Like {@link #build(VisitorBook, boolean, ToDoubleFunction, DoubleFunction)}, with a font style for the amounts.
     *
     * @param amountStyle shapes the number of an amount ("160") for the display, for example bold; it stands after the "x" and before the next color code, which
     *                    therefore also ends a "§l" in it. The prices are shaped by {@code format}. The caller only turns either into something special for the
     *                    display - the text of this class itself stays plain
     */
    public static Built build(VisitorBook book, boolean showPrice, ToDoubleFunction<String> unitPrice, DoubleFunction<String> format,
                              UnaryOperator<String> amountStyle) {
        List<String> lines = new ArrayList<>();
        List<String> visitorAt = new ArrayList<>();
        List<String> itemAt = new ArrayList<>();

        List<VisitorBook.Entry> fresh = new ArrayList<>();
        List<VisitorBook.Entry> known = new ArrayList<>();
        for (VisitorBook.Entry e : book.entries()) {
            if (!e.active()) continue;
            (e.known() ? known : fresh).add(e);
        }

        Map<String, Integer> totals = book.shoppingTotals();
        if (!totals.isEmpty()) {
            double sum = 0.0;
            List<String> itemLines = new ArrayList<>();
            List<String> itemNames = new ArrayList<>();
            for (Map.Entry<String, Integer> item : totals.entrySet()) {
                StringBuilder line = new StringBuilder(" §7- §f").append(item.getKey()).append(" §ex").append(amountStyle.apply(amount(item.getValue())));
                if (showPrice) {
                    double unit = unitPrice == null ? -1.0 : unitPrice.applyAsDouble(item.getKey());
                    if (unit > 0) {
                        double price = unit * item.getValue();
                        sum += price;
                        line.append(" §7(§6").append(format.apply(price)).append("§7)");
                    }
                }
                itemLines.add(line.toString());
                itemNames.add(item.getKey());
            }
            lines.add(showPrice && sum > 0 ? TITLE + " §7(§6" + format.apply(sum) + "§7)" : TITLE);
            visitorAt.add(null);
            itemAt.add(null);
            for (int i = 0; i < itemLines.size(); i++) {
                lines.add(itemLines.get(i));
                visitorAt.add(null);
                itemAt.add(itemNames.get(i));
            }
        }

        section(lines, visitorAt, itemAt, fresh, "New Visitor");
        section(lines, visitorAt, itemAt, known, "Visitor");
        return new Built(List.copyOf(lines), java.util.Collections.unmodifiableList(visitorAt), java.util.Collections.unmodifiableList(itemAt));
    }

    private static void section(List<String> lines, List<String> visitorAt, List<String> itemAt, List<VisitorBook.Entry> visitors, String header) {
        if (visitors.isEmpty()) return;
        if (!lines.isEmpty()) {
            lines.add("");
            visitorAt.add(null);
            itemAt.add(null);
        }
        lines.add("§e" + visitors.size() + " §7" + header + (visitors.size() == 1 ? "" : "s") + ":");
        visitorAt.add(null);
        itemAt.add(null);
        for (VisitorBook.Entry e : visitors) {
            lines.add(e.ignored() ? " §7- §7§m" + e.name() : " §7- §f" + e.name());
            visitorAt.add(e.name());
            itemAt.add(null);
        }
    }

    /**
     * Is the list shown at this location?
     *
     * @param map            the area from the tab list ("Garden", "Hub", "The Farming Islands")
     * @param zone           the zone from the sidebar ("Bazaar Alley", "Farm"), or null
     * @param onBarnPlot     is one standing on the plot of the barn (the middle one)?
     */
    public static boolean locationAllows(boolean inBazaarAlley, boolean inFarmingAreas, boolean onlyWhenClose, String map, String zone, boolean onBarnPlot) {
        if (MAP_HUB.equals(map)) {
            if (inBazaarAlley && ZONE_BAZAAR_ALLEY.equals(zone)) return true;
            if (inFarmingAreas && ZONE_FARM.equals(zone)) return true;
        }
        if (inFarmingAreas && MAP_FARMING_ISLANDS.equals(map)) return true;
        return isGarden(map) && (onBarnPlot || !onlyWhenClose);
    }

    /** Is the area the Garden? ("Garden" or "The Garden") */
    public static boolean isGarden(String map) {
        if (map == null) return false;
        String lower = map.toLowerCase(Locale.ROOT);
        return lower.equals("garden") || lower.equals("the garden");
    }

    /** Does the zone have to be read from the sidebar? Only in the Hub and only if one of the two Hub zones is selected */
    public static boolean needsZone(boolean inBazaarAlley, boolean inFarmingAreas, String map) {
        return MAP_HUB.equals(map) && (inBazaarAlley || inFarmingAreas);
    }
}
