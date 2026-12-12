package com.shokiteufel.shokimod.data;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Double or Nothing: the ability of the High Class Archfiend Helmet ("While worn, items obtained from the following sources have a 50% chance to be DOUBLED, and a 50% chance to be DELETED").
 * Hypixel says it in chat after it has reported the loot: "JACKPOT! You just DOUBLED a Shredded Sinew!" or "WOMP WOMP! You just DELETED a Shredded Sinew!" - sometimes also before.
 *
 * <p>Report from the user (Dec 5, three screenshots): in the Profit Tracker it is right by itself (it counts what comes into the inventory: a deleted find is missing, a doubled one comes twice), but the
 * rare loot message only read the line "CRAZY RARE DROP! (Shredded Sinew)" and reported the find even when it had been deleted, and for a doubled one only with the amount one.
 * Wanted: no alert on DELETED; on DOUBLED twice the amount and a green "DOUBLED!!".
 *
 * <p>This part is pure (without the game): reading the lines, comparing names, calculating the amount and {@link Queue}, which makes a find wait briefly until its result is there.
 */
public final class DoubleOrNothing {

    /** What became of the find */
    public enum Kind { DOUBLED, DELETED }

    /** The result from a line: what, which item and the amount the line names ("... a Golden Ghoul Shard x2!" -> 2; without a figure 1) */
    public record Outcome(Kind kind, String item, int amount) {
    }

    /** The colours the banner changes to: red for DELETED, green for DOUBLED */
    public static final int DELETED_RGB = 0xFF5555;
    public static final int DOUBLED_RGB = 0x55FF55;

    private static final Pattern DOUBLED = Pattern.compile("^JACKPOT!\\s+You just DOUBLED an?\\s+(?<item>.+?)\\s*!?(?:\\s*\\(\\d+\\))?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DELETED = Pattern.compile("^WOMP WOMP!\\s+You just DELETED an?\\s+(?<item>.+?)\\s*!?(?:\\s*\\(\\d+\\))?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern WITH_AMOUNT = Pattern.compile("^(?<name>.+?)\\s+x(?<n>\\d[\\d,]*)$");

    private DoubleOrNothing() {
    }

    /** Pure: the result from a chat line (without colour codes), or null if the line is not one */
    public static Outcome parse(String plain) {
        if (plain == null) return null;
        String text = plain.trim();
        Kind kind;
        Matcher m = DOUBLED.matcher(text);
        if (m.matches()) {
            kind = Kind.DOUBLED;
        } else {
            m = DELETED.matcher(text);
            if (!m.matches()) return null;
            kind = Kind.DELETED;
        }
        String item = m.group("item").trim();
        int amount = 1;
        Matcher withAmount = WITH_AMOUNT.matcher(item);
        if (withAmount.matches()) {
            item = withAmount.group("name").trim();
            try {
                amount = Math.max(1, Integer.parseInt(withAmount.group("n").replace(",", "")));
            } catch (NumberFormatException e) {
                amount = 1;
            }
        }
        return item.isEmpty() ? null : new Outcome(kind, item, amount);
    }

    private static String normal(String name) {
        if (name == null) return "";
        String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        return s.length() > 3 && s.endsWith("s") ? s.substring(0, s.length() - 1) : s;
    }

    /** Pure: is this the same item? Regardless of upper or lower case, without special characters and with or without plural s ("Golden Ghoul Shards" and "Golden Ghoul Shard") */
    public static boolean sameItem(String a, String b) {
        String x = normal(a);
        return !x.isEmpty() && x.equals(normal(b));
    }

    /**
     * Pure: the amount after doubling. If the line names an amount ("a Golden Ghoul Shard x2"), that is the amount before: twice that. Otherwise that of the find applies, doubled.
     * (A line "CHARM! ... received 4 Golden Ghoul Shards", which already names the doubled amount, is thus not doubled a second time.)
     */
    public static int doubledAmount(int dropAmount, int outcomeAmount) {
        if (outcomeAmount > 1) return outcomeAmount * 2;
        return Math.max(1, dropAmount) * 2;
    }

    /** Pure: does the item carry the ability? A line "Ability: Double or Nothing" in the description (without colour codes) */
    public static boolean hasAbility(List<String> lore) {
        if (lore == null) return false;
        for (String line : lore) {
            if (line != null && line.trim().regionMatches(true, 0, "Ability: Double or Nothing", 0, 26)) return true;
        }
        return false;
    }

    /** Pure: the heading of a find: "Shredded Sinew", from two on "3x Foul Flesh" */
    public static String baseHeadline(String name, int amount) {
        return amount > 1 ? amount + "x " + name : name;
    }

    /** The big titles that stand after the banner has crumbled (without colour code: the banner draws them in bold) */
    public static final String DELETED_TITLE = "DELETED!!";
    public static final String DOUBLED_TITLE = "DOUBLED!!!";

    /** Pure: the small line below "DELETED!!": the lost find, grey and struck through (colour codes) */
    public static String deletedSubtitle(String name, int amount) {
        return "§7§m" + baseHeadline(name, amount);
    }

    /** Pure: the small line below "DOUBLED!!!": the find with the doubled amount, followed by the value in parentheses (colour codes) */
    public static String doubledSubtitle(String name, int newAmount, String worth) {
        return "§7" + baseHeadline(name, newAmount) + (worth == null || worth.isEmpty() ? "" : " §8(" + worth + ")");
    }

    /** Pure: is this the name of the helmet ("High Class Archfiend Helmet")? A second detection besides the ability in the description */
    public static boolean isHelmetName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("archfiend") && lower.contains("helmet");
    }

