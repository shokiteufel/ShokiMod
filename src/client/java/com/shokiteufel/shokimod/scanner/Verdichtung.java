package com.shokiteufel.shokimod.scanner;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Two different things are called "Compact" at Hypixel, and only one of them is a find.
 *
 * <p><b>The Compact enchantment</b> (pickaxe) gives, with a small chance, immediately the Enchanted form of the mined piece and reports
 * "COMPACT! You found an Enchanted Hard Stone!" - one line, one piece. That is a real find (user, 19.11.: "a different enchant").
 *
 * <p><b>The Personal Compactor</b>, since 0.27.3 in the sacks, condenses the raw material there by itself (160 Coal into one Enchanted Coal,
 * Hard Stone into 576) and reports nothing about it in chat. The sack message afterwards names the result in the plus and the raw material in the minus. For the
 * Profit Tracker the result counted as a find AND the raw material that had already been counted when it came in (user 19.11.: Coal x835k and next to it
 * Enchanted Coal x4.441, the same coal twice). The Enchanted piece now lies in the sack and is shown in the box; the raw material it was made from
 * is deducted ({@code ProfitTracker.deduct}). The value stays, the box shows what lies in the sack.
 *
 * <p>In the plus of a sack message both are mixed together. They can be told apart like this: what the lines of the enchantment name in the window of the
 * message is a find (one piece per line, without raw material behind it); the rest of the Enchanted entry is condensed, as far as the raw material
 * for it is in the minus of the same message - only for that is raw material deducted. Recalculated on the log of 19.11.: minus = (Enchanted in the plus - lines) times
 * recipe came out to the exact number in 10 of 22 messages, the others differed by whole multiples of the recipe - a piece at the edge of the window.
 */
final class Verdichtung {

    /** "COMPACT! You found an Enchanted Hard Stone!" - also with the counter "(2)" that a chat mod puts behind identical lines */
    private static final Pattern ZEILE = Pattern.compile("^COMPACT!\\s+You found (?:an?\\s+)?([A-Za-z0-9].*?)!?(?:\\s+\\(\\d+\\))?$");

    /**
     * At least this much raw material belongs to one Enchanted piece. The recipes need 80 to 576 (Coal, Redstone, Iron: 160; Hard Stone:
     * 576), but the recipe data of the tracker is not always available - hence a threshold far below instead of the exact number.
     */
    static final int MIN_TEILER = 20;

    private Verdichtung() {
    }

    /** A line of the enchantment: which IDs its name belongs to and when it came. One piece per line */
    record Eintrag(List<String> ids, long nanos) {
    }

    /** An item from the minus of a sack message: its name and how much of it left the sack */
    record Entnommen(String name, int menge) {
    }

    /** The name from a COMPACT! line of the enchantment (without color codes), or null if the line is not one */
    static String lesen(String zeile) {
        if (zeile == null) return null;
        Matcher m = ZEILE.matcher(zeile.trim());
        if (!m.matches()) return null;
        String name = m.group(1).trim();
        return name.isEmpty() ? null : name;
    }

    /**
     * How many pieces of this kind has the enchantment reported in this period (one line is one)? The limits are inclusive.
     *
     * The counted lines are consumed: a line belongs to exactly one sack message. The windows of two messages overlap a bit with their
     * margin (eight seconds before, three after), and a line in this seam was otherwise counted twice as a real find
     * - in the log of 19.11. 93 instead of 83 lines for Enchanted Hard Stone, and because of that raw material remained that had long been used up.
     *
     * @param hoechstens there cannot be more than this many (the plus of the message); the rest of the lines stays for the next message
     */
    static int nimmFunde(List<Eintrag> eintraege, List<String> ids, long vonNanos, long bisNanos, int hoechstens) {
        if (eintraege == null || ids == null || ids.isEmpty() || hoechstens <= 0) return 0;
        int n = 0;
        java.util.Iterator<Eintrag> it = eintraege.iterator();
        while (it.hasNext() && n < hoechstens) {
            Eintrag e = it.next();
            if (e.nanos() < vonNanos || e.nanos() > bisNanos) continue;
            boolean passt = false;
            for (String id : ids) {
                if (id != null && e.ids().contains(id)) {
                    passt = true;
                    break;
                }
            }
            if (passt) {
                it.remove();
                n++;
            }
        }
        return n;
    }

