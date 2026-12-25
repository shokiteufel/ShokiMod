package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.TextCodes;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/**
 * A key that answers [Sure] when Hideyho asks to play in the Critter Safari. Hypixel writes "[MOB] Hideyho: ..." and then
 * "Select an option: [Sure] [No thanks...]", each answer with its own command on the click. The key sends the command of [Sure]
 * once; nothing is ever sent without the key press.
 */
public final class HideyhoSure {

    /** The question and its answers come within a few seconds of each other */
    private static final long SPOKE_MS = 15_000L;
    private static final long OPEN_MS = 30_000L;

    private static long hideyhoSpokeAt;
    private static String command;
    private static long commandUntil;
    private static boolean wasDown;

    private HideyhoSure() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(HideyhoSure::tick);
    }

    /**
     * The chosen key as {@link ShortcutHandler} counts it; 0 if the function is off or no key is chosen. The settings window stores
     * a mouse button as the bare button number (1 left, 2 middle, 3 right), which no keyboard key uses.
     */
    private static int key() {
        var safari = ModConfig.INSTANCE.safari;
        return safari.hideyhoSure ? keyCode(safari.hideyhoSureKey) : 0;
    }

    static int keyCode(int stored) {
        if (stored <= 0) return 0;
        return stored <= 3 ? ShortcutHandler.mouseCode(stored) : stored;
    }

    public static void onChatMessage(Component message, String plain) {
        if (plain == null || key() <= 0) return;
        String line = TextCodes.strip(plain).trim();
        long now = System.currentTimeMillis();
        if (line.startsWith("[MOB] Hideyho:")) {
            hideyhoSpokeAt = now;
            return;
        }
        if (!line.startsWith("Select an option:") || now - hideyhoSpokeAt > SPOKE_MS) return;

        String found = sureCommand(message);
        if (found == null) {
            ShokiMod.LOGGER.warn("[Hideyho] no command on [Sure]: {}", message);
            return;
        }
        command = found;
        commandUntil = now + OPEN_MS;
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.sendSystemMessage(Component.literal("[ShokiMod] Press ")
                    .append(Component.literal(ShortcutHandler.keyName(key())).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
                    .append(Component.literal(" to answer [Sure] to Hideyho")));
        }
    }

    /** The command behind the click on "[Sure]", without the leading slash; null if the message carries none */
    static String sureCommand(Component component) {
        if (component == null) return null;
        if (component.getStyle().getClickEvent() instanceof ClickEvent.RunCommand run
                && TextCodes.strip(component.getString()).contains("[Sure]")
                && !TextCodes.strip(component.getString()).contains("No thanks")) {
            String text = run.command().trim();
            return text.startsWith("/") ? text.substring(1) : text;
        }
        for (Component sibling : component.getSiblings()) {
            String found = sureCommand(sibling);
            if (found != null) return found;
        }
        return null;
    }

    private static void tick(Minecraft client) {
        int key = key();
        boolean down = key > 0 && ShortcutHandler.isDown(key);
        boolean pressed = down && !wasDown;
        wasDown = down;
        // Only while the game holds the mouse: typing the key into the chat answers nothing
        if (!pressed || command == null || client.getConnection() == null
                || !client.mouseHandler.isMouseGrabbed() || !client.isWindowActive()) return;
        if (System.currentTimeMillis() <= commandUntil) client.getConnection().sendCommand(command);
        command = null;
    }
}
