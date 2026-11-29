package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.data.ModConfig.CorpseItem;
import com.shokiteufel.shokimod.data.ModConfig.CorpseRecent;
import com.shokiteufel.shokimod.data.ModConfig.CorpseTrackerCategory;
import com.shokiteufel.shokimod.data.ModConfig.CorpseTypeStand;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Das Rechenwerk des Corpse trackers (Mining > Corpse tracker) - ohne Minecraft-Klassen, damit es sich ohne Spiel pruefen laesst.
 *
 * Die Idee ist Skyblockers Corpse-Profit-Tracker (LGPL-3.0, {@code dwarven/profittrackers/corpse}, am 28.11.2026 gelesen): Eine Leiche ist die Beute, die ihre
 * Chatzeilen nennen, abzueglich des Schluessels, den sie gekostet hat; die Meldung danach nennt den Gewinn, der Tracker die Summe aller Leichen. Die Umsetzung ist
 * eigene Arbeit: Gespeichert wird der Stand ({@link CorpseTrackerCategory}), nicht jede Leiche einzeln, die Preise gelten beim Fund, und der Schluessel ist schon in der
 * Zahl, die der User sieht ("von der Menge soll der Key-Preis schon abgezogen sein").
 *
 * <p>Waren ohne Preis (Powder, Kristalle) zaehlen null und sind keine Luecke; jede andere Ware ohne Preis zaehlt null UND wird gezaehlt ({@code unpriced}), damit die
 * Meldung sagt, dass die Zahl zu niedrig sein kann. Ein Schluessel ohne bekannten Preis steht ebenso in der Meldung.
 */
public final class CorpseLedger {

    private CorpseLedger() {
    }

    /** Eine Ware aus einer Leiche. {@code id} und {@code unit} sind leer beziehungsweise 0, wenn sie keinen Preis hat */
    public record Reward(String name, String id, int amount, double unit) {

        /** Was alle Stuecke wert sind; ohne Preis null */
        public double value() {
            return unit > 0 ? unit * amount : 0.0;
        }

        /** Hat die Ware nie einen Preis (Powder, Kristalle)? */
        public boolean priceless() {
            return CorpseLedger.priceless(name);
        }

        /** Eine Ware, die einen Preis haben sollte und keinen hat */
        public boolean unpriced() {
            return unit <= 0 && !priceless();
        }
    }

    /**
     * Eine geoeffnete Leiche.
     *
     * @param type     LAPIS, UMBER, TUNGSTEN oder VANGUARD
     * @param keyId    der Schluessel, den die Sorte braucht, oder null (Lapis braucht keinen)
     * @param keyPrice was der Schluessel jetzt kostet; 0, wenn der Preis nicht bekannt ist
     * @param keySaved ob der Resourceful-Perk den Schluessel gerettet hat: Er kostet dann nichts
     */
    public record Corpse(String type, long at, List<Reward> rewards, String keyId, double keyPrice, boolean keySaved) {

        public double itemsValue() {
            double sum = 0.0;
            for (Reward r : rewards) sum += r.value();
            return sum;
        }

        /** Hat die Leiche einen Schluessel verbraucht? */
        public boolean usedKey() {
            return keyId != null && !keySaved;
        }

        /** Was der Schluessel gekostet hat: null bei Lapis und bei einem geretteten */
        public double keyCost() {
            return usedKey() ? keyPrice : 0.0;
        }

        /** Ist der Preis des verbrauchten Schluessels unbekannt? Dann ist der Gewinn zu hoch */
        public boolean keyUnknown() {
            return usedKey() && keyPrice <= 0;
        }

        /** Gewinn oder Verlust: die Beute minus der Schluessel */
        public double profit() {
            return itemsValue() - keyCost();
        }

        public int unpriced() {
            int n = 0;
            for (Reward r : rewards) if (r.unpriced()) n++;
            return n;
        }
    }

    /** Hat die Ware nie einen Preis? "Glacite Powder" ist eine Waehrung, "Opal Crystal" ein Kristall - beide stehen in keiner Preisliste */
    static boolean priceless(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(" powder") || lower.endsWith(" crystal");
    }

