package com.shokiteufel.shokimod.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * How the mod recognizes a pet - without the game behind it, so that the assignment can be tested without the game.
 *
 * Earlier versions knew a pet only by its name. Whoever has two Golden Dragons - one with a skin, one without,
 * or with different pet items - therefore had only one entry for both: the same image, and the experience
 * of one showed up for the other, including an invented message "leveled up to level 532".
 *
 * Now every pet has a key made of three attributes: the name, whether a skin is on it (a symbol after the
 * name or in the parentheses before it) and the pet item. Name and skin are stated by the tab list, the autopet chat line and the pet menu;
 * the item only by the chat line (in the hover text) and the menu - the tab list does not show it (log from 26.10.2026).
 *
 * <pre>
 *   GOLDEN DRAGON                  without skin, without item
 *   GOLDEN DRAGON|*                with skin, without item
 *   GOLDEN DRAGON|Lucky Clover     without skin, with item
 *   GOLDEN DRAGON|*|Lucky Clover   with skin and item
 * </pre>
 *
 * The name is written in uppercase (the keys have always been like this: an entry from an old version thus
 * continues to apply to a pet without skin and item), the item the way the game writes it.
 */
public final class PetIdentity {

    /** More levels at once are not a level-up but a different pet or an old number - the experience costs 1,886,700 per level */
    static final int MAX_LEVEL_STEP = 3;

    private PetIdentity() {
    }

    /**
     * The result of an assignment.
     *
     * @param key       the key under which the pet is tracked
     * @param known     matches an already remembered pet (otherwise new)
     * @param ambiguous several remembered pets fit equally well - the assignment is a guess
     */
    public record Resolution(String key, boolean known, boolean ambiguous) {
    }

    /** The key without item: name and skin */
    public static String baseKey(String name, boolean skin) {
        String upper = name == null ? "" : name.trim().toUpperCase(Locale.ROOT);
        return skin ? upper + "|*" : upper;
    }

    /** The full key. An empty item means: none */
    public static String key(String name, boolean skin, String item) {
        String base = baseKey(name, skin);
        String clean = item == null ? "" : item.trim();
        return clean.isEmpty() ? base : base + "|" + clean;
    }

    /**
     * A key in the fixed notation: the name in uppercase, the rest unchanged. A bare name
     * ("Ammonite", as older parts of the mod give it) becomes "AMMONITE".
     */
    public static String canon(String key) {
        if (key == null) return "";
        String text = key.trim();
        int bar = text.indexOf('|');
        if (bar < 0) return text.toUpperCase(Locale.ROOT);
        return text.substring(0, bar).toUpperCase(Locale.ROOT) + text.substring(bar);
    }

    public static String nameOf(String key) {
        String text = canon(key);
        int bar = text.indexOf('|');
        return bar < 0 ? text : text.substring(0, bar);
    }

    public static boolean skinOf(String key) {
        String text = canon(key);
        return text.contains("|*") && (text.endsWith("|*") || text.contains("|*|"));
    }

    /** The item in the key, or empty */
    public static String itemOf(String key) {
        String text = canon(key);
        int bar = text.indexOf('|');
        if (bar < 0) return "";
        String rest = text.substring(bar + 1);
        if (rest.equals("*")) return "";
        if (rest.startsWith("*|")) return rest.substring(2);
        return rest;
    }

    /** The same item? Compared ignoring upper/lower case; a prefix in front of it ("Poignant Lucky Clover") is the same item as without */
    public static boolean sameItem(String a, String b) {
        String x = norm(a);
        String y = norm(b);
        if (x.isEmpty() || y.isEmpty()) return false;
        if (x.equals(y)) return true;
        String longer = x.length() >= y.length() ? x : y;
        String shorter = x.length() >= y.length() ? y : x;
        return longer.endsWith(" " + shorter);
    }

    private static String norm(String text) {
        return text == null ? "" : text.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    /**
     * Which of the remembered pets is meant?
     *
     * @param known the remembered keys
     * @param item  the item as the source names it: null = the source says nothing about it (the chat line without
     *              hover text), empty = the source says that none is equipped
     */
    public static Resolution resolve(Collection<String> known, String name, boolean skin, String item) {
        String base = baseKey(name, skin);
        List<String> same = new ArrayList<>();
        for (String k : known) {
            String c = canon(k);
            if (baseKey(nameOf(c), skinOf(c)).equals(base)) same.add(c);
        }
        same.sort(String::compareTo);

        if (item == null) {
            if (same.isEmpty()) return new Resolution(base, false, false);
            // An entry without an item is often only a placeholder (the remembered image of the pet, an overflow without a pet item): if there
            // are pets with an item, only those count - otherwise a single pet with an item would already be ambiguous
            List<String> mitItem = new ArrayList<>();
            for (String k : same) if (!itemOf(k).isEmpty()) mitItem.add(k);
            List<String> pool = mitItem.isEmpty() ? same : mitItem;
            if (pool.size() == 1) return new Resolution(pool.get(0), true, false);
            // Several pets of this kind: without the item one cannot tell which. Then better show none than a wrong
            // item: the key without item, until the experience from the tab list names the pet (see PetBook)
            return new Resolution(base, true, true);
        }

        String clean = item.trim();
        if (clean.isEmpty()) return new Resolution(base, same.contains(base), false);
        for (String k : same) {
            String have = itemOf(k);
            if (!have.isEmpty() && sameItem(have, clean)) return new Resolution(k, true, false);
        }
        return new Resolution(base + "|" + clean, false, false);
    }

    /**
     * Is the jump from {@code before} to {@code after} a level-up that may be reported?
     * One to three levels are - more means: a different number, not a level-up.
     */
    public static boolean plausibleLevelUp(int before, int after) {
        return before > 0 && after > before && after - before <= MAX_LEVEL_STEP;
    }

    /**
     * Where the image is looked for: first exactly this pet, then name and skin without item (the item does not change
     * the image), for a pet without a skin lastly the bare name. A pet WITH a skin never falls back to the one without -
     * that was the bug.
     */
    public static List<String> iconKeys(String key) {
        String c = canon(key);
        List<String> out = new ArrayList<>(3);
        out.add(c);
        String base = baseKey(nameOf(c), skinOf(c));
        if (!out.contains(base)) out.add(base);
        return out;
    }
}
