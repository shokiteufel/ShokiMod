package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.data.ModConfig.CorpseItem;
import com.shokiteufel.shokimod.data.ModConfig.CorpseTrackerCategory;
import com.shokiteufel.shokimod.data.ModConfig.CorpseTypeStand;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the screen of the Corpse tracker (/shoki corpsetracker) shows in one of its four tabs - without Minecraft classes, so that it can be tested without the game.
 *
 * <p>User request (29.11.): "at /shoki corpsetracker an extra screen should open with the loot with 4 tabs: All - Vanguard - Lapis - Tungsten / Umber". The tabs are
 * {@link Tab}: the first shows the totals of the tracker, the others the state per type ({@link CorpseTrackerCategory#byType}); "Tungsten / Umber" combines both types into one tab.
 * The lines are the products, the most valuable first, with the texts that the screen draws - built here, not in the screen.
 *
 * <p>The state per type has only been counted since the tabs exist. Corpses from before are only in the totals; {@link View#older()} says how many those are, so that a tab with
 * fewer corpses than "All" does not look like a bug.
 */
public final class CorpseView {

    private CorpseView() {
    }

    /** The four tabs. Without types ({@code types} empty) the tab shows everything */
    public enum Tab {
        ALL("All"),
        VANGUARD("Vanguard", "VANGUARD"),
        LAPIS("Lapis", "LAPIS"),
        TUNGSTEN_UMBER("Tungsten / Umber", "TUNGSTEN", "UMBER");

        public final String label;
        private final List<String> types;

        Tab(String label, String... types) {
            this.label = label;
            this.types = List.of(types);
        }

        /** The types of this tab; empty for the tab that shows everything */
        public List<String> types() {
            return types;
        }

        public boolean showsAll() {
            return types.isEmpty();
        }
    }

    /** A product: name, amount, value - plus the texts that the screen draws ({@code valueText} empty for Powder and crystals, which never have a price) */
    public record Line(String name, long amount, double value, String amountText, String valueText, boolean noPrice) {
    }

    /**
     * A tab, fully calculated.
     *
     * @param older corpses that are only in the totals (counted before the tabs); always 0 in the "All" tab
     */
    public record View(Tab tab, int corpses, int keysUsed, int keysSaved, double keysCost, double itemsValue, double profit, int unpriced, int older, List<Line> lines) {
    }

    // ------------------------------------------------------------------ Calculating

    /** How many corpses a tab counts - for the number in the button */
    public static int corpseCount(CorpseTrackerCategory c, Tab tab) {
        c.repair();
        if (tab.showsAll()) return CorpseLedger.totalCorpses(c);
        int n = 0;
        for (String type : tab.types()) {
            CorpseTypeStand stand = c.byType.get(type);
            if (stand != null) n += stand.corpses;
        }
        return n;
    }

    public static View build(CorpseTrackerCategory c, Tab tab) {
        c.repair();
        Map<String, CorpseItem> items;
        int corpses;
        int keysUsed;
        int keysSaved;
        int unpriced;
        double keysCost;
        double itemsValue;
        int older = 0;

        if (tab.showsAll()) {
            items = c.items;
            corpses = CorpseLedger.totalCorpses(c);
            keysUsed = CorpseLedger.totalKeys(c);
            keysSaved = c.keysSaved;
            unpriced = c.unpriced;
            keysCost = c.keysCost;
            itemsValue = c.itemsValue;
        } else {
            items = new LinkedHashMap<>();
            corpses = 0;
            keysUsed = 0;
            keysSaved = 0;
            unpriced = 0;
            keysCost = 0.0;
            itemsValue = 0.0;
            for (String type : tab.types()) {
                CorpseTypeStand stand = c.byType.get(type);
                if (stand == null) continue;
                corpses += stand.corpses;
                keysUsed += stand.keysUsed;
                keysSaved += stand.keysSaved;
                unpriced += stand.unpriced;
                keysCost += stand.keysCost;
                itemsValue += stand.itemsValue;
                for (CorpseItem item : stand.items.values()) {
                    CorpseItem sum = items.computeIfAbsent(item.name, k -> new CorpseItem());
                    sum.name = item.name;
                    if (item.id != null && !item.id.isBlank()) sum.id = item.id;
                    sum.amount += item.amount;
                    sum.value += item.value;
                }
            }
            older = Math.max(0, CorpseLedger.totalCorpses(c) - typedCorpses(c));
        }

        List<CorpseItem> sorted = new ArrayList<>(items.values());
        sorted.sort(Comparator.comparingDouble((CorpseItem i) -> i.value).reversed().thenComparing(i -> i.name));
        List<Line> lines = new ArrayList<>(sorted.size());
        for (CorpseItem item : sorted) lines.add(line(item));
        return new View(tab, corpses, keysUsed, keysSaved, keysCost, itemsValue, itemsValue - keysCost, unpriced, older, List.copyOf(lines));
    }

    /** How many corpses the state per type knows (all types together) */
    private static int typedCorpses(CorpseTrackerCategory c) {
        int n = 0;
        for (CorpseTypeStand stand : c.byType.values()) n += stand.corpses;
        return n;
    }

    private static Line line(CorpseItem item) {
        boolean priceless = CorpseLedger.priceless(item.name);
        boolean noPrice = item.value <= 0 && !priceless;
        String value = item.value > 0 ? CorpseLedger.format(item.value) : noPrice ? "no price" : "";
        return new Line(item.name, item.amount, item.value, "x" + String.format(Locale.ROOT, "%,d", item.amount), value, noPrice);
    }

    // ------------------------------------------------------------------ Texts

    /** First line below the tabs (with color codes): corpses, consumed keys with their costs, saved keys */
    public static String headline(View v) {
        StringBuilder out = new StringBuilder();
        out.append("§f").append(v.corpses()).append(v.corpses() == 1 ? " §7corpse" : " §7corpses");
        out.append("  ·  §f").append(v.keysUsed()).append(v.keysUsed() == 1 ? " §7key used" : " §7keys used");
        if (v.keysCost() > 0) out.append(" (§c-").append(CorpseLedger.format(v.keysCost())).append("§7)");
        if (v.keysSaved() > 0) out.append("  ·  §a").append(v.keysSaved()).append(" §7saved by Resourceful");
        return out.toString();
    }

    /** Second line (with color codes): the value of the loot and the total profit, the key already subtracted */
    public static String totals(View v) {
        return "§7Loot §6" + CorpseLedger.format(v.itemsValue()) + "§7  ·  total " + CorpseLedger.colourOf(v.profit()) + CorpseLedger.signed(v.profit()) + " §7coins";
    }

    /** Notes below the totals (with color codes); empty if there are none */
    public static List<String> notes(View v) {
        List<String> out = new ArrayList<>();
        if (v.older() > 0) {
            out.add("§8" + v.older() + (v.older() == 1 ? " corpse" : " corpses") + " from before the tabs existed " + (v.older() == 1 ? "is" : "are") + " only counted in All");
        }
        if (v.unpriced() > 0) {
            out.add("§c" + v.unpriced() + (v.unpriced() == 1 ? " item" : " items") + " had no price and count as 0");
        }
        return out;
    }
}
