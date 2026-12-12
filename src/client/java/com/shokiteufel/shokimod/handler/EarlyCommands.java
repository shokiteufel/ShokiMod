package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Misc > Prevent early commands: a command that comes shortly after joining a server is not lost but waits and goes out again after the lockout time.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code PreventEarlyCommands}; the user's request, Dec 7: "when you enter a command after you have just arrived in a lobby, you have a CD on it -
 * with SH you had a command queue before, please take that over too"). Hypixel answers some commands in the first seconds on a server with "You may only use this command
 * after 4s on the server!" and does not run them. The mod remembers the last typed command; when the answer comes, it hides it, writes "Cannot execute /warp hub yet. Running
 * it in 3 seconds." and sends the command once the time since joining is up. The implementation is original work: Java, Fabric events ({@code COMMAND}, {@code JOIN}, the tick) instead of
 * SkyHanni's event and timer classes.
 *
 * <p>Where it deviates from SkyHanni, it is on purpose: a command is sent again at most twice (SkyHanni would keep resending without end on an answer that keeps coming back);
 * the answer only belongs to a command that went out at most five seconds before; a change of world discards the waiting ones (they belong to the old world and would immediately have a lockout
 * again in the new one); several waiting ones go out spaced apart. An answer for which the mod knows no command (for example to a command of another mod) stays unchanged
 * in the chat.
 *
 * <p>The timing comes from the tick, not from a sleep or a thread of its own (as for {@link CommandSequence}). Only with the switch on.
 */
public final class EarlyCommands {

    /** The server's answer, without color codes: "You may only use this command after 4s on the server!" */
    private static final Pattern COOLDOWN = Pattern.compile("^You may only use this command after (\\d{1,3})s on the server!$");
    /** The start of the answer - every chat line passes through here, hence this cheap comparison first, before the pattern */
    private static final String COOLDOWN_START = "You may only use this command after ";

    /** For this long after the command the answer may arrive and still belong to it */
    static final long ANSWER_WINDOW_MILLIS = 5000L;
    /** How often a command is sent again at most - after that Hypixel's answer stays */
    static final int MAX_RESENDS = 2;
    /** Reserve on the lockout time: the server counts from its join, the mod from its own - half a second so that the command does not arrive just before */
    static final long MARGIN_MILLIS = 500L;
    /** Spacing between two commands that become ready at the same time */
    static final long GAP_MILLIS = 1000L;

    /** The last typed command without slash - null means: none in this world */
    private static String lastCommand = null;
    private static long lastCommandAt = 0L;
    /** How often the remembered command has already been sent again */
    private static int resends = 0;
    /** When you joined this world (milliseconds) */
    private static long joinedAt = 0L;
    private static final ArrayDeque<Due> pending = new ArrayDeque<>();
    /** The next waiting one may go out no earlier than this */
    private static long nextSendAt = 0L;
    /** The mod is currently sending a remembered command: it runs through {@code COMMAND} within the same call, so a flag is enough */
    private static boolean sendingOwn = false;

    private EarlyCommands() {
    }

    /** A command that has to wait: what is sent and from when */
    record Due(String command, long dueAt) {
    }

