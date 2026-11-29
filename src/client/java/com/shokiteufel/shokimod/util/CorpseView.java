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
 * Was das Fenster des Corpse trackers (/shoki corpsetracker) in einem seiner vier Reiter zeigt - ohne Minecraft-Klassen, damit es sich ohne Spiel pruefen laesst.
 *
 * <p>Wunsch des Users (29.11.): "bei /shoki corpsetracker soll sich ein extra Fenster oeffnen mit dem Loot mit 4 Tabs: All - Vanguard - Lapis - Tungsten / Umber". Die Reiter sind
 * {@link Tab}: Der erste zeigt die Summen des Trackers, die anderen den Stand je Sorte ({@link CorpseTrackerCategory#byType}); "Tungsten / Umber" fasst beide Sorten zu einem Reiter
 * zusammen. Die Zeilen sind die Waren, die wertvollste zuerst, mit den Texten, die das Fenster zeichnet - gebaut hier, nicht im Fenster.
 *
 * <p>Der Stand je Sorte wird erst gezaehlt, seit es die Reiter gibt. Leichen davor stehen nur in den Summen; {@link View#older()} sagt, wie viele das sind, damit ein Reiter mit
 * weniger Leichen als "All" nicht wie ein Fehler aussieht.
 */
public final class CorpseView {

    private CorpseView() {
    }

    /** Die vier Reiter. Ohne Sorten ({@code types} leer) zeigt der Reiter alles */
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

        /** Die Sorten dieses Reiters; leer beim Reiter, der alles zeigt */
        public List<String> types() {
            return types;
        }

        public boolean showsAll() {
            return types.isEmpty();
        }
    }

    /** Eine Ware: Name, Menge, Wert - dazu die Texte, die das Fenster zeichnet ({@code valueText} leer bei Powder und Kristallen, die nie einen Preis haben) */
    public record Line(String name, long amount, double value, String amountText, String valueText, boolean noPrice) {
    }

    /**
     * Ein Reiter, fertig gerechnet.
     *
     * @param older Leichen, die nur in den Summen stehen (gezaehlt vor den Reitern); immer 0 im Reiter "All"
     */
    public record View(Tab tab, int corpses, int keysUsed, int keysSaved, double keysCost, double itemsValue, double profit, int unpriced, int older, List<Line> lines) {
    }

    // ------------------------------------------------------------------ Rechnen

    /** Wie viele Leichen ein Reiter zaehlt - fuer die Zahl im Knopf */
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

    /** Wie viele Leichen der Stand je Sorte kennt (alle Sorten zusammen) */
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

    // ------------------------------------------------------------------ Texte

    /** Erste Zeile unter den Reitern (mit Farbcodes): Leichen, verbrauchte Schluessel mit ihren Kosten, gerettete Schluessel */
    public static String headline(View v) {
        StringBuilder out = new StringBuilder();
        out.append("§f").append(v.corpses()).append(v.corpses() == 1 ? " §7corpse" : " §7corpses");
        out.append("  ·  §f").append(v.keysUsed()).append(v.keysUsed() == 1 ? " §7key used" : " §7keys used");
        if (v.keysCost() > 0) out.append(" (§c-").append(CorpseLedger.format(v.keysCost())).append("§7)");
        if (v.keysSaved() > 0) out.append("  ·  §a").append(v.keysSaved()).append(" §7saved by Resourceful");
        return out.toString();
    }

    /** Zweite Zeile (mit Farbcodes): der Wert der Beute und der Gesamtgewinn, der Schluessel schon abgezogen */
    public static String totals(View v) {
        return "§7Loot §6" + CorpseLedger.format(v.itemsValue()) + "§7  ·  total " + CorpseLedger.colourOf(v.profit()) + CorpseLedger.signed(v.profit()) + " §7coins";
    }

    /** Hinweise unter den Summen (mit Farbcodes); leer, wenn es keinen gibt */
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
