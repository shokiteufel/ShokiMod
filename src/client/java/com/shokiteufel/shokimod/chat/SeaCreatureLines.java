package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.CompactDoubleHookPosition;
import com.shokiteufel.shokimod.data.ModConfig.FishingCategory;
import com.shokiteufel.shokimod.util.SeaCreatures;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.TextColor;

import java.util.regex.Pattern;

/**
 * Fishing > Shorten Fishing Message and Compact Double Hook: the two chat lines with which Hypixel reports a catch.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code SeaCreatureManager}). From there comes the rule: with a Double Hook the line "It's a Double Hook! Woot woot!" comes
 * BEFORE the line of the sea creature. With "Compact Double Hook" it is hidden and the time is remembered; the next catch line of a sea creature
 * within 100 milliseconds gets "DOUBLE HOOK! " in bold yellow before it (Left) or " DOUBLE HOOK!" after it (Right). "Shorten Fishing Message" replaces the
 * catch line with "You caught a/an <Name>!" (blue, the name in the colour of the sea creature; a or an according to the first letter). The remembered time is forgotten after
 * a catch line, not already at a line that is none (in between come lines like those of the Auto Pet rule or a Thunder Bottle).
 *
 * The implementation is our own work: Java, the lines of the sea creatures are already in {@link SeaCreatures} (the sentence for each catch, from Feesh; SkyHanni's table is
 * in its repo and does not exist here), the colour of the name is the rarity colour of that table, all patterns run against the plain text of the line, the new line
 * is built piece by piece ({@link StyledText}), the clock is that of the chat path. Two deviations from SkyHanni: a name with "The" in front ("The Loch Emperor") gets
 * no article ("You caught The Loch Emperor!" instead of "a The Loch Emperor"), and the Double Hook line is only remembered if Compact Double Hook is on.
 */
final class SeaCreatureLines {

    /** This long after the Double Hook line a catch line still belongs to the Double Hook */
    static final long DOUBLE_HOOK_WINDOW_MS = 100L;

    private static final Pattern DOUBLE_HOOK = Pattern.compile("It's a Double Hook!(?: Woot woot!)?");
    private static final String BEFORE = "§e§lDOUBLE HOOK! ";
    private static final String AFTER = " §e§lDOUBLE HOOK!";
    /** No Double Hook remembered (lies further back than any time window) */
    private static final long NONE = Long.MIN_VALUE / 2;

    private long doubleHookAt = NONE;

    /** New world: a remembered Double Hook no longer applies */
    void reset() {
        doubleHookAt = NONE;
    }

    /** Is a Double Hook remembered that still belongs to the line arriving at time {@code now}? */
    boolean doubleHookRecent(long now) {
        long since = now - doubleHookAt;
        return since >= 0L && since <= DOUBLE_HOOK_WINDOW_MS;
    }

    /**
     * First stage: the line "It's a Double Hook!" - with "Compact Double Hook" hide it and remember the time. Null means the line is not one, or the
     * switch is off (then it stays, and nothing is remembered).
     */
    ChatVerdict doubleHookLine(Incoming in, FishingCategory f, long now) {
        if (!f.compactDoubleHook) return null;
        if (!DOUBLE_HOOK.matcher(in.plain.strip()).matches()) return null;
        doubleHookAt = now;
        return ChatVerdict.HIDE;
    }

    /**
     * Second stage: the catch line of a sea creature, shortened and/or with the Double Hook addition. Null means the line stays as it is (not a catch line
     * or nothing to change).
     */
    StyledText catchLine(StyledText cur, FishingCategory f, long now) {
        SeaCreatures.Creature creature = SeaCreatures.caughtIn(cur.plain().strip());
        if (creature == null) return null;
        boolean doubleHook = f.compactDoubleHook && doubleHookRecent(now);
        // After a catch line the time is forgotten; at a line that is none (return above) it remains
        doubleHookAt = NONE;

        StyledText edited = cur;
        if (f.shortenFishingMessage) edited = StyledText.ofLegacy(shortLine(creature));
        if (doubleHook) {
            edited = f.compactDoubleHookPosition == CompactDoubleHookPosition.RIGHT
                    ? edited.append(StyledText.ofLegacy(AFTER))
                    : StyledText.ofLegacy(BEFORE).append(edited);
        }
        return edited == cur ? null : edited;
    }

    /** "You caught a Squid!" with colour codes: blue, the name in the colour of the sea creature */
    static String shortLine(SeaCreatures.Creature creature) {
        String name = creature.name();
        String code = legacyCodeOf(creature.colour());
        return "§9You caught " + articleOf(name) + (code == null ? "§f" : code) + name + "§9!";
    }

    /** "a ", "an " or, for a name with "The" in front, nothing - each with the space after it */
    static String articleOf(String name) {
        if (name == null || name.isEmpty() || name.regionMatches(true, 0, "The ", 0, 4)) return "";
        return "aeiouAEIOU".indexOf(name.charAt(0)) >= 0 ? "an " : "a ";
    }

    /** The colour code ({@code "§6"}) for one of the sixteen colours (RGB), or null if it is none of them */
    static String legacyCodeOf(int rgb) {
        for (ChatFormatting f : ChatFormatting.values()) {
            TextColor legacy = TextColor.fromLegacyFormat(f);
            if (legacy != null && legacy.getValue() == (rgb & 0xFFFFFF)) return f.toString();
        }
        return null;
    }
}