    // ------------------------------------------------------------------ Zaehlen

    /** Eine Leiche in den Stand aufnehmen */
    public static void add(CorpseTrackerCategory c, Corpse corpse) {
        c.repair();
        if (c.since == 0L) c.since = corpse.at();
        c.corpses.merge(corpse.type(), 1, Integer::sum);
        if (corpse.usedKey()) {
            c.keysUsed.merge(corpse.keyId(), 1, Integer::sum);
            c.keysCost += corpse.keyPrice();
        } else if (corpse.keyId() != null) {
            c.keysSaved++;
        }
        for (Reward r : corpse.rewards()) {
            CorpseItem item = c.items.computeIfAbsent(r.name(), k -> new CorpseItem());
            item.name = r.name();
            if (r.id() != null && !r.id().isBlank()) item.id = r.id();
            item.amount += r.amount();
            item.value += r.value();
        }
        c.itemsValue += corpse.itemsValue();
        c.unpriced += corpse.unpriced();
        addToType(c, corpse);
        CorpseRecent recent = new CorpseRecent();
        recent.type = corpse.type();
        recent.at = corpse.at();
        recent.profit = corpse.profit();
        c.recent.add(0, recent);
        while (c.recent.size() > CorpseTrackerCategory.MAX_RECENT) c.recent.remove(c.recent.size() - 1);
    }

    /** Dieselbe Leiche in den Stand ihrer Sorte (fuer die Reiter des Fensters): dieselben Zahlen wie in den Summen */
    private static void addToType(CorpseTrackerCategory c, Corpse corpse) {
        CorpseTypeStand stand = c.byType.computeIfAbsent(corpse.type(), k -> new CorpseTypeStand());
        stand.corpses++;
        if (corpse.usedKey()) {
            stand.keysUsed++;
            stand.keysCost += corpse.keyPrice();
        } else if (corpse.keyId() != null) {
            stand.keysSaved++;
        }
        for (Reward r : corpse.rewards()) {
            CorpseItem item = stand.items.computeIfAbsent(r.name(), k -> new CorpseItem());
            item.name = r.name();
            if (r.id() != null && !r.id().isBlank()) item.id = r.id();
            item.amount += r.amount();
            item.value += r.value();
        }
        stand.itemsValue += corpse.itemsValue();
        stand.unpriced += corpse.unpriced();
    }