    // ------------------------------------------------------------------ Queue

    /** What becomes of an offered find */
    public enum State {
        /** There is no reason to wait: carry on right away */
        PASS,
        /** The find is waiting for its result */
        HELD,
        /** The result was already there */
        RESOLVED
    }

    /** The answer to {@link Queue#offer}: the state and, for RESOLVED, the result */
    public record Offered(State state, Outcome outcome) {
    }

    /** A find together with its result */
    public record Resolved<T>(T value, Outcome outcome) {
    }

    /**
     * Makes finds wait briefly for their result. The result line usually comes after that of the find, sometimes before it: if the result comes first, it is remembered briefly until the find
     * picks it up; if the find comes first, it waits up to {@code holdMillis}, then it carries on unchanged ({@link #expire}).
     *
     * @param <T> what is attached to the find (the data with which it is reported later)
     */
    public static final class Queue<T> {

        private record Held<T>(T value, String item, long since) {
        }

        private record Seen(Outcome outcome, long at) {
        }

        private final long holdMillis;
        private final long memoryMillis;
        private final List<Held<T>> held = new ArrayList<>();
        private final List<Seen> seen = new ArrayList<>();

        /**
         * @param holdMillis   how long a find waits for its result
         * @param memoryMillis how long a result waits for its find
         */
        public Queue(long holdMillis, long memoryMillis) {
            this.holdMillis = holdMillis;
            this.memoryMillis = memoryMillis;
        }

        private void forget(long now) {
            seen.removeIf(s -> now - s.at() > memoryMillis);
        }

        /**
         * A find comes. If its result was already there, it is decided (RESOLVED); otherwise it waits (HELD) if {@code wait} wants it to - and otherwise carries on right away (PASS).
         *
         * @param item the name of the find, as the line names it
         * @param wait whether a result is to be expected (the helmet is on or one just came)
         */
        public Offered offer(T value, String item, long now, boolean wait) {
            forget(now);
            for (Iterator<Seen> it = seen.iterator(); it.hasNext(); ) {
                Seen s = it.next();
                if (sameItem(s.outcome().item(), item)) {
                    it.remove();
                    return new Offered(State.RESOLVED, s.outcome());
                }
            }
            if (!wait) return new Offered(State.PASS, null);
            held.add(new Held<>(value, item, now));
            return new Offered(State.HELD, null);
        }

        /** A result comes. If its find is waiting, the find is returned (and no longer waits); otherwise the result is remembered briefly and null is returned */
        public Resolved<T> outcome(Outcome outcome, long now) {
            for (Iterator<Held<T>> it = held.iterator(); it.hasNext(); ) {
                Held<T> h = it.next();
                if (sameItem(h.item(), outcome.item())) {
                    it.remove();
                    return new Resolved<>(h.value(), outcome);
                }
            }
            forget(now);
            seen.add(new Seen(outcome, now));
            return null;
        }

        /** The finds that have waited long enough: they carry on unchanged and no longer wait */
        public List<T> expire(long now) {
            List<T> out = new ArrayList<>();
            for (Iterator<Held<T>> it = held.iterator(); it.hasNext(); ) {
                Held<T> h = it.next();
                if (now - h.since() >= holdMillis) {
                    out.add(h.value());
                    it.remove();
                }
            }
            return out;
        }

        /** Is there still a waiting find that the test matches? */
        public boolean holds(java.util.function.Predicate<T> test) {
            for (Held<T> h : held) {
                if (test.test(h.value())) return true;
            }
            return false;
        }

        public boolean isEmpty() {
            return held.isEmpty();
        }

        /** Forget everything (world change) */
        public void clear() {
            held.clear();
            seen.clear();
        }
    }
}
