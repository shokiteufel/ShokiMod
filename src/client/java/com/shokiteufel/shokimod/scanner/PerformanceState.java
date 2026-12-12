package com.shokiteufel.shokimod.scanner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.protocol.ping.ServerboundPingRequestPacket;
import net.minecraft.util.Util;

/**
 * Frames per second, server tick rate and response time.
 *
 * Two of the three numbers are readily available: Minecraft keeps the frame rate itself, the
 * response time is in the player list. The server tick rate is nowhere - it is
 * measured.
 *
 * <p><b>How the tick rate is measured:</b> The server sends its time every twenty
 * ticks, so once a second at full tick rate. If it comes later, the server is running
 * slower: the tick rate results from the gap between two time updates. It is averaged
 * over the last five, otherwise the number jitters at every network hiccup.
 */
public final class PerformanceState {

    /** The server sends its time every twenty ticks */
    private static final int TICKS_PER_UPDATE = 20;
    private static final int SAMPLES = 5;
    /** More than this is no longer a tick rate but a dropout - such values distort */
    private static final long MAX_GAP_MILLIS = 10_000L;
    /** Without a fresh time update the number is yesterday's */
    private static final long STALE_MILLIS = 15_000L;

    private static final double[] samples = new double[SAMPLES];
    private static int filled = 0;
    private static int next = 0;
    private static long lastUpdateAt = 0L;
    /** How often a ping request goes out - no need for more often */
    private static final long PING_GAP_MILLIS = 2_000L;
    /** It is averaged over this many responses - a single one jitters too much */
    private static final int PING_SAMPLES = 5;
    private static final long[] pings = new long[PING_SAMPLES];
    private static int pingFilled = 0;
    private static int pingNext = 0;
    private static long lastPingSentAt = 0L;
    private static long lastPingAt = 0L;

    private PerformanceState() {
    }

    /** Called as soon as the server sends its time */
    public static void onTimeUpdate() {
        long now = System.currentTimeMillis();
        long vorher = lastUpdateAt;
        lastUpdateAt = now;
        if (vorher == 0L) return;

        long abstand = now - vorher;
        if (abstand <= 0 || abstand > MAX_GAP_MILLIS) return;
        // Twenty ticks in this time - from that the ticks per second
        double tps = TICKS_PER_UPDATE * 1000.0 / abstand;
        samples[next] = Math.min(tps, TICKS_PER_UPDATE);
        next = (next + 1) % SAMPLES;
        if (filled < SAMPLES) filled++;
    }

    /** After a world change the old measurement no longer applies */
    public static void reset() {
        filled = 0;
        next = 0;
        lastUpdateAt = 0L;
        pingFilled = 0;
        pingNext = 0;
        lastPingAt = 0L;
        lastPingSentAt = 0L;
    }

    /** Frames per second, as Minecraft counts them */
    public static int fps() {
        return Minecraft.getInstance().getFps();
    }

    /**
     * Response time in milliseconds - measured ourselves, not copied.
     *
     * The number in the player list is no good for this: Hypixel enters something there
     * that has nothing to do with the travel time to the server - compared with Odin it said
     * 1 ms there, while the route actually took 155 ms. That is why we measure it
     * ourselves: a request out, the response back, the span in between is
     * the round-trip time. Averaged over the last five, otherwise the number jumps.
     */
    public static int ping() {
        if (pingFilled > 0 && Util.getMillis() - lastPingAt < STALE_MILLIS) {
            long summe = 0;
            for (int i = 0; i < pingFilled; i++) summe += pings[i];
            return (int) (summe / pingFilled);
        }
        // As long as nothing has come back yet, better the number from the player list than
        // none at all - on servers other than Hypixel it is correct
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.getConnection() == null) return -1;
        PlayerInfo info = client.getConnection().getPlayerInfo(client.player.getUUID());
        return info == null ? -1 : info.getLatency();
    }

    /**
     * Send a request if the last one was long enough ago.
     *
     * Called in the game's tick. The time is in the request itself, the server
     * sends it back unchanged - that gives the round-trip time without anything having
     * to be remembered here.
     *
     * <p>It is stamped with {@link Util#getMillis()}, not with the wall clock. That
     * is the same clock Minecraft uses for its own requests (the ones behind
     * F3) - so the two fit together and their responses simply count as well. The
     * wall clock would be wrong here anyway: it can be adjusted during the measurement,
     * the other one always runs forwards.
     */
    public static void tickPing(Minecraft client) {
        if (client == null || client.player == null || client.getConnection() == null) return;
        long now = Util.getMillis();
        if (now - lastPingSentAt < PING_GAP_MILLIS) return;
        lastPingSentAt = now;
        try {
            client.getConnection().send(new ServerboundPingRequestPacket(now));
        } catch (RuntimeException e) {
            // A server that cannot do anything with it should not disturb the tick
        }
    }

    /** The server's response - it carries the time of the request back */
    public static void onPong(long sentAt) {
        long now = Util.getMillis();
        long dauer = now - sentAt;
        // Discard nonsensical values: negative times and anything over a minute
        if (dauer < 0 || dauer > 60_000L) return;
        pings[pingNext] = dauer;
        pingNext = (pingNext + 1) % PING_SAMPLES;
        if (pingFilled < PING_SAMPLES) pingFilled++;
        lastPingAt = now;
    }

    /** Server tick rate, or -1 as long as not enough has been measured yet */
    public static double tps() {
        if (filled == 0) return -1;
        if (System.currentTimeMillis() - lastUpdateAt > STALE_MILLIS) return -1;
        double summe = 0;
        for (int i = 0; i < filled; i++) summe += samples[i];
        return summe / filled;
    }

    /** A line for the diagnostic report */
    public static String status() {
        double tps = tps();
        return "performance: " + fps() + " fps, "
                + (tps < 0 ? "tps unknown" : String.format(java.util.Locale.US, "%.1f tps", tps))
                + ", " + (ping() < 0 ? "ping unknown" : ping() + "ms");
    }
}
