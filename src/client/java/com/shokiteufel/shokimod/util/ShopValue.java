package com.shokiteufel.shokimod.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * NPC Shop Values: Was ist das, was ein Händler anbietet, in Coins je ausgegebener Währung wert?
 *
 * Eigene Funktion (kein Teil der 26.3-Umstellung, der 26.3-Schalter berührt sie nicht). Die Idee, in SkyMart zu zeigen, wie viele Coins ein Copper bringt, kennt
 * SkyHanni ({@code SkyMartCopperPrice}, {@code PesthunterProfit}, LGPL-2.1); die Umsetzung ist eigene Arbeit: reines Java ohne Spielklassen, die Kosten werden aus der
 * Beschreibung der Stücke gelesen (Zeile "Cost" und die Zeilen darunter), die Preise kommen von aussen ({@link Prices}).
 *
 * <p>Die Rechnung je Stück: (Wert des Stücks - Wert der übrigen Kosten) / Menge der Währung. Wert = Basar oder niedrigste BIN, nie der NPC-Preis: Ein Stück ohne Basar-
 * und Auktionspreis kommt nicht in die Liste. Gleiches gilt, wenn ein Rohstoff in den Kosten keinen Preis hat - dann liesse sich der Gewinn nicht rechnen.
 */
public final class ShopValue {

    /** Die Währungen der Händler, für die es eine Liste gibt */
    public enum Currency {
        // Die Garden-Währung heißt seit dem 08.12. Brass (vorher Copper); gelesen wird beides. normal() macht aus "Brass" ein "bras" (Mehrzahl-s ab fünf Buchstaben)
        COPPER("Brass", "§c", "bras", "brass", "copper"),
        PESTS("Pest", "§2", "pest"),
        GREEN_CANDY("Green Candy", "§a", "green candy"),
        PURPLE_CANDY("Purple Candy", "§5", "purple candy"),
        AGATHA_COUPON("Agatha's Coupon", "§e", "agathas coupon"),
        MIRIA_COUPON("Miria's Coupon", "§e", "mirias coupon"),
        // "Bits" hat vier Buchstaben und behält sein s (normal() kürzt erst ab fünf): die Mehrzahl steht daher als eigener Schlüssel, die Einzahl auch
        BITS("Bit", "§b", "bits", "bit"),
        // Grand Bakery: man zahlt mit Kernels (Wunsch des Users, 6.12., Bild des Fensters). "Kernels" wird von normal() zu "kernel"
        KERNEL("Kernel", "§6", "kernel"),
        // Junker Joel (Backwater Bayou) nimmt Junk: drei Sorten, je eine Liste. Dazu eine vierte für Stücke, die mehrere Sorten zusammen kosten (Wunsch des Users, 5.12.)
        RUSTY_COIN("Rusty Coin", "§6", "rusty coin"),
        BUSTED_BELT_BUCKLE("Busted Belt Buckle", "§e", "busted belt buckle"),
        OLD_LEATHER_BOOT("Old Leather Boot", "§a", "old leather boot"),
        /** Kein Zahlungsmittel, sondern die Liste der Stücke von Junker Joel, die zwei oder drei Sorten Junk zusammen kosten: Coins je Stück Junk, gleich welcher Sorte */
        JUNK_COMBINED("Junk (combined)", "§7");

        private final String label;
        private final List<String> keys;
        private final String colour;

        Currency(String label, String colour, String... keys) {
            this.label = label;
            this.keys = List.of(keys);
            this.colour = colour;
        }

        /** Der Name in der Überschrift ("Coins per Copper") */
        public String label() {
            return label;
        }

        /** Der Farbcode, in dem die Menge dieser Währung steht */
        public String colour() {
            return colour;
        }

        /** Ist das der Name dieser Währung, wie er in einer Kostenzeile steht? Mit und ohne Mehrzahl-s, ohne Hochkomma, gleich wie groß geschrieben */
        public boolean matches(String costName) {
            return keys.contains(normal(costName));
        }

        /** Eine der drei Sorten Junk von Junker Joel? */
        public boolean junk() {
            return this == RUSTY_COIN || this == BUSTED_BELT_BUCKLE || this == OLD_LEATHER_BOOT;
        }

