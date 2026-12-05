package com.shokiteufel.shokimod.data;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Double or Nothing: die Faehigkeit des High Class Archfiend Helmet ("While worn, items obtained from the following sources have a 50% chance to be DOUBLED, and a 50% chance to be DELETED").
 * Hypixel sagt es im Chat, nachdem es die Beute gemeldet hat: "JACKPOT! You just DOUBLED a Shredded Sinew!" oder "WOMP WOMP! You just DELETED a Shredded Sinew!" - manchmal auch davor.
 *
 * <p>Meldung des Users (5.12., drei Bilder): Im Profit Tracker stimmt es von selbst (er zaehlt, was ins Inventar kommt: ein geloeschter Fund fehlt, ein verdoppelter kommt zweimal), die
 * Rare-Loot-Meldung aber las nur die Zeile "CRAZY RARE DROP! (Shredded Sinew)" und meldete den Fund auch, wenn er geloescht wurde, und bei einem verdoppelten nur mit der Menge eins.
 * Gewuenscht: kein Alarm bei DELETED; bei DOUBLED die doppelte Menge und ein gruenes "DOUBLED!!".
 *
 * <p>Dieser Teil ist rein (ohne Spiel): die Zeilen lesen, Namen vergleichen, die Menge rechnen und {@link Queue}, die einen Fund kurz warten laesst, bis sein Ergebnis da ist.
 */
public final class DoubleOrNothing {

    /** Was aus dem Fund geworden ist */
    public enum Kind { DOUBLED, DELETED }

    /** Das Ergebnis aus einer Zeile: was, welcher Gegenstand und die Menge, die die Zeile nennt ("... a Golden Ghoul Shard x2!" -> 2; ohne Angabe 1) */
    public record Outcome(Kind kind, String item, int amount) {
    }

    /** Die Farben, in die der Banner wechselt: Rot fuer DELETED, Gruen fuer DOUBLED */
    public static final int DELETED_RGB = 0xFF5555;
    public static final int DOUBLED_RGB = 0x55FF55;

    private static final Pattern DOUBLED = Pattern.compile("^JACKPOT!\\s+You just DOUBLED an?\\s+(?<item>.+?)\\s*!?(?:\\s*\\(\\d+\\))?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DELETED = Pattern.compile("^WOMP WOMP!\\s+You just DELETED an?\\s+(?<item>.+?)\\s*!?(?:\\s*\\(\\d+\\))?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern WITH_AMOUNT = Pattern.compile("^(?<name>.+?)\\s+x(?<n>\\d[\\d,]*)$");

    private DoubleOrNothing() {
    }

    /** Rein: Das Ergebnis aus einer Chatzeile (ohne Farbcodes), oder null, wenn die Zeile keines ist */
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

    /** Rein: Ist das derselbe Gegenstand? Gleich gross geschrieben, ohne Sonderzeichen und mit oder ohne Mehrzahl-s ("Golden Ghoul Shards" und "Golden Ghoul Shard") */
    public static boolean sameItem(String a, String b) {
        String x = normal(a);
        return !x.isEmpty() && x.equals(normal(b));
    }

    /**
     * Rein: Die Menge nach der Verdopplung. Nennt die Zeile eine Menge ("a Golden Ghoul Shard x2"), ist das die Menge vorher: das Doppelte davon. Sonst gilt die des Fundes, doppelt.
     * (Eine Zeile "CHARM! ... received 4 Golden Ghoul Shards", die schon die verdoppelte Menge nennt, wird so nicht ein zweites Mal verdoppelt.)
     */
    public static int doubledAmount(int dropAmount, int outcomeAmount) {
        if (outcomeAmount > 1) return outcomeAmount * 2;
        return Math.max(1, dropAmount) * 2;
    }

    /** Rein: Traegt der Gegenstand die Faehigkeit? Eine Zeile "Ability: Double or Nothing" in der Beschreibung (ohne Farbcodes) */
    public static boolean hasAbility(List<String> lore) {
        if (lore == null) return false;
        for (String line : lore) {
            if (line != null && line.trim().regionMatches(true, 0, "Ability: Double or Nothing", 0, 26)) return true;
        }
        return false;
    }

    /** Rein: Die Ueberschrift eines Fundes: "Shredded Sinew", ab zwei Stueck "3x Foul Flesh" */
    public static String baseHeadline(String name, int amount) {
        return amount > 1 ? amount + "x " + name : name;
    }

    /** Die grossen Titel, die nach dem Zerbroeckeln des Banners stehen (ohne Farbcode: Der Banner zeichnet sie fett) */
    public static final String DELETED_TITLE = "DELETED!!";
    public static final String DOUBLED_TITLE = "DOUBLED!!!";

    /** Rein: Die kleine Zeile unter "DELETED!!": der verlorene Fund, grau und durchgestrichen (Farbcodes) */
    public static String deletedSubtitle(String name, int amount) {
        return "§7§m" + baseHeadline(name, amount);
    }

    /** Rein: Die kleine Zeile unter "DOUBLED!!!": der Fund mit der doppelten Menge, dahinter in Klammern der Wert (Farbcodes) */
    public static String doubledSubtitle(String name, int newAmount, String worth) {
        return "§7" + baseHeadline(name, newAmount) + (worth == null || worth.isEmpty() ? "" : " §8(" + worth + ")");
    }

    /** Rein: Ist das der Name des Helms ("High Class Archfiend Helmet")? Eine zweite Erkennung neben der Faehigkeit in der Beschreibung */
    public static boolean isHelmetName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("archfiend") && lower.contains("helmet");
    }

