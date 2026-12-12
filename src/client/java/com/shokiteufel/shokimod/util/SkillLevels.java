package com.shokiteufel.shokimod.util;

import java.util.Locale;

/**
 * How much experience a skill level in SkyBlock costs - and what follows from that, also beyond the last level (overflow).
 *
 * Origin of the rule: SkyHanni (LGPL-2.1, {@code SkillUtil}, {@code SkillApi}). Up to level 60 the price of every single level is in a table
 * (50, 125, 200 ... 7,000,000; 111,672,425 in total). After that the next level costs 7,000,000 plus a surcharge that grows by 600,000 with every
 * level - and doubles at every tenth level. The table itself is that of the Hypixel Wiki; its sum proves that it
 * is correct (test). Pure calculation without the game, so that it can be verified.
 */
public final class SkillLevels {

    /** What each of the first sixty levels costs: entry 0 is the price of level 1 */
    static final long[] LEVEL_COSTS = {
            50, 125, 200, 300, 500, 750, 1_000, 1_500, 2_000, 3_500,
            5_000, 7_500, 10_000, 15_000, 20_000, 30_000, 50_000, 75_000, 100_000, 200_000,
            300_000, 400_000, 500_000, 600_000, 700_000, 800_000, 900_000, 1_000_000, 1_100_000, 1_200_000,
            1_300_000, 1_400_000, 1_500_000, 1_600_000, 1_700_000, 1_800_000, 1_900_000, 2_000_000, 2_100_000, 2_200_000,
            2_300_000, 2_400_000, 2_500_000, 2_600_000, 2_750_000, 2_900_000, 3_100_000, 3_400_000, 3_700_000, 4_000_000,
            4_300_000, 4_600_000, 4_900_000, 5_200_000, 5_500_000, 5_800_000, 6_100_000, 6_400_000, 6_700_000, 7_000_000};

    /** The experience up to level 60 - SkyHanni's constant {@code XP_NEEDED_FOR_60} */
    public static final long XP_FOR_60 = 111_672_425L;
    static final int TABLE_LEVELS = 60;
    /** The price of the first level above 60, and the surcharge by which every further one costs more */
    private static final long OVERFLOW_BASE = 7_000_000L;
    private static final long OVERFLOW_SLOPE = 600_000L;

    /** A skill with its built-in cap (the level up to which it goes without overflow) */
    public enum Skill {
        COMBAT("Combat", 60),
        FARMING("Farming", 60),
        FISHING("Fishing", 50),
        MINING("Mining", 60),
        FORAGING("Foraging", 57),
        ENCHANTING("Enchanting", 60),
        ALCHEMY("Alchemy", 50),
        CARPENTRY("Carpentry", 50),
        TAMING("Taming", 60),
        HUNTING("Hunting", 50);

        private final String displayName;
        private final int maxLevel;

        Skill(String displayName, int maxLevel) {
            this.displayName = displayName;
            this.maxLevel = maxLevel;
        }

        public String displayName() {
            return displayName;
        }

        public int maxLevel() {
            return maxLevel;
        }

        /** The skill with this name (upper and lower case do not matter), or null */
        public static Skill byName(String name) {
            if (name == null) return null;
            for (Skill skill : values()) {
                if (skill.displayName.equalsIgnoreCase(name.trim())) return skill;
            }
            return null;
        }
    }

    /**
     * Where you stand with a given amount of experience.
     *
     * @param level      the level, not cut down to the cap
     * @param xpCurrent  how much is already there on this level
     * @param xpForNext  how much the next level costs (0 if the table ends)
     * @param overflowXp the experience above the skill's cap
     */
    public record Level(int level, long xpCurrent, long xpForNext, long overflowXp) {
    }

    private SkillLevels() {
    }

    /** What level {@code level} costs (1 to 60), otherwise 0 */
    public static long costOfLevel(int level) {
        return level >= 1 && level <= TABLE_LEVELS ? LEVEL_COSTS[level - 1] : 0L;
    }

    /**
     * What level {@code level} costs, also above 60: 7,000,000 plus a surcharge that grows by 600,000 with every level and doubles at every
     * tenth one (level 61: 7,600,000, 62: 8,200,000 ... 71: 13,600,000, 72: 14,800,000). Below 1 it is 0.
     */
    public static long costOfLevelUncapped(int level) {
        if (level < 1) return 0L;
        if (level <= TABLE_LEVELS) return costOfLevel(level);
        long xpForNext = OVERFLOW_BASE + OVERFLOW_SLOPE;
        long slope = OVERFLOW_SLOPE;
        for (int lvl = TABLE_LEVELS + 1; lvl < level; lvl++) {
            xpForNext += slope;
            if (lvl % 10 == 0) slope *= 2;
        }
        return xpForNext;
    }

