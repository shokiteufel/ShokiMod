package com.shokiteufel.shokimod.chat;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/**
 * A chat line made of text with colour codes ("§a+1.2m"), with hover text and click - for everyone who does not live in the {@code chat} package. {@link StyledText} is
 * enclosed there; this here is the narrow public door (Corpse tracker, 2.7.4).
 */
public final class LegacyChat {

    private LegacyChat() {
    }

    /** The text with colour codes as a component */
    public static MutableComponent of(String legacy) {
        return StyledText.ofLegacy(legacy == null ? "" : legacy).toComponent();
    }

    /**
     * The text with colour codes, with a hover text and a command on click.
     *
     * @param hoverLegacy lines with colour codes, separated by {@code \n}; null without hover text
     * @param command     the command with slash ("/shoki corpsetracker"); null without click
     */
    public static MutableComponent of(String legacy, String hoverLegacy, String command) {
        StyledText text = StyledText.ofLegacy(legacy == null ? "" : legacy);
        ClickEvent click = command == null ? null : new ClickEvent.RunCommand(command);
        HoverEvent hover = hoverLegacy == null ? null : StyledText.hoverOf(hoverLegacy);
        return text.withEvents(click, hover).toComponent();
    }
}
