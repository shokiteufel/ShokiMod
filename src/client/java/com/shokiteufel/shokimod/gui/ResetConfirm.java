package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.data.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The confirmation question before resetting a tracker.
 *
 * A click on [Reset] in the box or on "Reset" in the settings deletes counts and time, and that cannot be
 * undone. That is why every tracker asks first, in the same window, no matter where the click comes from: The boxes take
 * clicks only in your own inventory, the buttons sit in the settings window - in both cases the chat is behind the window,
 * a question there could not be reached. After the answer it goes back to where the click came from.
 *
 * The question can be turned off with "Ask before reset" in the HUD tab - then the reset happens immediately again. The question before
 * removing a single item ({@link #confirm}) cannot be turned off.
 *
 * All trackers go through this one place: A new one only needs the call, no question of its own and no switch of its own.
 */
public final class ResetConfirm {

    private ResetConfirm() {
    }

    /**
     * @param tracker the name for the question, such as "Profit tracker"
     * @param effect  what disappears - one sentence, followed by "This cannot be undone."
     * @param reset   what happens on "Yes" (or immediately if the question is off)
     */
    public static void ask(String tracker, String effect, Runnable reset) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || !ModConfig.INSTANCE.hud.confirmReset) {
            reset.run();
            return;
        }
        show(client, "Reset the " + tracker + "?", effect, reset);
    }

    /**
     * The question before a single thing that a click removes from a tracker - such as the red cross on an item in the Profit Tracker.
     * The same window as for the reset, but without a switch: This question already existed before there was "Ask before reset", and it
     * could never be turned off - a misclick should not cost the item.
     *
     * @param question the question as a heading, such as "Remove Enchanted Hay Bale x120?"
     * @param effect   what disappears - one sentence, followed by "This cannot be undone."
     * @param yes      what happens on "Yes"
     */
    public static void confirm(String question, String effect, Runnable yes) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        show(client, question, effect, yes);
    }

    private static void show(Minecraft client, String title, String effect, Runnable yes) {
        Screen back = currentScreen(client);
        client.setScreenAndShow(new ConfirmScreen(answer -> {
            // First back, then the action: That way the box is already there again when its state changes
            client.setScreenAndShow(back);
            if (answer) yes.run();
        }, Component.literal(title), Component.literal(effect + " This cannot be undone.")));
    }

    /** The window in which the click happened - or null if none is open */
    private static Screen currentScreen(Minecraft client) {
        return client.gui.screen();
    }
}