    /** What happens after an answer from the server: the command, how many seconds are shown, and when it goes out */
    record Retry(String command, int seconds, long dueAt) {
    }

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> worldJoined(System.currentTimeMillis()));
        // Without a connection no waiting command makes sense any more
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> worldJoined(0L));
        ClientSendMessageEvents.COMMAND.register(command -> commandSent(command, System.currentTimeMillis(), sendingOwn));
        ClientTickEvents.END_CLIENT_TICK.register(EarlyCommands::tick);
    }

    /** A new world: the remembered command and all waiting ones belong to the old one, the lockout time counts from now */
    static void worldJoined(long now) {
        joinedAt = now;
        lastCommand = null;
        lastCommandAt = 0L;
        resends = 0;
        pending.clear();
        nextSendAt = 0L;
    }

    /**
     * A command has gone out. A typed one becomes the remembered one (and restarts the count of repeats); one that the mod itself sends again stays the same -
     * it only refreshes the time, so that a second answer still belongs to it.
     *
     * @param command without slash, as it goes out (after all rewrites)
     */
    static void commandSent(String command, long now, boolean own) {
        String clean = clean(command);
        if (clean.isEmpty()) return;
        lastCommandAt = now;
        if (own) return;
        lastCommand = clean;
        resends = 0;
    }

    /** Without slash and without surrounding blanks - "/warp hub " and "warp hub" are the same command */
    static String clean(String command) {
        if (command == null) return "";
        String c = command.trim();
        while (c.startsWith("/")) c = c.substring(1);
        return c.trim();
    }

    /**
     * Pure: does this line belong to a command that the mod remembers? If so, it is scheduled.
     *
     * @param plainLine the chat line without color codes
     * @return what to do (hide the line and show the notice) - or null if the line stays as it is: not the answer, no command known, the answer came too late
     *         or the command has already gone out twice again
     */
    static Retry cooldownAnswer(String plainLine, long now) {
        if (plainLine == null) return null;
        Matcher m = COOLDOWN.matcher(plainLine.trim());
        if (!m.matches()) return null;
        if (lastCommand == null || now - lastCommandAt > ANSWER_WINDOW_MILLIS || resends >= MAX_RESENDS) return null;
        long cooldownMillis = Long.parseLong(m.group(1)) * 1000L;
        long remaining = Math.max(0L, cooldownMillis - Math.max(0L, now - joinedAt));
        long due = now + remaining + MARGIN_MILLIS;
        resends++;
        pending.add(new Due(lastCommand, due));
        // What is shown is the lockout time still remaining, without the reserve; at least one second
        int seconds = (int) Math.max(1L, (remaining + 999L) / 1000L);
        return new Retry(lastCommand, seconds, due);
    }

    /** The notice in chat, without colors: "Cannot execute /warp hub yet. Running it in 3 seconds." */
    static String note(String command, int seconds) {
        return "Cannot execute /" + command + " yet. Running it in " + seconds + (seconds == 1 ? " second." : " seconds.");
    }

    /**
     * For NetworkHandler: is this chat line the server's answer to a command sent too early that the mod will run later? Then the line is gone and the notice is in the chat.
     *
     * @param plainLine the chat line without color codes
     */
    public static boolean hides(String plainLine) {
        if (!FeatureGate.preventEarlyCommands()) return false;
        if (plainLine == null || !plainLine.startsWith(COOLDOWN_START)) return false;
        Retry retry = cooldownAnswer(plainLine, System.currentTimeMillis());
        if (retry == null) return false;
        say(retry);
        return true;
    }

    /** One step of the queue: sends the first waiting one when its time has come and the spacing to the previous one has passed. Separate from the tick so that it can be tested without the game */
    static void step(long now, Consumer<String> sender) {
        Due head = pending.peek();
        if (head == null || now < head.dueAt() || now < nextSendAt) return;
        pending.poll();
        nextSendAt = now + GAP_MILLIS;
        sender.accept(head.command());
    }

    private static void tick(Minecraft client) {
        if (pending.isEmpty()) return;
        var connection = client.getConnection();
        // Without a connection (world left) the leftovers make no sense any more
        if (client.player == null || connection == null) {
            pending.clear();
            return;
        }
        step(System.currentTimeMillis(), command -> {
            sendingOwn = true;
            try {
                connection.sendCommand(command);
            } finally {
                sendingOwn = false;
            }
        });
    }

    private static void say(Retry retry) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("Cannot execute ").withStyle(ChatFormatting.RED))
                .append(Component.literal("/" + retry.command() + " ").withStyle(ChatFormatting.YELLOW))
                .append(Component.literal("yet. ").withStyle(ChatFormatting.RED))
                .append(Component.literal("Running it in " + retry.seconds() + (retry.seconds() == 1 ? " second." : " seconds.")).withStyle(ChatFormatting.GREEN)));
    }

    /** Only for the tests: everything back to the start */
    static void resetForTests() {
        worldJoined(0L);
    }

    /** Only for the tests: how many commands are waiting */
    static int pendingForTests() {
        return pending.size();
    }
}
