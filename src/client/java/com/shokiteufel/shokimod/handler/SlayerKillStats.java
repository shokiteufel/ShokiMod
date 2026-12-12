package com.shokiteufel.shokimod.handler;

import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The numbers behind the kill times: personal rank and best time, the average of the session and the notation. No
 * Minecraft types.
 *
 * <p>The times of a boss (name and tier) are kept in ascending order in a list, the fastest first; so the rank is the position at
 * which the new time is inserted. Same time, same rank: whoever only ties an existing best time has no new record.
 */
public final class SlayerKillStats {

    /** This many times per boss stay saved; the slowest are dropped */
    public static final int KEEP = 500;
    /** Anything faster cannot be a fight (wrongly detected start): do not count */
    public static final long MIN_MILLIS = 500L;
    /** Anything longer is not a fight but a lost start: do not count */
    public static final long MAX_MILLIS = 30L * 60_000L;

    public static final String BEST_TEXT = "!!NEW PERSONAL BEST!!";

    /**
     * Where the new time stands.
     *
     * @param rank     place among all times of this boss (1 = the fastest)
     * @param total    how many times there are now, including the new one
     * @param best     whether it is a new record (faster than any previous one; the very first time is not one)
     * @param previous the previous best time in ms, or -1
     */
    public record Standing(int rank, int total, boolean best, long previous) {
    }

    private SlayerKillStats() {
    }

    /** Is the time a plausible fight time? */
    public static boolean plausible(long millis) {
        return millis >= MIN_MILLIS && millis <= MAX_MILLIS;
    }

    /**
     * Inserts the time into the list and says where it stands. The list stays in ascending order and at most {@link #KEEP} long.
     *
     * @param times the times of this boss (mutable, ascending; null is allowed and is not saved)
     */
    public static Standing record(List<Long> times, long millis) {
        if (times == null) {
            return new Standing(1, 1, false, -1L);
        }
        long previous = times.isEmpty() ? -1L : times.get(0);
        int rank = 1;
        for (Long t : times) {
            if (t != null && t < millis) {
                rank++;
            }
        }
        // Insert behind the equally fast ones
        int at = 0;
        while (at < times.size() && times.get(at) <= millis) {
            at++;
        }
        times.add(at, millis);
        int total = times.size();
        while (times.size() > KEEP) {
            times.remove(times.size() - 1);
        }
        boolean best = previous >= 0L && millis < previous;
        return new Standing(rank, total, best, previous);
    }

    /** The average of a session - one per boss; starts over when the lobby changes */
    public static final class Session {
        private int count;
        private long sum;

        public void add(long millis) {
            count++;
            sum += millis;
        }

        /**
         * Add a quest to the session - only if it took at most {@link SlayerKillStats#SESSION_MAX_MILLIS} (two minutes): a longer one is "not
         * counted" and does not distort the average.
         *
         * @return whether the quest was counted
         */
        public boolean addQuest(long millis) {
            if (!countsForSession(millis)) {
                return false;
            }
            add(millis);
            return true;
        }

        public int count() {
            return count;
        }

        /** The average in ms, or -1 without times */
        public long average() {
            return count == 0 ? -1L : Math.round((double) sum / count);
        }
    }

    // ------------------------------------------------------------------ Notation

    /**
     * A time in the user's notation: "15,05Sec" under a minute, above that "1m 05,20Sec". Rounded to hundredths, the
     * decimal separator follows the language (comma in German).
     */
    public static String format(long millis, Locale locale) {
        long cs = Math.round(Math.max(0L, millis) / 10.0);
        char sep = DecimalFormatSymbols.getInstance(locale == null ? Locale.ROOT : locale).getDecimalSeparator();
        long minutes = cs / 6000L;
        long rest = cs % 6000L;
        long seconds = rest / 100L;
        long hundredths = rest % 100L;
        String frac = (hundredths < 10 ? "0" : "") + hundredths;
        if (minutes == 0L) {
            return seconds + String.valueOf(sep) + frac + "Sec";
        }
        return minutes + "m " + (seconds < 10 ? "0" : "") + seconds + sep + frac + "Sec";
    }

    /** "Rank #3 of 41" */
    public static String rankText(Standing standing) {
        return "Rank #" + standing.rank() + " of " + standing.total();
    }

    /** The whole line about the boss time, without colors (log and tests); the caller sets the colors from the same parts */
    public static String bossLine(long millis, Standing standing, Locale locale) {
        StringBuilder out = new StringBuilder("Boss Kill time: ").append(format(millis, locale));
        if (standing.best()) {
            out.append("  ").append(BEST_TEXT);
        }
        return out.append("  (").append(rankText(standing)).append(')').toString();
    }

    // ------------------------------------------------------------------ The fastest times (/shoki topslayer)

    /** The fastest times of a boss (with tier), the fastest first */
    public record Top(String key, List<Long> best) {
    }

    /** The slayers in the order of the game; whatever is not listed here comes after them, alphabetically */
    private static final List<String> SLAYER_ORDER = List.of("Revenant Horror", "Tarantula Broodfather", "Sven Packmaster", "Voidgloom Seraph", "Inferno Demonlord",
            "Riftstalker Bloodfiend");

    /** How many times {@code /shoki topslayer} shows per boss */
    public static final int TOP_COUNT = 3;

    /** The tier at the end of the name ("Tarantula Broodfather V" = 5), or 0 if there is no Roman numeral there */
    static int tierOf(String key) {
        if (key == null) {
            return 0;
        }
        String word = key.trim();
        int space = word.lastIndexOf(' ');
        if (space >= 0) {
            word = word.substring(space + 1);
        }
        return switch (word) {
            case "I" -> 1;
            case "II" -> 2;
            case "III" -> 3;
            case "IV" -> 4;
            case "V" -> 5;
            case "VI" -> 6;
            case "VII" -> 7;
            case "VIII" -> 8;
            case "IX" -> 9;
            case "X" -> 10;
            default -> 0;
        };
    }