        /** Die Liste der Stücke, die mehrere Sorten Junk zusammen kosten? Sie hat keinen eigenen Namen in den Kostenzeilen: {@link #matches} trifft nie */
        public boolean combined() {
            return this == JUNK_COMBINED;
        }
    }

    /** Ein Händler: wie sein Fenster heißt (ohne Seitenzahl) und welche Listen er bekommt */
    public record Shop(String name, List<Currency> currencies) {
    }

    /** Eine Zeile der Kosten: Name und Menge */
    public record Cost(String name, long amount) {
    }

    /** Ein Stück im Fenster: Name, Menge, Kennungen zum Suchen des Preises, die Kosten aus der Beschreibung und der Platz im Fenster (-1: unbekannt) */
    public record Offer(String name, String nameColour, int amount, List<String> priceIds, List<Cost> costs, int slot) {

        /** Ohne Platz */
        public Offer(String name, String nameColour, int amount, List<String> priceIds, List<Cost> costs) {
            this(name, nameColour, amount, priceIds, costs, -1);
        }
    }

    /** Eine Zeile der Liste; {@code slot} ist der Platz des Stücks im Fenster (-1: unbekannt) - über ihn leuchtet es auf, wenn man die Zeile anfasst */
    public record Row(String name, String nameColour, int amount, long cost, double ratio, int slot) {

        /** Ohne Platz */
        public Row(String name, String nameColour, int amount, long cost, double ratio) {
            this(name, nameColour, amount, cost, ratio, -1);
        }

        /** Der ganze Wert des Stücks nach Abzug der Rohstoffe: Coins je Währung mal die Kosten - ohne Rohstoffe der Verkaufswert des Stücks */
        public double total() {
            return ratio * cost;
        }
    }

    /** Eine Liste je Währung */
    public record Section(Currency currency, List<Row> rows) {
    }

    /** Woher die Preise kommen. Eine Zahl bis null heißt: unbekannt */
    public interface Prices {

        /** Der Wert eines Stücks, aus den Kennungen (Basar, sonst niedrigste BIN) */
        double valueOfItem(List<String> candidates);

        /** Je Stück im Mittel, wenn man {@code amount} Stück verkauft; ohne eigene Rechnung dasselbe wie für eines */
        default double valueOfStack(List<String> candidates, long amount) {
            return valueOfItem(candidates);
        }

        /** Der Wert eines Rohstoffs aus einer Kostenzeile, nach seinem Namen */
        double valueOfName(String name);
    }

    private static final Pattern PAGE = Pattern.compile("^\\(\\d+/\\d+\\)\\s*");
    private static final Pattern COST_HEADER = Pattern.compile("^Costs?(?: to unlock)?:?(?:\\s+(.+))?$");
    private static final Pattern AMOUNT_FIRST = Pattern.compile("^([\\d,]+)x?\\s+(.+)$");
    private static final Pattern AMOUNT_LAST = Pattern.compile("^(.+?)\\s+x([\\d,]+)$");
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");

    private ShopValue() {
    }

    // ------------------------------------------------------------------ Fenster

    /** Der Titel ohne Farbcodes und ohne die Seitenzahl vorn: "(1/2) SkyMart Farming Essentials" wird "SkyMart Farming Essentials" */
    static String stripPage(String title) {
        if (title == null) return "";
        String clean = COLOUR_CODE.matcher(title).replaceAll("").trim();
        return PAGE.matcher(clean).replaceFirst("").trim();
    }

