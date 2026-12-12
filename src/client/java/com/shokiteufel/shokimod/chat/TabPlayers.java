package com.shokiteufel.shokimod.chat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat (part 4) > Player Messages > Part Order: what the tab list knows about the players that the chat line does not say - whether someone plays Ironman (the symbol
 * {@code ♲} after the name) and, on the Crimson Isle, which faction they belong to (Barbarian {@code ⚒}, Mage {@code ቾ}).
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code AdvancedPlayerList}: {@code levelPattern}, {@code readPlayerData}, {@code CrimsonIsleFaction}). The rule
 * (a line with {@code [level] Name ...}, without "SB Level"), the position of the name (the word after the level, the one after next for a rank in brackets) and the
 * symbols come from there. The implementation is original work: Java, what is read is the plain text of the lines that {@code TabListScanner} already holds.
 *
 * <p>Not built: the bingo rank symbol (part "Bingo Level"). SkyHanni reads the symbols and their ranks from a file of its repo ({@code BingoRanks}) that is not
 * in the source code.
 */
public final class TabPlayers {

    /** The faction on the Crimson Isle */
    public enum Faction { NONE, BARBARIAN, MAGE }

    /** What is known about a player */
    public record Extra(boolean ironman, Faction faction) {
    }

    /** "[290] Skirtwearer ꀾ♲" - the level in brackets, then the rest; the line "SB Level: [419] ..." is not a player line */
    private static final Pattern LEVEL_LINE = Pattern.compile("^(?!SB Level).*\\[([\\d,]+)] (.*)$");

    private TabPlayers() {
    }

    /**
     * Reads the lines of the tab list (without color codes).
     *
     * @param lines       the lines
     * @param crimsonIsle whether you are on the Crimson Isle (only there are there factions)
     * @return per player name, what the list says about them; empty if there is nothing
     */
    public static Map<String, Extra> read(List<String> lines, boolean crimsonIsle) {
        if (lines == null || lines.isEmpty()) return Map.of();
        Map<String, Extra> out = new HashMap<>();
        for (String line : lines) {
            if (line == null) continue;
            Matcher m = LEVEL_LINE.matcher(line);
            if (!m.matches()) continue;
            String[] words = m.group(2).split(" ");
            // A rank in brackets comes before the name: the name is then the next word
            int index = m.group(2).contains("[") ? 1 : 0;
            if (index >= words.length) continue;
            String name = words[index];
            if (name.isEmpty()) continue;
            StringBuilder suffix = new StringBuilder();
            for (int i = index + 1; i < words.length; i++) suffix.append(words[i]).append(' ');
            boolean ironman = suffix.indexOf("♲") >= 0;
            Faction faction = Faction.NONE;
            if (crimsonIsle) {
                if (line.contains("⚒")) faction = Faction.BARBARIAN;
                else if (line.contains("ቾ")) faction = Faction.MAGE;
            }
            out.put(name, new Extra(ironman, faction));
        }
        return out;
    }

    /**
     * The player name from the name of a chat line ("[MVP+] lrg89" or "lrg89"): With more than one word the second, otherwise the first; an {@code 's} is dropped.
     */
    public static String nameOf(String author) {
        String[] split = author.trim().split(" ");
        String word = split.length > 1 ? split[1] : split[0];
        return word.endsWith("'s") ? word.substring(0, word.length() - 2) : word;
    }
}