    /** The Vampire slayer (Rift): for it {@code /shoki topslayer} shows tier IV and V, for all others only the highest tier */
    static final String VAMPIRE = "Riftstalker Bloodfiend";
    /** From this tier on, the list shows the Vampire slayer with every tier (IV and V) */
    static final int VAMPIRE_FIRST_TIER = 4;

    /**
     * The slayer without tier: "Sven Packmaster V" is "Sven Packmaster". A key without a tier ("Atoned Horror") is its own slayer and stays as it is -
     * the mod cannot know which other one it belongs to.
     */
    static String slayerOf(String key) {
        if (key == null) {
            return "";
        }
        String name = key.trim();
        if (tierOf(name) == 0) {
            return name;
        }
        int space = name.lastIndexOf(' ');
        return space > 0 ? name.substring(0, space).trim() : name;
    }

    /** Is this boss in the list if the highest tier of its slayer is {@code highest}? */
    private static boolean shown(String key, int highest) {
        int tier = tierOf(key);
        if (VAMPIRE.equals(slayerOf(key))) {
            // IV and V; if the Vampire slayer has no tier IV yet, its highest one is shown
            return tier >= Math.min(VAMPIRE_FIRST_TIER, highest);
        }
        return tier == highest;
    }

    private static int slayerIndex(String key) {
        for (int i = 0; i < SLAYER_ORDER.size(); i++) {
            if (key.startsWith(SLAYER_ORDER.get(i))) {
                return i;
            }
        }
        return SLAYER_ORDER.size();
    }

    /**
     * The {@code count} fastest times per slayer, and only of the highest tier for which there are times (since 2.6.9; before that every tier was shown): if you
     * have done tier V of Sven Packmaster, only V is shown there, no longer IV; if there is only IV so far, IV is shown. The exception is the Vampire slayer (Riftstalker Bloodfiend, Rift):
     * tier IV and V are shown for it. Sorted: the slayers in the order of the game (Revenant, Tarantula, Sven, Voidgloom, Inferno, Riftstalker), then by
     * tier in ascending order. The times of different tiers are not mixed - a tier 3 and a tier 5 cannot be compared; the lower ones
     * stay saved and are shown again when the higher tier is reset. A boss without times is not included.
     *
     * @param records the saved times per boss (ascending); null is allowed
     */
    public static List<Top> top(Map<String, List<Long>> records, int count) {
        List<Top> out = new ArrayList<>();
        if (records == null || count <= 0) {
            return out;
        }
        for (Map.Entry<String, List<Long>> entry : records.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null) {
                continue;
            }
            List<Long> sorted = new ArrayList<>();
            for (Long time : entry.getValue()) {
                if (time != null && time > 0L) {
                    sorted.add(time);
                }
            }
            if (sorted.isEmpty()) {
                continue;
            }
            java.util.Collections.sort(sorted);
            out.add(new Top(entry.getKey(), List.copyOf(sorted.subList(0, Math.min(count, sorted.size())))));
        }
        // Only the highest tier per slayer (IV and V for the Vampire): the times of the lower ones stay saved, they are just not in the list
        Map<String, Integer> highest = new HashMap<>();
        for (Top top : out) {
            highest.merge(slayerOf(top.key()), tierOf(top.key()), Math::max);
        }
        out.removeIf(top -> !shown(top.key(), highest.get(slayerOf(top.key()))));
        out.sort(Comparator.comparingInt((Top t) -> slayerIndex(t.key())).thenComparingInt(t -> tierOf(t.key())).thenComparing(Top::key));
        return out;
    }

    /** One line about a boss, without colors: "Revenant Horror V: #1 1,03Sec  #2 1,10Sec  #3 1,12Sec" */
    public static String topLine(Top top, Locale locale) {
        StringBuilder out = new StringBuilder(top.key()).append(':');
        for (int i = 0; i < top.best().size(); i++) {
            out.append(i == 0 ? " " : "  ").append('#').append(i + 1).append(' ').append(format(top.best().get(i), locale));
        }
        return out.toString();
    }

    /** The line about the quest time with the average of the session behind it, without colors */
    public static String questLine(long millis, long average, Locale locale) {
        return questLine(millis, average, true, locale);
    }

    /** A quest that takes longer than two minutes does not go into the average of the session: it is "not counted" (user's request, 27 Nov) */
    public static final long SESSION_MAX_MILLIS = 2L * 60_000L;

    /** Does the session count this quest? At most two minutes count; exactly two minutes still does */
    public static boolean countsForSession(long questMillis) {
        return questMillis <= SESSION_MAX_MILLIS;
    }

    /** The addition behind a quest time that does not go into the average */
    public static final String NOT_COUNTED_TEXT = "not counted - over 2 min";

    /**
     * The line about the quest time without colors.
     *
     * @param average the average of the session (without this quest if it is not counted), or -1 if there is none yet
     * @param counted whether the quest went into the average; otherwise "(not counted - over 2 min)" is added
     */
    public static String questLine(long millis, long average, boolean counted, Locale locale) {
        StringBuilder out = new StringBuilder("Quest Kill time: ").append(format(millis, locale));
        if (!counted) {
            out.append("  (").append(NOT_COUNTED_TEXT).append(')');
        }
        if (average >= 0L) {
            out.append("  (Avg. Time this Session: ").append(format(average, locale)).append(')');
        }
        return out.toString();
    }
}
