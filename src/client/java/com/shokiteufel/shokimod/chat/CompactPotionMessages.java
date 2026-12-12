package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.ChatTabCategory;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat > Compact Potion Messages: "BUFF! You were splashed by Name with Speed IV! Press TAB or type /effects to view your active effects!" becomes
 * "Potion Effect! Speed IV by Name" - a short line, optionally with a click that opens /effects.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code CompactSplashPotionMessage}). The rule comes from there: The six messages (splashed by someone,
 * received yourself, splashed yourself - each with the hint about TAB and /effects, and the three lines of the Poisoned Candy without it) are read and replaced with
 * "Potion Effect! <effect>", for another player's splash with "by <Name>"; the click leads to /effects. The implementation is our own work: Java, patterns
 * for the line without colour codes; the colours of effect and name come from the section the pattern matched, not from a pattern with codes.
 */
final class CompactPotionMessages {

    private static final String TAIL = "! Press TAB or type /effects to view your active effects!";

    private record Variant(Pattern pattern, boolean byPlayer) {
    }

    private static final Variant[] VARIANTS = {
            new Variant(Pattern.compile("BUFF! You were splashed by (?<player>.*) with (?<effect>.*)" + TAIL), true),
            new Variant(Pattern.compile("BUFF! You have gained (?<effect>.*)" + TAIL), false),
            new Variant(Pattern.compile("BUFF! You splashed yourself with (?<effect>.*)" + TAIL), false),
            // For the Poisoned Candy Hypixel writes a different message without the hint; the effect pattern is fixed here so that it matches nothing else
            new Variant(Pattern.compile("BUFF! You have gained (?<effect>Poisoned Candy I)!"), false),
            new Variant(Pattern.compile("BUFF! You splashed yourself with (?<effect>Poisoned Candy I)!"), false),
            new Variant(Pattern.compile("BUFF! You were splashed by (?<player>.*) with (?<effect>Poisoned Candy I)!"), true),
    };

    private CompactPotionMessages() {
    }

    /** The short line, or null if the line is none of these messages */
    static ChatVerdict line(Incoming in, ChatTabCategory t) {
        // All six start like this: the cheap look before the patterns
        if (!in.plain.startsWith("BUFF! ")) return null;
        for (Variant v : VARIANTS) {
            Matcher m = v.pattern().matcher(in.plain);
            if (!m.matches()) continue;
            StyledText styled = in.styled();
            String effect = styled.legacy(m.start("effect"), m.end("effect"));
            String by = v.byPlayer() ? " §aby " + styled.legacy(m.start("player"), m.end("player")) : "";
            String text = "§a§lPotion Effect! §r" + effect + by;
            boolean click = t.compactPotion != null && t.compactPotion.clickableChatMessage;
            return click
                    ? ChatVerdict.replace(new ChatVerdict.Line(text, "/effects", "§eClick to view your potion effects."))
                    : ChatVerdict.replace(text);
        }
        return null;
    }
}
