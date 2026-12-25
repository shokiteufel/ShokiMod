package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.TextCodes;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;

/**
 * A key that answers [Sure] when Hideyho asks to play in the Critter Safari. Hypixel writes "[MOB] Hideyho: ..." and then
 * "Select an option: [Sure] [No thanks...]", each answer with its own click: a custom answer to the server
 * ("skyblock:dialogue_response"), not a command. The key sends the click of [Sure] once; nothing is ever sent without the key press.
 */
public final class HideyhoSure {

    /** The question and its answers come within a few seconds of each other */
    private static final long SPOKE_MS = 15_000L;
    private static final long OPEN_MS = 30_000L;

    private static long hideyhoSpokeAt;
    private static ClickEvent answer;
    private static long answerUntil;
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

        ClickEvent found = sureClick(message);
        if (found == null) {
            ShokiMod.LOGGER.warn("[Hideyho] no click on [Sure]: {}", message);
            return;
        }
        answer = found;
        answerUntil = now + OPEN_MS;
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.sendSystemMessage(Component.literal("[ShokiMod] Press ")
                    .append(Component.literal(ShortcutHandler.keyName(key())).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
                    .append(Component.literal(" to answer [Sure] to Hideyho")));
        }
    }

    /** What a click on "[Sure]" would send: a command or a custom answer; null if the message carries neither */
    static ClickEvent sureClick(Component component) {
        if (component == null) return null;
        ClickEvent click = component.getStyle().getClickEvent();
        if ((click instanceof ClickEvent.RunCommand || click instanceof ClickEvent.Custom)
                && TextCodes.strip(component.getString()).contains("[Sure]")
                && !TextCodes.strip(component.getString()).contains("No thanks")) {
            return click;
        }
        for (Component sibling : component.getSiblings()) {
            ClickEvent found = sureClick(sibling);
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
        if (!pressed || answer == null || client.getConnection() == null
                || !client.mouseHandler.isMouseGrabbed() || !client.isWindowActive()) return;
        if (System.currentTimeMillis() <= answerUntil) send(client, answer);
        answer = null;
    }

    private static void send(Minecraft client, ClickEvent click) {
        if (click instanceof ClickEvent.Custom custom) {
            client.getConnection().send(new ServerboundCustomClickActionPacket(custom.id(), custom.payload()));
        } else if (click instanceof ClickEvent.RunCommand run) {
            String command = run.command().trim();
            client.getConnection().sendCommand(command.startsWith("/") ? command.substring(1) : command);
        }
        ShokiMod.LOGGER.info("[Hideyho] answered [Sure]");
    }
}
