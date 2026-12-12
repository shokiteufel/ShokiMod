package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

/**
 * HUD > Editor key: the key that opens the HUD editor - the same as {@code /shoki hud}.
 *
 * <p>Request of the user (29.11.): "add the possibility to put /shoki hud on a hotkey" and, after the first version (2.8.4, which only worked without an open
 * window): "the key should always work, have a look at what the rule in SH looks like". The rule of SkyHanni ({@code GuiEditManager.onKeyPress}) and thus here too: the key applies when
 * no window is open, in one's own inventory and in the chest windows (that is what the Hypixel menus are: Bazaar, Auction House, sack, Hunting Box ...) - not in chat, not in
 * signs and not in other windows in which one types text (anvil, search). {@code Enter} is not allowed as the key (SkyHanni says so in chat, here too), and after
 * opening there is a lock of half a second, so that one press does not open twice. In the editor itself the key does nothing (it is none of these windows) and does not close it: it
 * closes as usual.
 *
 * <p>It is checked in every tick, as with the other keys of the mod ({@link ShortcutHandler#isDown}); the editor only opens when the key changes from up to down (once
 * per press, not as long as it is held). By default no key is chosen ({@link FeatureGate#hudEditorKey}), in which case the tick costs one check. It also applies outside of
 * SkyBlock, like the command. The editor opens as after the command without a predecessor ({@code HudEditorScreen(null, false)}); an open inventory or a chest closes
 * in the process, as with every window change.
 */
public final class HudEditorKey {

    /** Where one is right now, as far as it matters for the key */
    enum Where {
        /** No window open */
        NO_SCREEN,
        /** One's own inventory */
        INVENTORY,
        /** A chest window: that is what the Hypixel menus are */
        CONTAINER,
        /** Every other window: chat, signs, menus, the editor itself, windows with an input field */
        OTHER
    }

    /** The "Enter" key (GLFW 257, {@code InputConstants.KEY_RETURN}) must not be the editor's key: with it every input in the inventory or in a menu would open the editor */
    static final int KEY_ENTER = 257;
    /** This lock in milliseconds applies after opening, as in SkyHanni */
    static final long DEBOUNCE_MILLIS = 500L;

    private static boolean keyWasDown = false;
    private static long lastOpenAt = 0L;

    private HudEditorKey() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(HudEditorKey::tick);
    }

    /** Pure: has someone only just pressed the key? Only the change from up to down counts, not holding it */
    static boolean pressed(boolean down, boolean wasDown) {
        return down && !wasDown;
    }

    /**
     * Pure: should the key do something now? With a player in the world and no open window, in one's own inventory or in a chest window - not in any other window.
     *
     * @param playerInWorld whether there is a player (not in the title screen or while loading)
     * @param where         where one is
     */
    static boolean mayOpen(boolean playerInWorld, Where where) {
        return playerInWorld && where != Where.OTHER;
    }

    /** Pure: is the press too soon after the last opening? Applies for half a second ({@link #DEBOUNCE_MILLIS}) */
    static boolean tooSoon(long now, long lastOpenAt) {
        return now - lastOpenAt < DEBOUNCE_MILLIS;
    }

    /** Where one is, from the open window */
    static Where whereOf(Screen screen) {
        if (screen == null) return Where.NO_SCREEN;
        if (screen instanceof InventoryScreen) return Where.INVENTORY;
        if (screen instanceof ContainerScreen) return Where.CONTAINER;
        return Where.OTHER;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.hudEditorKey()) {
            keyWasDown = false;
            return;
        }
        int key = ModConfig.INSTANCE.hud.editorKey;
        boolean down = ShortcutHandler.isDown(key);
        boolean press = pressed(down, keyWasDown);
        keyWasDown = down;
        if (!press || !mayOpen(client.player != null, whereOf(client.gui.screen()))) return;

        if (key == KEY_ENTER) {
            client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal("You can't use Enter as the key for the panel editor - pick another key under HUD > Editor key.").withStyle(ChatFormatting.GRAY)));
            return;
        }
        long now = System.currentTimeMillis();
        if (tooSoon(now, lastOpenAt)) return;
        lastOpenAt = now;
        client.setScreenAndShow(new HudEditorScreen(null, false));
    }
}