    /**
     * Der Schluessel war doch gerettet ("LUCKY! Your Resourceful perk saved your key ..." kam nach der Beute): Er wird aus dem Stand genommen. Gibt zurueck, ob die Leiche
     * im Stand lag und dabei einen Schluessel verbraucht hatte.
     */
    public static boolean refundKey(CorpseTrackerCategory c, Corpse corpse) {
        c.repair();
        if (!corpse.usedKey()) return false;
        Integer used = c.keysUsed.get(corpse.keyId());
        if (used == null || used <= 0) return false;
        if (used == 1) c.keysUsed.remove(corpse.keyId());
        else c.keysUsed.put(corpse.keyId(), used - 1);
        c.keysCost = Math.max(0.0, c.keysCost - corpse.keyPrice());
        c.keysSaved++;
        CorpseTypeStand stand = c.byType.get(corpse.type());
        if (stand != null && stand.keysUsed > 0) {
            stand.keysUsed--;
            stand.keysCost = Math.max(0.0, stand.keysCost - corpse.keyPrice());
            stand.keysSaved++;
        }
        for (CorpseRecent r : c.recent) {
            if (r.at == corpse.at() && r.type.equals(corpse.type())) {
                r.profit += corpse.keyPrice();
                break;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ Summen

    public static int totalCorpses(CorpseTrackerCategory c) {
        int n = 0;
        for (int v : c.corpses.values()) n += v;
        return n;
    }

    public static int totalKeys(CorpseTrackerCategory c) {
        int n = 0;
        for (int v : c.keysUsed.values()) n += v;
        return n;
    }

    /** Gewinn oder Verlust aller Leichen: der Wert der Waren minus das, was die Schluessel gekostet haben */
    public static double totalProfit(CorpseTrackerCategory c) {
        return c.itemsValue - c.keysCost;
    }

    // ------------------------------------------------------------------ Zeilen

    /** "Umber" aus "UMBER" */
    public static String typeLabel(String type) {
        if (type == null || type.isEmpty()) return "?";
        return type.substring(0, 1).toUpperCase(Locale.ROOT) + type.substring(1).toLowerCase(Locale.ROOT);
    }

    /** "Umber Key" aus "UMBER_KEY" */
    public static String keyLabel(String keyId) {
        if (keyId == null || keyId.isEmpty()) return "?";
        StringBuilder out = new StringBuilder();
        for (String part : keyId.split("_")) {
            if (part.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(part.substring(0, 1).toUpperCase(Locale.ROOT)).append(part.substring(1).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }

    /** Coins kurz geschrieben: 1,2m, 350k, 40 - ohne Vorzeichen bei positiven */
    static String format(double coins) {
        double abs = Math.abs(coins);
        String text;
        if (abs >= 1_000_000_000d) text = trim(abs / 1_000_000_000d) + "b";
        else if (abs >= 1_000_000d) text = trim(abs / 1_000_000d) + "m";
        else if (abs >= 1_000d) text = trim(abs / 1_000d) + "k";
        else text = trim(abs);
        return coins < 0 ? "-" + text : text;
    }

    /** Mit Vorzeichen: "+1.2m" und "-3.4m" */
    static String signed(double coins) {
        return (coins >= 0 ? "+" : "") + format(coins);
    }

    private static String trim(double value) {
        String text = String.format(Locale.ROOT, "%.1f", value);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }

    static String colourOf(double coins) {
        return coins >= 0 ? "§a" : "§c";
    }

    /** Die Meldung nach einer Leiche: eine Zeile, der Schluessel ist schon abgezogen */
    public static String message(Corpse corpse) {
        StringBuilder out = new StringBuilder();
        out.append("§b").append(typeLabel(corpse.type())).append(" Corpse§7: ").append(colourOf(corpse.profit())).append(signed(corpse.profit())).append(" coins");
        if (corpse.keyId() != null) {
            if (corpse.keySaved()) out.append(" §7(key saved by Resourceful)");
            else if (corpse.keyUnknown()) out.append(" §c(key price unknown, not taken off)");
            else out.append(" §7(key -").append(format(corpse.keyPrice())).append(" taken off)");
        }
        if (corpse.unpriced() > 0) out.append(" §c(").append(corpse.unpriced()).append(corpse.unpriced() == 1 ? " item" : " items").append(" without a price)");
        return out.toString();
    }

    /** Der Text beim Zeigen auf die Meldung: die Beute mit ihren Preisen, der Schluessel, die Summe */
    public static List<String> hover(Corpse corpse) {
        List<String> lines = new ArrayList<>();
        lines.add("§b" + typeLabel(corpse.type()) + " Corpse");
        List<Reward> sorted = new ArrayList<>(corpse.rewards());
        sorted.sort(Comparator.comparingDouble(Reward::value).reversed().thenComparing(Reward::name));
        for (Reward r : sorted) {
            StringBuilder line = new StringBuilder("§f").append(r.name()).append(" §7x").append(r.amount());
            if (r.value() > 0) line.append("  §6").append(format(r.value()));
            else if (r.unpriced()) line.append("  §cno price");
            lines.add(line.toString());
        }
        if (corpse.keyId() != null) {
            if (corpse.keySaved()) lines.add("§7" + keyLabel(corpse.keyId()) + ": §asaved by Resourceful");
            else lines.add("§7" + keyLabel(corpse.keyId()) + ": §c" + (corpse.keyUnknown() ? "price unknown" : "-" + format(corpse.keyPrice())));
        }
        lines.add("§7Loot §6" + format(corpse.itemsValue()) + "§7, total " + colourOf(corpse.profit()) + signed(corpse.profit()));
        lines.add("§8Click to open the Corpse tracker");
        return lines;
    }

    /**
     * Die Liste aller Leichen fuer den Chat (/shoki corpsetracker): die Zahlen, die Schluessel, die Waren nach Wert, und die Summe.
     *
     * @param maxItems wie viele Waren hoechstens einzeln stehen; der Rest ist eine Zeile
     */
    public static List<String> summary(CorpseTrackerCategory c, int maxItems) {
        c.repair();
        List<String> out = new ArrayList<>();
        int corpses = totalCorpses(c);
        if (corpses == 0) {
            out.add("§eCorpse tracker§7: nothing counted yet - open a corpse in a Glacite Mineshaft.");
            return out;
        }
        double profit = totalProfit(c);
        out.add("§eCorpse tracker§7: §f" + corpses + " §7corpses, §f" + totalKeys(c) + " §7keys used"
                + (c.keysSaved > 0 ? " §7(" + c.keysSaved + " saved by Resourceful)" : "") + "§7, total " + colourOf(profit) + signed(profit) + " coins");

        StringBuilder byType = new StringBuilder("§7 Corpses: ");
        boolean first = true;
        for (String type : new String[] {"LAPIS", "UMBER", "TUNGSTEN", "VANGUARD"}) {
            Integer n = c.corpses.get(type);
            if (n == null || n <= 0) continue;
            if (!first) byType.append("§7, ");
            byType.append("§f").append(typeLabel(type)).append(" ").append(n);
            first = false;
        }
        for (Map.Entry<String, Integer> e : c.corpses.entrySet()) {
            if (List.of("LAPIS", "UMBER", "TUNGSTEN", "VANGUARD").contains(e.getKey()) || e.getValue() <= 0) continue;
            if (!first) byType.append("§7, ");
            byType.append("§f").append(typeLabel(e.getKey())).append(" ").append(e.getValue());
            first = false;
        }
        out.add(byType.toString());

        if (!c.keysUsed.isEmpty()) {
            StringBuilder keys = new StringBuilder("§7 Keys used: ");
            boolean firstKey = true;
            for (Map.Entry<String, Integer> e : c.keysUsed.entrySet()) {
                if (!firstKey) keys.append("§7, ");
                keys.append("§f").append(keyLabel(e.getKey())).append(" ").append(e.getValue());
                firstKey = false;
            }
            keys.append(" §7(§c-").append(format(c.keysCost)).append("§7)");
            out.add(keys.toString());
        }

        List<CorpseItem> items = new ArrayList<>(c.items.values());
        items.sort(Comparator.comparingDouble((CorpseItem i) -> i.value).reversed().thenComparing(i -> i.name));
        out.add("§7 Loot §6" + format(c.itemsValue) + "§7 (worth when found):");
        int shown = 0;
        double restValue = 0.0;
        int rest = 0;
        for (CorpseItem item : items) {
            if (shown < Math.max(1, maxItems)) {
                String value = item.value > 0 ? "  §6" + format(item.value) : (CorpseLedger.priceless(item.name) ? "" : "  §cno price");
                out.add("§7  §f" + item.name + " §7x" + String.format(Locale.ROOT, "%,d", item.amount) + value);
                shown++;
            } else {
                rest++;
                restValue += item.value;
            }
        }
        if (rest > 0) out.add("§7  ... and " + rest + " more" + (restValue > 0 ? " (§6" + format(restValue) + "§7)" : ""));
        if (c.unpriced > 0) out.add("§c " + c.unpriced + " item" + (c.unpriced == 1 ? "" : "s") + " had no price and count as 0.");

        if (!c.recent.isEmpty()) {
            StringBuilder last = new StringBuilder("§7 Last: ");
            boolean firstRecent = true;
            for (CorpseRecent r : c.recent) {
                if (!firstRecent) last.append("§7, ");
                last.append("§f").append(typeLabel(r.type)).append(" ").append(colourOf(r.profit)).append(signed(r.profit));
                firstRecent = false;
            }
            out.add(last.toString());
        }
        return out;
    }
}