    /** Der Händler zu einem Fenstertitel, oder null, wenn es keiner von denen mit einer Liste ist */
    public static Shop shopOf(String title) {
        String name = stripPage(title).replace('’', '\'');
        if (name.startsWith("SkyMart")) return new Shop("SkyMart", List.of(Currency.COPPER));
        // Der Bits Shop (Elizabeth): die erste Seite heißt "Community Shop", die Unterseiten "Bits Shop - Sacks", "Bits Shop - Stacking Enchants" und so weiter
        if (name.startsWith("Bits Shop")) return new Shop("Bits Shop", List.of(Currency.BITS));
        return switch (name) {
            case "Community Shop" -> new Shop("Bits Shop", List.of(Currency.BITS));
            case "Pesthunter's Wares" -> new Shop(name, List.of(Currency.PESTS));
            case "Fear Mongerer" -> new Shop(name, List.of(Currency.GREEN_CANDY, Currency.PURPLE_CANDY));
            case "Agatha's Shop" -> new Shop(name, List.of(Currency.AGATHA_COUPON));
            case "Miria's Shop" -> new Shop(name, List.of(Currency.MIRIA_COUPON));
            // Junker Joel: je Sorte Junk eine Liste, dazu die Stücke mit zusammengesetztem Preis (Fenstertitel nach dem Bild des Users, 5.12.)
            case "Junker Joel" -> new Shop(name, List.of(Currency.RUSTY_COIN, Currency.BUSTED_BELT_BUCKLE, Currency.OLD_LEATHER_BOOT, Currency.JUNK_COMBINED));
            // Grand Bakery: eine Liste, Coins je Kernel (Fenstertitel nach dem Bild des Users, 6.12.)
            case "Grand Bakery" -> new Shop(name, List.of(Currency.KERNEL));
            default -> null;
        };
    }

    // ------------------------------------------------------------------ Kosten

    /** Klein, ohne Hochkomma, ohne Mehrzahl-s ("Agatha's Coupons" wird "agathas coupon") */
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

    /** Eine Kostenzeile: "250 Copper", "10x Green Candy", "Enchanted Fig Log x24" oder nur ein Name (Menge 1); null, wenn nichts zu lesen ist */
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
     * Die Kosten aus der Beschreibung (Zeilen ohne Farbcodes): hinter der letzten Zeile "Cost" stehen sie, eine je Zeile, bis zur Leerzeile oder bis ein "Click ..." kommt;
     * auch "Cost: 250 Copper" in einer Zeile. Leer, wenn es keine Kostenzeile gibt.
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

    // ------------------------------------------------------------------ Rechnung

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
     * Die Liste zu einer Währung: alle Stücke, die diese Währung kosten und einen Preis haben, nach Coins je Währung, das beste zuerst, höchstens {@code limit}.
     *
     * @param subtractMaterials ob die übrigen Kosten (Rohstoffe, Coins) vom Wert abgehen; ein Rohstoff ohne Preis oder eine andere Währung lassen das Stück dann weg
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
            if (currency.matches(cost.name())) spent += cost.amount();
        }
        // Junk (Junker Joel): Kostet ein Stück zwei oder drei Sorten zusammen, steht es nur in der kombinierten Liste (Coins je Stück Junk, gleich welcher Sorte) und nicht in den
        // einzelnen - auch dann nicht, wenn die übrigen Kosten nicht abgezogen werden: Die andere Sorte würde sonst unbemerkt fehlen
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
                if (currency.matches(cost.name())) continue;
                // In der kombinierten Liste sind alle Sorten Junk die Währung, nicht Rohstoffe
                if (currency.combined() && isJunkName(cost.name())) continue;
                if (isCoins(cost.name())) {
                    value -= cost.amount();
                    continue;
                }
                // Eine andere Währung hat keinen Preis in Coins: Das Stück liesse sich nicht rechnen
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

    // ------------------------------------------------------------------ Anzeige

    /** Die Überschrift einer Liste: "Coins per Copper:" */
    public static String heading(Currency currency) {
        return "§eCoins per " + currency.label() + "§f:";
    }

    /**
     * Eine Zeile der Liste: Rang, Name (mit Menge ab 2), die Kosten in Klammern, dann der ganze Wert des Stücks und in Klammern, was eine Einheit der Währung bringt
     * ("1. Torrhus Ring (30): 1.6m (53k)") - mit {@code bold} der ganze Wert fett. Sortiert wird nach dem Wert je Einheit.
     */
    public static String line(Currency currency, Row row, int rank, boolean bold) {
        String amount = row.amount() > 1 ? " §8x" + row.amount() : "";
        return "§7" + rank + ". " + row.nameColour() + row.name() + amount
                + " §7(" + currency.colour() + String.format(Locale.US, "%,d", row.cost()) + "§7)§f: §6" + (bold ? "§l" : "") + ItemValue.format(row.total())
                + " §7(§6" + ItemValue.format(row.ratio()) + "§7)";
    }

    /** Der Hinweis, wenn zu einer Währung nichts zu rechnen war */
    public static final String NOTHING = "§7Nothing with a price on this page";
}
