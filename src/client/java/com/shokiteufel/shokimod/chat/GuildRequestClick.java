package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guild / Party > Party > Guild request profile: a click on "[MVP+] Name has requested to join the Guild!" runs {@code /pv Name}.
 *
 * Hypixel sends the request as ONE message with four lines (rule, request, "Click here to accept or type /guild accept Name!", rule). Only the request line gets the new click and
 * hover text; the others keep Hypixel's, so "Click here to accept" still accepts.
 */
public final class GuildRequestClick {

    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    /** The request line and, right below it, the line with the command - both have to name the same player */
    private static final Pattern REQUEST = Pattern.compile(
            "^((?:\\[[^\\]\\n]+\\] )?(\\w{1,16}) has requested to join the Guild!)[ \\r]*\\n[^\\n]*/guild accept \\2!", Pattern.MULTILINE);
    private static final String HOVER = "Click to open the profile of ";

    private GuildRequestClick() {
    }

    /** The message as it is shown: with the switch off, or if it is no guild request, the same component */
    public static Component apply(Component message) {
        return ModConfig.INSTANCE.guild.party.guildRequestProfile ? rewrite(message) : message;
    }

    /** Pure: the request with the click on its first line, every other message unchanged */
    static Component rewrite(Component message) {
        // Cheap first: this runs for every chat line
        if (!COLOUR_CODE.matcher(message.getString()).replaceAll("").contains("has requested to join the Guild!")) return message;
        StyledText line = StyledText.of(message);
        Matcher m = REQUEST.matcher(line.plain());
        if (!m.find()) return message;
        String name = m.group(2);
        StyledText request = line.slice(m.start(1), m.end(1)).withEvents(
                new ClickEvent.RunCommand("/pv " + name),
                new HoverEvent.ShowText(Component.literal(HOVER + name).withStyle(ChatFormatting.YELLOW)));
        return line.replace(m.start(1), m.end(1), request).toComponent();
    }

    /** Is this the click set here? Then the Chat name menu leaves it alone: one click opens the profile */
    public static boolean isOwn(Style style) {
        return style != null && style.getHoverEvent() instanceof HoverEvent.ShowText show && show.value().getString().startsWith(HOVER);
    }
}
