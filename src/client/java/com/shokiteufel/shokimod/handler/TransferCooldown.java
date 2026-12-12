package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Misc > Transfer cooldown: whoever types {@code /warp}, {@code /is} or {@code /hub} right after a server switch is rejected by Hypixel - the mod holds the command back and
 * sends it once the waiting time is over.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code TransferCooldown}; user's request, 7 Dec: "and a warp fix, if you find something like that in SH"). After every switch of the server (lobby, island,
 * hub) a short lockout for player transfer runs; SkyHanni assumes three seconds. During that time {@code /is}, {@code /warp <Ziel>}, {@code /warpforge} and {@code /hub}
 * are not sent but remembered - the last one wins - and go out after the three seconds. The implementation is own work: Java, the Fabric events ({@code ALLOW_COMMAND},
 * {@code JOIN}, the tick) instead of SkyHanni's timers.
 *
 * <p>Deliberate deviations from SkyHanni: a bare {@code /warp} (without a destination) only opens the warp menu and is not held. If a command is waiting and the world changes once more,
 * it expires (it belonged to the old world). The mod remembers across the switch whether you are in SkyBlock - right after joining it does not know the new location yet. With "Transfer
 * cooldown message" the mod lets you know when holding and when sending (SkyHanni only at the end).
 *
 * <p>The timing comes from the tick, not from a sleep or a thread of its own. Only with the switch on.
 */
public final class TransferCooldown {

    /** This long after joining a world the lockout for player transfer applies (SkyHanni's value) */
    static final long COOLDOWN_MILLIS = 3000L;

    /** When this world was joined (milliseconds) - 0 means: never yet, then no lockout applies */
    private static long joinedAt = 0L;
    /** The remembered command without the slash - null means: none is waiting */
    private static String pending = null;
    /** Have you already been in SkyBlock during this connection? The switch resets the mod's location, which is why it remembers this */
    private static boolean skyblockSeen = false;
    /** The mod is sending the remembered command right now: it runs through {@code ALLOW_COMMAND} in the same call, so a flag is enough */
    private static boolean sendingOwn = false;

    private TransferCooldown() {
    }

    /** What comes out of holding: the command that goes later, and how many seconds it still takes */
    record Hold(String command, int seconds) {
    }

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> worldJoined(System.currentTimeMillis()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            worldJoined(0L);
            skyblockSeen = false;
        });
        ClientSendMessageEvents.ALLOW_COMMAND.register(TransferCooldown::allow);
        ClientTickEvents.END_CLIENT_TICK.register(TransferCooldown::tick);
    }

    /** A new world: the lockout counts from now, a waiting command of the old world expires */
    static void worldJoined(long now) {
        joinedAt = now;
        pending = null;
    }

    /**
     * Pure: which command is held for a typed command?
     *
     * @param command without the slash ("warp hub", "hub", "is", "warpforge")
     * @return the command that goes out later, or null if it is none of the four: {@code is} (with nothing after it), {@code warp <Ziel>} (as typed), {@code warpforge} as
     *         {@code warp forge}, {@code hub} as {@code warp hub}
     */
    static String actionFor(String command) {
        String clean = EarlyCommands.clean(command);
        int space = clean.indexOf(' ');
        String first = (space < 0 ? clean : clean.substring(0, space)).toLowerCase(Locale.ROOT);
        String rest = space < 0 ? "" : clean.substring(space + 1).trim();
        return switch (first) {
            case "is" -> "is";
            case "warp" -> rest.isEmpty() ? null : "warp " + rest;
            case "warpforge" -> "warp forge";
            case "hub" -> "warp hub";
            default -> null;
        };
    }

    /**
     * Pure: is this command held now? If yes, it is the waiting one (an earlier one is replaced).
     *
     * @param command  without the slash, as typed
     * @param now      the time in milliseconds
     * @param skyblock whether you are in SkyBlock
     * @return what is held and for how much longer - or null if the command goes out unhindered (not in SkyBlock, the lockout is over, or none of the four commands)
     */
    static Hold hold(String command, long now, boolean skyblock) {
        if (!skyblock || joinedAt <= 0L) return null;
        long remaining = joinedAt + COOLDOWN_MILLIS - now;
        if (remaining <= 0L) return null;
        String action = actionFor(command);
        if (action == null) return null;
        pending = action;
        return new Hold(action, (int) Math.max(1L, (remaining + 999L) / 1000L));
    }

    /** Pure: the waiting command, if its time has come - it is then also no longer remembered. Otherwise null */
    static String due(long now) {
        if (pending == null || joinedAt <= 0L || now < joinedAt + COOLDOWN_MILLIS) return null;
        String out = pending;
        pending = null;
        return out;
    }

    /** The notice when holding, without colors */
    static String holdNote(String command, int seconds) {
        return "Transfer cooldown: /" + command + " follows in " + seconds + (seconds == 1 ? " second." : " seconds.");
    }

    /** The notice when sending, without colors */
    static String sentNote(String command) {
        return "Transfer cooldown is over. Sending /" + command + ".";
    }

    private static boolean allow(String command) {
        if (sendingOwn || !FeatureGate.transferCooldown()) return true;
        Hold hold = hold(command, System.currentTimeMillis(), skyblockSeen);
        if (hold == null) return true;
        if (ModConfig.INSTANCE.misc.transferCooldownMessage) say(holdNote(hold.command(), hold.seconds()), ChatFormatting.YELLOW);
        return false;
    }

    private static void tick(Minecraft client) {
        // The location is only read while the switch is on (FeatureGate#location makes sure that it gets read)
        if (!skyblockSeen && GameState.Server.isSkyblock()) skyblockSeen = true;
        if (pending == null) return;
        var connection = client.getConnection();
        if (client.player == null || connection == null) {
            pending = null;
            return;
        }
        String command = due(System.currentTimeMillis());
        if (command == null) return;
        if (ModConfig.INSTANCE.misc.transferCooldownMessage) say(sentNote(command), ChatFormatting.GREEN);
        sendingOwn = true;
        try {
            connection.sendCommand(command);
        } finally {
            sendingOwn = false;
        }
    }

    private static void say(String text, ChatFormatting colour) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(text).withStyle(colour)));
    }

    /** Only for the tests: everything back to the beginning */
    static void resetForTests() {
        worldJoined(0L);
        skyblockSeen = false;
    }

    /** Only for the tests: the waiting command */
    static String pendingForTests() {
        return pending;
    }
}
