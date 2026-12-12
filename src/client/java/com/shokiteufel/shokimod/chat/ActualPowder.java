package com.shokiteufel.shokimod.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat > Show Actual Powder Gained (Crystal Hollows): The chest says "Gemstone Powder x1,944" - here it is followed in parentheses by what is really
 * credited ("x3,888"), and on hover by the calculation: which factors (drill, Sky Mall, Scatha ...) multiply it.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code ActualGemstonePowderDisplay}). The calculation comes from there: every source is a bonus in percent; the bonuses
 * within a group (drill: base value and Goblin Egg upgrade) are added, the groups are multiplied with each other; if the result is greater than 1, "Gemstone
 * Powder x1,944 (x3,888)" replaces the line. The drill only counts if it is held in the hand and carries lines such as "Grants +50% Gemstone Powder, and" and "Earn +25% Powder from all
 * sources."; Sky Mall with 15 percent; the legendary Scatha pet with 0.2 percent per level. The implementation is our own work: Java, the factors come from a
 * pure value ({@link ChatPlace.PowderContext}), the line is recognized by its plain text.
 *
 * <p>Deviation: SkyHanni also reads the HOTM bonus "Powder Buff", the attributes (Atomized Crystals and its echoes) and the "2x Powder" event. ShokiMod reads
 * none of these. The number is therefore too small if you have one of them; the hover text says what is not included.
 */
final class ActualPowder {

    private static final Pattern REWARD = Pattern.compile(" {4}Gemstone Powder(?: x(?<amount>[\\d,]+))?");
    private static final Pattern DRILL_BASE = Pattern.compile("Grants \\+(\\d+)% Gemstone Powder, and");
    private static final Pattern DRILL_UPGRADE = Pattern.compile("Earn \\+(\\d+)% Powder from all sources\\.");

    /** What is not included; shown in the hover text */
    static final String NOT_COUNTED = "§8Not counted (not read by ShokiMod): HOTM Powder Buff, attribute shards, 2x Powder event";

    private ActualPowder() {
    }

    /** A bonus: name, share (0.15 for +15 percent) and - for a group - the bonuses inside it (the share of the group is their sum) */
    record Factor(String name, double bonus, List<Factor> children) {

        static Factor simple(String name, double bonus) {
            return new Factor(name, bonus, List.of());
        }

        static Factor group(String name, List<Factor> children) {
            double sum = 0.0;
            for (Factor f : children) sum += f.bonus();
            return new Factor(name, sum, children);
        }

        double multiplier() {
            return 1.0 + bonus;
        }

        /** The lines of the hover text; empty if the factor gains nothing. {@code level}: 1 for the groups at the top, below them 2 and 3 */
        List<String> tooltip(int level) {
            List<String> out = new ArrayList<>();
            boolean group = !children.isEmpty();
            if (group ? multiplier() <= 1.0 : bonus <= 0) return out;
            out.add(line(level));
            for (Factor child : children) out.addAll(child.tooltip(level + 1));
            return out;
        }

        private String line(int level) {
            String indent;
            String label;
            String value;
            switch (level) {
                case 1:
                    indent = "§7└ ";
                    label = "§7";
                    value = "§a";
                    break;
                case 2:
                    indent = "§8  └ ";
                    label = "§8";
                    value = "§2";
                    break;
                default:
                    indent = "§5    └ ";
                    label = "§5";
                    value = "§b";
                    break;
            }
            String shown = level == 1 ? multiplierText(multiplier()) : percentText(bonus);
            return indent + label + name + ": " + value + shown;
        }
    }

    /** The factors the mod knows */
    static List<Factor> factors(ChatPlace.PowderContext c) {
        List<Factor> out = new ArrayList<>();
        List<Factor> hotm = new ArrayList<>();
        if (c.heldLore() != null && isDrill(c.heldLore())) {
            double base = 0.0;
            double upgrade = 0.0;
            for (String line : c.heldLore()) {
                Matcher b = DRILL_BASE.matcher(line);
                if (b.matches()) base += Integer.parseInt(b.group(1));
                Matcher u = DRILL_UPGRADE.matcher(line);
                if (u.matches()) upgrade += Integer.parseInt(u.group(1));
            }
            List<Factor> drill = new ArrayList<>();
            if (base > 0) drill.add(Factor.simple("Drill Base", base / 100.0));
            if (upgrade > 0) drill.add(Factor.simple("Goblin Egg", upgrade / 100.0));
            if (!drill.isEmpty()) hotm.add(Factor.group(c.heldNameLegacy() == null || c.heldNameLegacy().isEmpty() ? "Drill" : c.heldNameLegacy(), drill));
        }
        if (!hotm.isEmpty()) out.add(Factor.group("HOTM Powder Buffs", hotm));
        if (c.skyMallExtraPowder()) out.add(Factor.simple("Sky Mall", 0.15));
        if (c.scathaLevel() >= 0) out.add(Factor.simple("§7[Lvl " + c.scathaLevel() + "] §6Scatha", 0.2 * c.scathaLevel() / 100.0));
        return out;
    }

    /** The description of a drill ends with the line "<RARITY> DRILL" */
    private static boolean isDrill(List<String> lore) {
        if (lore.isEmpty()) return false;
        String last = lore.get(lore.size() - 1);
        return last.endsWith("DRILL");
    }

    /** The line with the real amount, or null (not a Powder line, no amount, or nothing multiplies it) */
    static StyledText rewrite(StyledText line, ChatPlace.PowderContext context) {
        String plain = line.plain();
        // All rewards are indented by four spaces
        if (plain.length() < 20 || plain.indexOf("Gemstone Powder") < 0) return null;
        Matcher m = REWARD.matcher(plain);
        if (!m.matches() || m.group("amount") == null) return null;
        long original;
        try {
            original = Long.parseLong(m.group("amount").replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
        List<Factor> factors = factors(context);
        double total = 1.0;
        for (Factor f : factors) total *= f.multiplier();
        if (total <= 1.0) return null;
        long actual = (long) (original * total);

        List<String> hover = new ArrayList<>();
        hover.add("§7Base Powder: §e" + separated(original));
        hover.add("");
        hover.add("§7Total Multiplier: §6" + multiplierText(total));
        for (Factor f : factors) hover.addAll(f.tooltip(1));
        hover.add("");
        hover.add("§7Actual Powder: §d" + separated(actual));
        hover.add(NOT_COUNTED);

        String text = "    §r§dGemstone Powder §r§8x" + separated(original) + " §7(x" + separated(actual) + ")";
        return StyledText.ofLegacy(text).withEvents(null, StyledText.hoverOf(String.join("\n", hover)));
    }

    private static String separated(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    /** 2.0 becomes "x2", 1.15 becomes "x1.15" */
    static String multiplierText(double value) {
        return "x" + decimals(value);
    }

    /** 0.2 becomes "+20%", 0.155 becomes "+15.5%" */
    static String percentText(double fraction) {
        return "+" + decimals(fraction * 100.0) + "%";
    }

    /** Two decimal places, without trailing zeros */
    private static String decimals(double value) {
        String s = String.format(Locale.US, "%.2f", value);
        while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) s = s.substring(0, s.length() - 1);
        return s;
    }
}
