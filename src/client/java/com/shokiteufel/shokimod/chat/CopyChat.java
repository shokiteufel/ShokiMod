package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.handler.MouseButtons;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Vector2f;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Chat > Copy Chat: A right-click on a chat line copies it to the clipboard; with Ctrl only the line under the pointer instead of the whole message.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code CopyChat}). The rule comes from there (right-click in the chat window; without a key the whole message, with Ctrl only
 * one line; the text without colour codes) and the way to the line under the pointer: The game enumerates the text pieces of the chat, and the line is the one whose
 * rectangle contains the pointer. The implementation is our own work: Java; the click comes from the event of the Fabric API ({@code ScreenMouseEvents.allowMouseClick}),
 * there is no mixin; the rectangle of the line is calculated here ourselves (position of the text calculated back through the chat's matrix).
 *
 * <p>Deviations: With Shift SkyHanni copies the message with the word replacements of its "Visual Words" ("Shwords"); those do not exist here, Shift copies
 * as without a key. SkyHanni's branch for the menu key (message with formatting) is missing too. The message "Copied ... to clipboard!" comes with the mod's name.
 */
public final class CopyChat {

    /** Height of a chat line in pixels (the font is nine high) */
    static final int LINE_HEIGHT = 9;

    private static Field trimmedMessages;
    private static boolean warned = false;

    private CopyChat() {
    }

    public static void register() {
        // A screen's events are created anew on every build (also after a resize): Register again every time
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof ChatScreen) ScreenMouseEvents.allowMouseClick(screen).register(CopyChat::onClick);
        });
    }

    private static boolean onClick(Screen screen, MouseButtonEvent click) {
        // The click always goes on: copying happens on the side
        if (!isCopyClick(click) || !FeatureGate.copyChat()) return true;
        try {
            copy(click.x(), click.y(), click.hasControlDown());
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                warned = true;
                ShokiMod.LOGGER.warn("[Chat] Copy Chat could not read the chat line under the pointer", e);
            }
        }
        return true;
    }

    /**
     * Only the right-click copies. On 26.3 that is not button 1 (there they are counted SDL style: left = 1, right = 3) - up to 2.5.18 there was a 1 here, and the
     * left-click copied, the right-click never. The button now comes from {@link MouseButtons}.
     */
    static boolean isCopyClick(MouseButtonEvent click) {
        return MouseButtons.isRight(click.button());
    }

    private static void copy(double mouseX, double mouseY, boolean oneLine) throws ReflectiveOperationException {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.getWindow() == null) return;
        ChatComponent chat = client.gui.hud.getChat();

        HoveredLine finder = new HoveredLine(client.font, mouseX, mouseY);
        chat.captureClickableText(finder, client.getWindow().getGuiScaledHeight(), 0, ChatComponent.DisplayMode.FOREGROUND);
        FormattedCharSequence hovered = finder.hovered();
        if (hovered == null) return;

        for (GuiMessage.Line line : trimmedLines(chat)) {
            if (line.content() != hovered) continue;
            String text = chooseText(line.parent().content().getString(), lineText(line.content()), oneLine);
            client.keyboardHandler.setClipboard(text);
            client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal("Copied " + (oneLine ? "line" : "message") + " to clipboard!").withStyle(ChatFormatting.GRAY)));
            return;
        }
    }

    /** What is copied: with Ctrl the line under the pointer, otherwise the whole message - both without colour codes */
    static String chooseText(String wholeMessage, String oneLine, boolean ctrl) {
        return withoutColourCodes(ctrl ? oneLine : wholeMessage);
    }

    /**
     * The text without the server's colour and formatting codes ("§e", "§l", "§r", also the sequence of a hex colour code "§x§1§2§3§4§5§6"). Hypixel sends the text with such
     * codes; {@code Component.getString()} returns them unchanged, and what is in the clipboard keeps them. When pasting into the chat, the game takes
     * the "§" out, and the letters and digits after it remain ("f eMONTHLY 6MVP6++" instead of "MONTHLY MVP++") - up to 2.6.0 the whole message was copied like this.
     * The line with Ctrl was never affected by this (its characters come from the rendering, in which the codes have already been evaluated).
     */
    static String withoutColourCodes(String text) {
        return text == null ? "" : text.replaceAll("(?s)§.?", "");
    }

    /** The text of a chat line, without styles and colour codes */
    static String lineText(FormattedCharSequence line) {
        StringBuilder out = new StringBuilder();
        line.accept((position, style, codePoint) -> {
            out.appendCodePoint(codePoint);
            return true;
        });
        return out.toString();
    }

    /**
     * Is the point within the rectangle of a text? The text is in the coordinates the chat assigns (after its matrix: size of the chat, indentation); the
     * matrix calculates the window's point back to there.
     *
     * @param pose   the matrix with which the text gets onto the screen
     * @param left   left edge of the text
     * @param top    top edge of the text
     * @param mouseX pointer in the window's picture
     */
    static boolean hit(Matrix3x2fc pose, float left, float top, float width, float height, double mouseX, double mouseY) {
        Matrix3x2f inverse = pose.invert(new Matrix3x2f());
        Vector2f local = inverse.transformPosition((float) mouseX, (float) mouseY, new Vector2f());
        return local.x >= left && local.x < left + width && local.y >= top && local.y < top + height;
    }

    /** The lines of the chat, after splitting to the width (private field {@code trimmedMessages}; the names are Mojang's) */
    @SuppressWarnings("unchecked")
    private static List<GuiMessage.Line> trimmedLines(ChatComponent chat) throws ReflectiveOperationException {
        if (trimmedMessages == null) {
            Field field = ChatComponent.class.getDeclaredField("trimmedMessages");
            field.setAccessible(true);
            trimmedMessages = field;
        }
        return (List<GuiMessage.Line>) trimmedMessages.get(chat);
    }

    /** Collects the text pieces the chat reports and remembers the one whose rectangle contains the pointer */
    private static final class HoveredLine implements ActiveTextCollector {
        private final Font font;
        private final double mouseX;
        private final double mouseY;
        private Parameters parameters = new Parameters(new Matrix3x2f());
        private FormattedCharSequence hovered;

        HoveredLine(Font font, double mouseX, double mouseY) {
            this.font = font;
            this.mouseX = mouseX;
            this.mouseY = mouseY;
        }

        FormattedCharSequence hovered() {
            return hovered;
        }

        @Override
        public Parameters defaultParameters() {
            return parameters;
        }

        @Override
        public void defaultParameters(Parameters newParameters) {
            parameters = newParameters;
        }

        @Override
        public void accept(TextAlignment alignment, int anchorX, int y, Parameters params, FormattedCharSequence text) {
            int left = alignment.calculateLeft(anchorX, font, text);
            if (hit(params.pose(), left, y, font.width(text), LINE_HEIGHT, mouseX, mouseY)) hovered = text;
        }

        @Override
        public void acceptScrolling(Component message, int centerX, int left, int right, int top, int bottom, Parameters params) {
            // The chat does not scroll any text
        }
    }
}
