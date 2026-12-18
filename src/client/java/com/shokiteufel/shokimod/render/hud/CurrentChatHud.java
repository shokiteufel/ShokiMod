package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.chat.CurrentChatDisplay;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;

import net.minecraft.client.Minecraft;

/**
 * The panel for Chat > Current Chat Display: "Chat: Party (3 members)".
 *
 * Origin of the idea: SkyHanni ("Current Chat Display"). It is shown in SkyBlock while the chat is open and two seconds after, as soon as the mod has read which
 * chat you are in; in the HUD editor ({@code /shoki hud}) always, with an example, so that it can be positioned.
 *
 * <p>Location: the default is, as with SkyHanni, just above the chat input ("Current Chat Display Free Position" off): on the left at the edge of the chat, with two pixels of space above the
 * input field. The game's field begins {@value #INPUT_HEIGHT} pixels above the bottom edge of the screen; so the calculation depends on the height of the screen
 * (in game pixels), not on a fixed fraction - that would be a different place at every resolution and scaling. With "Free Position" on, the panel's position
 * from the HUD editor applies. (The setting is named this way round because every switch of this group is off by default.)
 */
public final class CurrentChatHud {

    static final String SAMPLE = "§aChat: §eAll";

    /** The chat's input field begins this far above the bottom edge of the screen ({@code height - 14}, as in {@code ChatScreen}) */
    static final int INPUT_HEIGHT = 14;
    /** Space between the panel and the input field */
    static final int GAP = 2;
    /** The left edge of the chat: the text of the chat lines starts at four pixels */
    static final int LEFT_EDGE = 4;

    private CurrentChatHud() {
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.chatTab.currentChatDisplay) return false;
        // In the chat bar: the input line says it, the box is not needed (unless it has a place of its own)
        if (ModConfig.INSTANCE.chatTab.currentChatInBar && !ModConfig.INSTANCE.chatTab.currentChatFreePosition) return false;
        return HudEditorScreen.isOpen() || CurrentChatDisplay.visibleNow();
    }

    public static HudPanel build() {
        String line = CurrentChatDisplay.line();
        if (line.isEmpty() && HudEditorScreen.isOpen()) line = SAMPLE;
        HudPanel panel = new HudPanel();
        if (!line.isEmpty()) panel.line(line, HudColours.WHITE);
        return panel;
    }

    // ------------------------------------------------------------------ Location

    /**
     * The left edge as a fraction of the screen width: (default) at the edge of the chat, with "Free Position" from the setting. If there is no window yet (a call before
     * the game has started, or a test), the setting applies.
     */
    public static float x() {
        ModConfig.ChatTabCategory c = ModConfig.INSTANCE.chatTab;
        int width = c.currentChatFreePosition ? 0 : guiWidth();
        return width > 0 ? anchoredX(width) : c.currentChatHudX;
    }

    /** The top edge as a fraction of the screen height: (default) such that the panel sits on top of the input field, with "Free Position" from the setting */
    public static float y() {
        ModConfig.ChatTabCategory c = ModConfig.INSTANCE.chatTab;
        int height = c.currentChatFreePosition ? 0 : guiHeight();
        return height > 0 ? anchoredY(height, boxHeight(c.currentChatHudScale)) : c.currentChatHudY;
    }

    private static int guiWidth() {
        Minecraft client = Minecraft.getInstance();
        return client == null || client.getWindow() == null ? 0 : client.getWindow().getGuiScaledWidth();
    }

    private static int guiHeight() {
        Minecraft client = Minecraft.getInstance();
        return client == null || client.getWindow() == null ? 0 : client.getWindow().getGuiScaledHeight();
    }

    /** The height of the single-line panel on screen (with scaling), rounded as when drawing */
    static int boxHeight(float scale) {
        return Math.round(HudPanel.singleLineHeight() * scale);
    }

    /** Pure: the left edge (as a fraction), {@link #LEFT_EDGE} pixels from the edge */
    static float anchoredX(int guiWidth) {
        return (float) LEFT_EDGE / guiWidth;
    }

    /** Pure: the top edge (as a fraction) of a panel of this height that ends {@link #GAP} pixels above the input field */
    static float anchoredY(int guiHeight, int boxHeight) {
        return (float) (guiHeight - INPUT_HEIGHT - GAP - boxHeight) / guiHeight;
    }
}
