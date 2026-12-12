package com.shokiteufel.shokimod.chat;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/**
 * Chat (part 4) > Translator > Translate On Click: makes a chat line clickable. The click runs {@code /shoki translateline <number>}, the hover text
 * says "Click to translate!".
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code TranslatorCommand.replaceChatComponent}): There a player's line gets the click and the text "Click to
 * translate!". The implementation is original work: Java; the command names a number ({@link TranslateLines}) instead of the text, and a line that already carries its own
 * click (another feature, a link) stays as it is - nothing is overwritten here.
 */
final class TranslateOnClick {

    /** The command of the click, without number */
    static final String COMMAND = "/shoki translateline ";

    private TranslateOnClick() {
    }

    /** The command that translates the line with this number */
    static String commandFor(int id) {
        return COMMAND + id;
    }

    /**
     * The line with the click on every piece. A piece that already has a hover text keeps it.
     *
     * @return the new line, or null if the line already carries a click
     */
    static StyledText wrap(StyledText line, int id) {
        if (line.isEmpty() || line.firstClick() != null) return null;
        ClickEvent click = new ClickEvent.RunCommand(commandFor(id));
        HoverEvent hover = new HoverEvent.ShowText(Component.literal("Click to translate!").withStyle(ChatFormatting.AQUA));
        return line.restyled(style -> {
            net.minecraft.network.chat.Style s = style.withClickEvent(click);
            return style.getHoverEvent() == null ? s.withHoverEvent(hover) : s;
        });
    }
}
