package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.ChatFilterTypesCategory;
import com.shokiteufel.shokimod.util.EivFormat;

import java.util.HashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat Filter Types > Stash Messages: the four lines of the stash warning ("You have 226 materials stashed away!", "This totals 3 types", "CLICK HERE
 * to pick them up!") become one line with a click: "You have 226 materials in stash, totalling 3 types. Click to pickup your stash!".
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code StashCompact}). The rules come from there: The lines are read and hidden, the short line
 * comes with the line with the click; it is dropped if the amount is below the threshold or the same state has already been reported ("Hide Dupe
 * Warnings", reset per world); the line "One or more items didn't fit ..." is dropped on request; after the line with the click, the next line
 * is dropped if it is empty. The implementation is original work: Java, patterns for the line without color codes. Unlike SkyHanni, there is no subsequent
 * deletion of lines already shown: The two empty lines BEFORE the warning stay (there is the "Empty" switch for that).
 */
final class StashFilter {

    private static final Pattern COUNT = Pattern.compile(" *You have ([\\d,]+) (item|material)s? stashed away!.*");
    private static final Pattern TYPES = Pattern.compile(" *\\(This totals ([\\d,]+) types? of (item|material)s? stashed!\\).*");
    private static final Pattern PICKUP = Pattern.compile(" *>>> CLICK HERE to pick (?:them|it) up! <<<.*");
    private static final Pattern ADDED = Pattern.compile(
            "One or more (?:item|material)s? didn't fit in your inventory and were added to your (?:item|material) stash! Click here to pick them up!");

    /** A reported state: how many, and whether "item" or "material"; plus how many types there are */
    static final class Stand {
        final int count;
        final String type;
        Integer types;

        Stand(int count, String type) {
            this.count = count;
            this.type = type;
        }

        /** Two states are equal with the same amount and kind - the number of types does not count (as in SkyHanni) */
        boolean same(Stand other) {
            return other != null && count == other.count && type.equals(other.type);
        }
    }

    private final HashMap<String, Stand> current = new HashMap<>();
    private final HashMap<String, Stand> last = new HashMap<>();
    private String currentType = null;
    private boolean hideNextIfEmpty = false;

    /** New world: the states no longer apply (on request, otherwise "last" stays) */
    void worldChanged(boolean forgetReported) {
        current.clear();
        currentType = null;
        hideNextIfEmpty = false;
        if (forgetReported) last.clear();
    }

    /** One line; null means the filter has nothing to say about it */
    ChatVerdict line(String line, ChatFilterTypesCategory c) {
        // The line after the line with the click: if it is empty, it goes too. Only the next one, never a later one
        if (hideNextIfEmpty) {
            hideNextIfEmpty = false;
            if (line.isBlank()) return ChatVerdict.HIDE;
        }
        // Three of the four lines contain "stash", the one with the click ">>> CLICK HERE"
        if (line.indexOf("stash") < 0 && line.indexOf(">>> CLICK HERE") < 0) return null;

        Matcher m = COUNT.matcher(line);
        if (m.matches()) {
            Stand stand = new Stand(parse(m.group(1)), m.group(2));
            currentType = stand.type;
            current.put(stand.type, stand);
            return ChatVerdict.HIDE;
        }
        m = TYPES.matcher(line);
        if (m.matches()) {
            currentType = m.group(2);
            Stand stand = current.get(currentType);
            if (stand != null) stand.types = parse(m.group(1));
            return ChatVerdict.HIDE;
        }
        if (PICKUP.matcher(line).matches()) {
            hideNextIfEmpty = true;
            return pickupLine(c);
        }
        if (c.stashHideAdded && ADDED.matcher(line).matches()) {
            hideNextIfEmpty = true;
            return ChatVerdict.HIDE;
        }
        return null;
    }

    /** The line with the click: it goes itself, and the short line takes its place (if the state deserves it) */
    private ChatVerdict pickupLine(ChatFilterTypesCategory c) {
        if (currentType == null) return ChatVerdict.HIDE;
        Stand stand = current.get(currentType);
        if (stand == null) return ChatVerdict.HIDE;
        if (stand.count <= c.stashHideLow) return ChatVerdict.HIDE;
        if (c.stashHideDupes && stand.same(last.get(currentType))) return ChatVerdict.HIDE;

        current.remove(currentType);
        last.put(currentType, stand);
        return ChatVerdict.replace(compactLine(stand, c));
    }

    /** The short line, in the colors of the kind (items yellow, materials turquoise), with click and hover text */
    static ChatVerdict.Line compactLine(Stand stand, ChatFilterTypesCategory c) {
        boolean item = stand.type.equals("item");
        String main = item ? "§e" : "§b";
        String accent = item ? "§6" : "§3";
        String extra = stand.types == null ? "" : ", " + main + "totalling " + accent + stand.types + " " + plural(stand.types, "type") + main;
        String action = c.stashUseViewStash ? "view" : "pickup";
        String text = main + "You have " + accent + EivFormat.shortFormat(stand.count) + " " + main + plural(stand.count, stand.type) + " in stash" + extra
                + ". " + main + "Click to " + accent + action + " " + main + "your stash!";
        String command = c.stashUseViewStash ? "/viewstash " + stand.type : "/pickupstash";
        return new ChatVerdict.Line(text, command, "§eClick to " + action + " your " + stand.type + " stash!");
    }

    private static String plural(int amount, String word) {
        return amount == 1 ? word : word + "s";
    }

    private static int parse(String digits) {
        try {
            return Integer.parseInt(digits.replace(",", ""));
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }
}