    /**
     * Which level has this price (1 to 60), otherwise -1. The bar shows the price of the next level as the target; this way the level can be read from it.
     */
    public static int levelWithCost(long cost) {
        for (int i = 0; i < TABLE_LEVELS; i++) {
            if (LEVEL_COSTS[i] == cost) return i + 1;
        }
        return -1;
    }

    /** The total experience needed for the desired level - also above 60 */
    public static long xpRequiredForLevel(int desiredLevel) {
        long total = 0L;
        if (desiredLevel <= TABLE_LEVELS) {
            for (int level = 1; level <= desiredLevel; level++) total += costOfLevel(level);
            return total;
        }
        total = XP_FOR_60;
        int level = TABLE_LEVELS;
        long xpForNext = OVERFLOW_BASE + OVERFLOW_SLOPE;
        long slope = OVERFLOW_SLOPE;
        while (level < desiredLevel) {
            total += xpForNext;
            level++;
            xpForNext += slope;
            if (level % 10 == 0) slope *= 2;
        }
        return total;
    }

    /**
     * Level, progress on the level, price of the next one and experience above the cap for an amount of total experience.
     *
     * The level keeps counting beyond the cap; only {@code overflowXp} refers to the cap. Anyone who wants the cut-down level
     * cuts it down themselves ({@code Math.min(level, cap)}).
     */
    public static Level calculate(long currentXp, int maxSkillCap) {
        long xpCurrent = currentXp;
        int level = 0;
        while (level < TABLE_LEVELS) {
            long xpForNextLevel = costOfLevel(level + 1);
            if (xpCurrent < xpForNextLevel) break;
            xpCurrent -= xpForNextLevel;
            level++;
        }
        long xpForNext = costOfLevel(level + 1);
        if (level >= TABLE_LEVELS) {
            long slope = OVERFLOW_SLOPE;
            xpForNext = OVERFLOW_BASE + slope;
            while (xpCurrent >= xpForNext) {
                level++;
                xpCurrent -= xpForNext;
                xpForNext += slope;
                if (level % 10 == 0) slope *= 2;
            }
        }
        long xpForCap = xpRequiredForLevel(Math.min(maxSkillCap, TABLE_LEVELS));
        long overflowXp = Math.max(0L, currentXp - xpForCap);
        return new Level(level, xpCurrent, xpForNext, overflowXp);
    }

    /**
     * A number with a suffix, as Hypixel writes it: "75k", "4M", "1.5B", "12,345". Null if it is not one.
     */
    public static Long parseAmount(String text) {
        if (text == null) return null;
        String t = text.trim().replace(",", "");
        if (t.isEmpty()) return null;
        double factor = 1.0;
        char last = Character.toLowerCase(t.charAt(t.length() - 1));
        if (last == 'k') factor = 1_000.0;
        else if (last == 'm') factor = 1_000_000.0;
        else if (last == 'b') factor = 1_000_000_000.0;
        if (factor != 1.0) t = t.substring(0, t.length() - 1);
        try {
            return Math.round(Double.parseDouble(t) * factor);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** A Roman numeral ("XIV") as a number; an ordinary number stays, everything else is 0 */
    public static int romanToDecimal(String text) {
        if (text == null || text.isBlank()) return 0;
        String t = text.trim().toUpperCase(Locale.ROOT);
        if (t.chars().allMatch(Character::isDigit)) {
            try {
                return Integer.parseInt(t);
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        int total = 0;
        int previous = 0;
        for (int i = t.length() - 1; i >= 0; i--) {
            int value = switch (t.charAt(i)) {
                case 'I' -> 1;
                case 'V' -> 5;
                case 'X' -> 10;
                case 'L' -> 50;
                case 'C' -> 100;
                case 'D' -> 500;
                case 'M' -> 1000;
                default -> -1;
            };
            if (value < 0) return 0;
            if (value < previous) total -= value;
            else {
                total += value;
                previous = value;
            }
        }
        return total;
    }

    /** A number as a Roman numeral (1 to 3999), otherwise the number itself - for the titles in the skills menu */
    public static String toRoman(int number) {
        if (number <= 0 || number >= 4000) return Integer.toString(number);
        int[] values = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] symbols = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder sb = new StringBuilder();
        int rest = number;
        for (int i = 0; i < values.length; i++) {
            while (rest >= values[i]) {
                sb.append(symbols[i]);
                rest -= values[i];
            }
        }
        return sb.toString();
    }
}
