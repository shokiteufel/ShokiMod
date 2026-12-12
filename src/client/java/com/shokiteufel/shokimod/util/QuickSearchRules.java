package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.SearchOverlayRules.Place;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Inventory > Quick search: the rules for the buttons above the Bazaar and Auction House window - pure, without Minecraft types.
 *
 * <p>The user's request (5.12.): "above the window up to 6 buttons that you can label yourself to search quickly - with autocompletion like in the new item search -
 * and the button should take over the icon of the item"; an empty slot shows a "+". Each place (Bazaar, Auction House) has its own list with at most {@link #MAX_BUTTONS} names:
 * a name that is in the Bazaar does not exist in the Auction House.
 *
 * <p>The list has no gaps: first come the buttons with names, after them - as long as there is room - a "+" for adding ({@link #shown}). If you delete one, the rest move up.
 */
public final class QuickSearchRules {

    /** A place has at most this many buttons */
    public static final int MAX_BUTTONS = 6;
    /** Nothing longer is a name one would store here; the limit protects the command made from it */
    public static final int MAX_NAME = 40;
    /** Edge length of a button in GUI points (as large as a slot in the window) */
    public static final int SIZE = 18;
    /** Spacing between two buttons */
    public static final int GAP = 2;

    /** Between the buttons and the top edge of the window */
    static final int GAP_ABOVE = 2;
    /** Between the column of buttons and the left edge of the window (when there is no room above the window) */
    static final int GAP_SIDE = 4;
    /** This close a button comes to the edge of the screen */
    static final int MARGIN = 2;

    /** The top left corner of a button on the screen */
    public record Spot(int x, int y) {
    }

    private QuickSearchRules() {
    }

    // ------------------------------------------------------------------ Names

    /** A name as it is stored and searched: without color codes, without control characters, whitespace collapsed to one space, no longer than {@link #MAX_NAME}; "" for nothing */
    public static String cleanName(String name) {
        if (name == null) return "";
        String text = name.replaceAll("§.", "").replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
        if (text.length() > MAX_NAME) text = text.substring(0, MAX_NAME).trim();
        return text;
    }

    private static boolean contains(List<String> names, String clean) {
        for (String name : names) if (name.equalsIgnoreCase(clean)) return true;
        return false;
    }

    /** The list as it is allowed to be: cleaned, without empty entries and without duplicates (upper and lower case ignored, the first spelling applies), at most {@link #MAX_BUTTONS}; a new list, never null */
    public static List<String> normalize(List<String> names) {
        List<String> out = new ArrayList<>();
        if (names == null) return out;
        for (String name : names) {
            String clean = cleanName(name);
            if (clean.isEmpty() || contains(out, clean)) continue;
            out.add(clean);
            if (out.size() >= MAX_BUTTONS) break;
        }
        return out;
    }

    /** Append a name at the end. An empty name, one already present and a full list change nothing */
    public static List<String> add(List<String> names, String name) {
        List<String> list = normalize(names);
        String clean = cleanName(name);
        if (clean.isEmpty() || list.size() >= MAX_BUTTONS || contains(list, clean)) return list;
        list.add(clean);
        return list;
    }

    /**
     * Replace the name at this position. An empty name deletes the button; a name that another button already carries changes nothing; neither does a position outside the list.
     */
    public static List<String> replace(List<String> names, int index, String name) {
        List<String> list = normalize(names);
        if (index < 0 || index >= list.size()) return list;
        String clean = cleanName(name);
        if (clean.isEmpty()) {
            list.remove(index);
            return list;
        }
        for (int i = 0; i < list.size(); i++) {
            if (i != index && list.get(i).equalsIgnoreCase(clean)) return list;
        }
        list.set(index, clean);
        return list;
    }

    /** Delete the button at this position; the ones behind it move up. A position outside the list changes nothing */
    public static List<String> remove(List<String> names, int index) {
        List<String> list = normalize(names);
        if (index >= 0 && index < list.size()) list.remove(index);
        return list;
    }

    /** How many buttons are visible: those with names and a "+" after them, as long as there is still room */
    public static int shown(int filled) {
        return Math.min(MAX_BUTTONS, Math.max(0, filled) + 1);
    }

    // ------------------------------------------------------------------ Search

    /** The command (without slash) for a name: {@code bz <Name>} in the Bazaar, {@code ahs <Name>} in the Auction House; null where there is no name */
    public static String commandFor(Place place, String name) {
        String clean = cleanName(name);
        if (clean.isEmpty() || place == null) return null;
        return (place == Place.BAZAAR ? "bz " : "ahs ") + clean;
    }

    /** The letter on a button whose item the list does not know: the first letter or the first digit, uppercase; "?" where there is none */
    public static String letterOf(String name) {
        String clean = cleanName(name);
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if (Character.isLetterOrDigit(c)) return String.valueOf(c).toUpperCase(Locale.ROOT);
        }
        return "?";
    }

    // ------------------------------------------------------------------ Position

    /**
     * Where the buttons are: in a row above the window, flush with its left edge - this way every button stays in its place, even when one is added. If there is
     * no room above the window (the screen is too small or the GUI too large), they are in a column to the left of the window, aligned with its top edge.
     *
     * @param leftPos      left edge of the window
     * @param topPos       top edge of the window
     * @param screenWidth  width of the screen in GUI points
     * @param screenHeight height of the screen in GUI points
     * @param count        how many buttons ({@link #shown})
     * @return the corners of the buttons, the first one first; empty if {@code count <= 0}
     */
    public static List<Spot> layout(int leftPos, int topPos, int screenWidth, int screenHeight, int count) {
        List<Spot> spots = new ArrayList<>();
        if (count <= 0) return spots;
        int length = count * SIZE + (count - 1) * GAP;
        if (topPos >= SIZE + GAP_ABOVE + MARGIN) {
            int x = Math.max(MARGIN, Math.min(leftPos, screenWidth - length - MARGIN));
            int y = topPos - GAP_ABOVE - SIZE;
            for (int i = 0; i < count; i++) spots.add(new Spot(x + i * (SIZE + GAP), y));
        } else {
            int x = Math.max(MARGIN, leftPos - GAP_SIDE - SIZE);
            int y = Math.max(MARGIN, Math.min(topPos, screenHeight - length - MARGIN));
            for (int i = 0; i < count; i++) spots.add(new Spot(x, y + i * (SIZE + GAP)));
        }
        return spots;
    }
}
