package com.shokiteufel.shokimod.chat;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat > SkyBlock XP in Chat: Whoever gets SkyBlock XP only sees it briefly in the action bar ("+7 SkyBlock XP (Kill Combo) (45/100)"). Here it is additionally
 * shown in chat, once per new state.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code SkyblockXPInChat}, {@code ActionBarStatsData}). The rule comes from there: The piece
 * "+N SkyBlock XP (source) (x/y)" is read from the action bar (the bar is resent every tick, the chat only gets the line if the piece differs from the last
 * one). The implementation is original work: Java, the pattern runs against the plain text of the bar, the colors of the piece come from the section the pattern
 * matched ({@link StyledText}), the name of the mod is at the front instead of SkyHanni's, and the state is forgotten on world change.
 *
 * <p>The entry point is the branch for the action bar in {@code NetworkHandler}: first the switch ({@code FeatureGate.skyblockXpInChat}), then an {@code indexOf} for
 * the words "SkyBlock XP", and only then is the bar read.
 */
public final class SkyblockXpInChat {

    private static final Pattern XP = Pattern.compile("\\+\\d+ SkyBlock XP \\([^()]+\\) \\(\\d+/\\d+\\)");

    /** The last piece sent (plain text) */
    private static String last = "";

    private SkyblockXpInChat() {
    }

    /** The action bar (as a component, with colors); writes the piece to chat if it is new */
    public static void onActionBar(Component bar) {
        String segment = next(StyledText.of(bar));
        if (segment != null) ChatFilters.say(line(segment));
    }

    /** The piece with color codes if the bar carries one that has not already been sent - otherwise null. Remembers what it returns */
    static String next(StyledText bar) {
        Matcher m = XP.matcher(bar.plain());
        if (!m.find()) return null;
        if (m.group().equals(last)) return null;
        last = m.group();
        return bar.legacy(m.start(), m.end());
    }

    /** The line in chat: the name of the mod, followed by the piece */
    static MutableComponent line(String legacySegment) {
        return Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA).append(StyledText.ofLegacy(legacySegment).toComponent());
    }

    /** New world: the remembered state no longer applies */
    public static void reset() {
        last = "";
    }
}