    // ------------------------------------------------------------------ Warteschlange

    /** Was aus einem angebotenen Fund wird */
    public enum State {
        /** Es gibt keinen Grund zu warten: gleich weiter */
        PASS,
        /** Der Fund wartet auf sein Ergebnis */
        HELD,
        /** Das Ergebnis war schon da */
        RESOLVED
    }

    /** Die Antwort auf {@link Queue#offer}: der Zustand und, bei RESOLVED, das Ergebnis */
    public record Offered(State state, Outcome outcome) {
    }

    /** Ein Fund samt seinem Ergebnis */
    public record Resolved<T>(T value, Outcome outcome) {
    }

    /**
     * Laesst Funde kurz auf ihr Ergebnis warten. Die Zeile des Ergebnisses kommt meist hinter der des Fundes, manchmal davor: Kommt das Ergebnis zuerst, wird es kurz gemerkt, bis der Fund
     * es abholt; kommt der Fund zuerst, wartet er bis zu {@code holdMillis}, dann geht er unveraendert weiter ({@link #expire}).
     *
     * @param <T> was am Fund haengt (die Daten, mit denen er spaeter gemeldet wird)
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
         * @param holdMillis   wie lange ein Fund auf sein Ergebnis wartet
         * @param memoryMillis wie lange ein Ergebnis auf seinen Fund wartet
         */
        public Queue(long holdMillis, long memoryMillis) {
            this.holdMillis = holdMillis;
            this.memoryMillis = memoryMillis;
        }

        private void forget(long now) {
            seen.removeIf(s -> now - s.at() > memoryMillis);
        }

        /**
         * Ein Fund kommt. War sein Ergebnis schon da, ist er entschieden (RESOLVED); sonst wartet er (HELD), wenn {@code wait} es will - und geht sonst gleich weiter (PASS).
         *
         * @param item der Name des Fundes, wie die Zeile ihn nennt
         * @param wait ob ein Ergebnis zu erwarten ist (der Helm ist an oder es kam gerade eines)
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

        /** Ein Ergebnis kommt. Wartet sein Fund, wird er zurueckgegeben (und wartet nicht mehr); sonst wird das Ergebnis kurz gemerkt und es kommt null */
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

        /** Die Funde, die lange genug gewartet haben: Sie gehen unveraendert weiter und warten nicht mehr */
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

        /** Wartet noch ein Fund, auf den das Prueffeld passt? */
        public boolean holds(java.util.function.Predicate<T> test) {
            for (Held<T> h : held) {
                if (test.test(h.value())) return true;
            }
            return false;
        }

        public boolean isEmpty() {
            return held.isEmpty();
        }

        /** Alles vergessen (Weltwechsel) */
        public void clear() {
            held.clear();
            seen.clear();
        }
    }
}
