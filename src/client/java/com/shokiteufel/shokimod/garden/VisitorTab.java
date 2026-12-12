package com.shokiteufel.shokimod.garden;

import com.shokiteufel.shokimod.scanner.TabText;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The visitor names in the "Visitors: (n)" widget of the tab list.
 *
 * Source of the idea: SkyHanni (LGPL-2.1, {@code VisitorApi.visitorsInTabList}, {@code TabWidget.VISITORS}). The rule comes from there: the line "Visitors: (3)"
 * is followed by that many lines with one name each. The implementation is our own work: Java, what is read is the text without colour codes that the mod already has from the tab list.
 *
 * <p>The header line alone does not tell where the names end (since 2.6.14): if it says more than the number of visitors listed below it, the next lines of the list just
 * continue - and those are players ("[592] Name"), the header of the next widget ("Players (12)") and Hypixel's filler lines. Up to 2.6.13 they all ended up as
 * "new visitors" in the shopping list. Now every line that cannot be a visitor name ends the reading: a colon ("Next Visitor: ..."), a level in
 * brackets (a player) and a number in parentheses at the end (a header line). The filler lines that only show their raw profile name are already taken out by the
 * {@code TabListScanner} ({@link TabText#isBareProfileName}); they arrive here as an empty line.
 */
public final class VisitorTab {

    private static final Pattern HEADER = Pattern.compile("^Visitors: \\((\\d+)\\)$");
    /** "[592] SchiggyMobil" - the level in brackets: a player, never a visitor */
    private static final Pattern PLAYER = Pattern.compile("\\[[\\d,]+]");
    /** "Players (12)" - the header line of a widget without a colon */
    private static final Pattern WIDGET_HEAD = Pattern.compile(".*\\(\\d+\\)$");

    /**
     * What the tab list says about the visitors.
     *
     * @param found whether the widget is in the list (otherwise nothing is known and the book must not be emptied)
     * @param count the number in the header line "Visitors: (n)"
     * @param names the names, in the order of the list
     * @param stop  the line that ended the reading because it cannot be a visitor name (for the log); null if all names of the header line were read or
     *              the list was over
     */
    public record Result(boolean found, int count, List<String> names, String stop) {

        /** Are there as many names as the header line says? Only then may a missing name count as gone (the list can be halfway through being built) */
        public boolean complete() {
            return found && names.size() == count;
        }
    }

    private VisitorTab() {
    }

    /** Can this line (trimmed, not empty) be a visitor's name? */
    static boolean looksLikeName(String line) {
        // A name has no colon; that is where the next widget or "Next Visitor:" begins
        if (line.indexOf(':') >= 0) return false;
        // Only a player has a level in brackets
        if (PLAYER.matcher(line).find()) return false;
        // A widget's header line has a number in parentheses at the end
        return !WIDGET_HEAD.matcher(line).matches();
    }

    /** Search the lines of the tab list (without colour codes, trimmed) for the visitor widget */
    public static Result read(List<String> lines) {
        List<String> names = new ArrayList<>();
        if (lines == null) return new Result(false, 0, names, null);
        for (int i = 0; i < lines.size(); i++) {
            String header = TabText.tidy(lines.get(i));
            Matcher m = HEADER.matcher(header);
            if (!m.matches()) continue;
            int count = Integer.parseInt(m.group(1));
            int remaining = count;
            String stop = null;
            for (int j = i + 1; j < lines.size() && remaining > 0; j++) {
                String line = TabText.tidy(lines.get(j));
                // An empty line is not part of the list, but does not count as a visitor (Hypixel's filler lines arrive this way too)
                if (line.isEmpty()) continue;
                if (!looksLikeName(line)) {
                    stop = line;
                    break;
                }
                names.add(line);
                remaining--;
            }
            return new Result(true, count, names, stop);
        }
        return new Result(false, 0, names, null);
    }
}
