package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.function.BooleanSupplier;

/**
 * Chat > Peek Chat: While the key is held, the chat appears as with the chat window open - all lines in the tall version - without the keyboard
 * being taken away from the game.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code ChatPeek}). The rule comes from there: key chosen and held, player in the world, not while typing on a
 * sign and not in the settings windows; then the game draws the chat in foreground mode and calculates with the height of the open chat. The
 * implementation is our own work: Java; the question is here, the two injections into the game are thin ({@code ChatPeekHudMixin}, {@code ChatPeekHeightMixin} in the
 * non-mandatory mixin configuration: if a spot does not match, only this feature is missing).
 *
 * <p>Deviation: The chat only appears without a window or with an inventory or container - in every other window (settings, HUD editor, anvil, sign)
 * you can type, and the key should then do nothing. SkyHanni only excludes sign, settings and HUD editor.
 */
public final class ChatPeek {

    private ChatPeek() {
    }

    /**
     * Should the chat be shown open now? Asked several times in every frame: without a chosen key it costs one field access.
     */
    public static boolean peek() {
        int key = ModConfig.INSTANCE.chatTab.peekChat;
        // With the 26.3 switch off the key shows nothing (the chosen key stays saved)
        if (!isKey(key) || !FeatureGate.update263()) return false;
        Minecraft client = Minecraft.getInstance();
        boolean playerPresent = client != null && client.player != null;
        // First the rule, then the keyboard - as in peeking(), only without creating an object for the key query per question (several times per frame)
        return allowed(key, playerPresent, playerPresent && screenAllows(client.gui.screen())) && ShortcutHandler.isDown(key);
    }

    /** The height of the open chat in pixels (the one the player has set) - used for calculation while the chat is shown */
    public static int focusedHeight() {
        return ChatComponent.getHeight(Minecraft.getInstance().options.chatHeightFocused().get());
    }

    /** Is the value a key? (Values below 32 are not keys; -1 means: none chosen) */
    static boolean isKey(int key) {
        return key >= 32;
    }

    /** Behind which window may the chat be shown? Without a window and behind inventory and containers */
    private static boolean screenAllows(Screen screen) {
        return screen == null || screen instanceof AbstractContainerScreen<?>;
    }

    /**
     * The rule, pure: chosen key, player in the world, a window that does not need typing - and only then is it asked whether the key is down.
     *
     * @param screenAllows whether the open window (or none) permits the chat
     * @param keyDown      asks the keyboard
     */
    static boolean peeking(int key, boolean playerPresent, boolean screenAllows, BooleanSupplier keyDown) {
        return allowed(key, playerPresent, screenAllows) && keyDown.getAsBoolean();
    }

    /** The part of the rule before the keyboard: chosen key, player in the world, a window that does not need typing */
    static boolean allowed(int key, boolean playerPresent, boolean screenAllows) {
        return isKey(key) && playerPresent && screenAllows;
    }
}