    /**
     * How much of "+menge Enchanted X" the Compactor has condensed from raw material (for that the raw material is deducted): the plus without the pieces of the enchantment
     * ({@code echteFunde}), as far as the raw material for it is in the minus of the same message - at most minus / {@link #MIN_TEILER} pieces.
     *
     * @param echteFunde this many pieces of this kind the enchantment has reported in the window of the message
     * @return the condensed amount (0 to menge)
     */
    static int aus(String name, int menge, int echteFunde, List<Entnommen> entfernt) {
        if (menge <= 0 || name == null || entfernt == null || entfernt.isEmpty()) return 0;
        String n = name.trim();
        if (!n.regionMatches(true, 0, "Enchanted ", 0, "Enchanted ".length())) return 0;
        String stamm = n.substring("Enchanted ".length()).trim();
        if (stamm.isEmpty()) return 0;
        int kandidaten = menge - Math.max(0, echteFunde);
        if (kandidaten <= 0) return 0;
        long moeglich = 0;
        for (Entnommen e : entfernt) {
            if (e == null || e.menge() <= 0 || !gehoert(stamm, e.name())) continue;
            moeglich += e.menge() / MIN_TEILER;
        }
        return (int) Math.min(kandidaten, moeglich);
    }

    /** The largest recipe the Compactor knows (Hard Stone): at most this much raw material is deducted for one piece */
    static final int MAX_TEILER = 576;

    /**
     * Which raw material is deducted from the tracker for {@code verdichtet} pieces of "Enchanted X": the raw material X from the minus of the same message, at most
     * as much as the pieces need with the largest recipe. Whoever takes raw material out of the sack on the side in the same half minute thus loses
     * at most a few pieces too many, not the whole entry.
     *
     * @param uebrig the amounts not yet assigned, position by position matching {@code entfernt}; is reduced by what was assigned, so that two
     *               entries (Enchanted X and its block) do not use up the same withdrawal twice
     */
    static List<Entnommen> rohwareFuer(String name, int verdichtet, int[] uebrig, List<Entnommen> entfernt) {
        List<Entnommen> aus = new java.util.ArrayList<>();
        if (verdichtet <= 0 || name == null || entfernt == null || uebrig == null || uebrig.length != entfernt.size()) return aus;
        String n = name.trim();
        if (!n.regionMatches(true, 0, "Enchanted ", 0, "Enchanted ".length())) return aus;
        String stamm = n.substring("Enchanted ".length()).trim();
        if (stamm.isEmpty()) return aus;
        long grenze = (long) verdichtet * MAX_TEILER;
        for (int i = 0; i < entfernt.size() && grenze > 0; i++) {
            Entnommen e = entfernt.get(i);
            if (e == null || uebrig[i] <= 0 || !gehoert(stamm, e.name())) continue;
            int nimm = (int) Math.min(uebrig[i], grenze);
            uebrig[i] -= nimm;
            grenze -= nimm;
            aus.add(new Entnommen(e.name(), nimm));
        }
        return aus;
    }

    /**
     * Is this the raw material for this stem? "Coal" and "Coal", "Iron" and "Iron Ingot", "Redstone" and "Redstone Dust": equal, or one
     * name begins with the other as a whole word. The names are those that Hypixel writes in the sack message.
     */
    static boolean gehoert(String stamm, String entnommen) {
        if (stamm == null || entnommen == null) return false;
        String s = stamm.trim().toLowerCase(Locale.ROOT);
        String r = entnommen.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty() || r.isEmpty()) return false;
        return r.equals(s) || r.startsWith(s + " ") || s.startsWith(r + " ");
    }
}
