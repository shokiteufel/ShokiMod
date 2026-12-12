package com.shokiteufel.shokimod.handler;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Consumer;

/**
 * Sends commands one after another, with a gap.
 *
 * A click in chat runs only one command. Where several are needed - first
 * {@code /gfs OIL_BARREL 5}, a second later {@code /call ...} - this sequence takes over:
 * the first command goes out in the next tick, each further one only {@link #GAP_MILLIS} after the
 * previous one. The gap also applies between two sequences that arrive in quick succession, so that
 * Hypixel does not swallow or throttle commands.
 *
 * The timing comes from the tick, not from a sleep or a thread of its own: everything runs
 * on the main thread, and whoever leaves the world lets the rest lapse.
 */
public final class CommandSequence {

    /** How long after a command the next one waits. One second, as requested by the user for refuelling */
    public static final long GAP_MILLIS = 1000L;

    private static final ArrayDeque<String> queue = new ArrayDeque<>();
    /** The earliest time at which the next command may go out */
    private static long nextAt = 0L;

    private CommandSequence() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(CommandSequence::tick);
    }

    /** Appends commands at the end. With or without a leading slash - they are sent without */
    public static void enqueue(List<String> commands) {
        for (String command : commands) {
            if (command == null) continue;
            String clean = command.trim();
            if (clean.startsWith("/")) clean = clean.substring(1);
            if (!clean.isEmpty()) queue.add(clean);
        }
    }

    /** How many commands are still waiting */
    public static int pending() {
        return queue.size();
    }

    public static void clear() {
        queue.clear();
    }

    private static void tick(Minecraft client) {
        if (queue.isEmpty()) return;
        // Without a connection (world left, connection gone) the rest makes no sense any more
        if (client.player == null || client.getConnection() == null) {
            queue.clear();
            return;
        }
        var connection = client.getConnection();
        // The commands of this sequence are the mod's own (/gfs OIL_BARREL 5): Tab Complete must not touch their underscores
        step(System.currentTimeMillis(), command -> com.shokiteufel.shokimod.chat.GfsUnderscores.asOwn(() -> connection.sendCommand(command)));
    }

    /** One step of the sequence: sends the next command once the gap has passed. Separate from the tick, so that it can be tested without the game */
    static void step(long now, Consumer<String> sender) {
        if (queue.isEmpty() || now < nextAt) return;
        sender.accept(queue.poll());
        nextAt = now + GAP_MILLIS;
    }

    /** Only for the tests: empty and without waiting time */
    static void resetForTests() {
        queue.clear();
        nextAt = 0L;
    }
}
