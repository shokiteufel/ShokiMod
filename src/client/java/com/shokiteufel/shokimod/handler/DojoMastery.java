package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.render.WorldTextRenderer;
import com.shokiteufel.shokimod.scanner.PerformanceState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Dojo > Mastery helper (idea and rules from Skyblocker, MasteryTestHelper): In the Test of Mastery green wool blocks appear that you have to hit with the bow before
 * they turn red after a good six and a half seconds. The helper draws the path - a line from the crosshair to the oldest block and on to the next one - and writes
 * above each block how many seconds are left until you have to release: the travel time to the server (ping) and the arrow's flight (60 blocks per second at full draw)
 * are already subtracted.
 *
 * The blocks come from {@link DojoBlocks} (block updates): a green wool block goes to the back of the queue, a block that becomes air drops out. The calculation is
 * pure and testable without the game; the ping is supplied by PerformanceState (measured by itself every two seconds).
 */
public final class DojoMastery {

    /** How long a green block stays before it turns red (Skyblocker: 6550 ms) */
    static final long BLOCK_LIFE_MS = 6_550L;
    /** How fast a fully drawn arrow flies, in blocks per second (Skyblocker: about 60) */
    static final double ARROW_BLOCKS_PER_SECOND = 60.0;
    /** Lines light gray (Skyblocker: Color.LIGHT_GRAY), time white */
    private static final int LINE_ARGB = 0xFFC0C0C0;
    private static final float LINE_WIDTH = 2.0F;
    private static final int TEXT_ARGB = 0xFFFFFFFF;
    /** This many blocks the log writes per test: it is meant to show that the updates arrive and what is calculated */
    private static final int LOG_MAX = 5;

    /** The green blocks in the order in which they came (the oldest first), and the end of the time per block (clock milliseconds) */
    private static final List<BlockPos> order = new ArrayList<>();
    private static final Map<BlockPos, Long> endTimes = new HashMap<>();
    private static int generation = -1;
    private static int logged = 0;

    private DojoMastery() {
    }

    // ------------------------------------------------------------------ pure

    /** How long the arrow takes to reach a block, in milliseconds (distance / 60 blocks per second) */
    static long travelMillis(double distance) {
        return (long) (Math.max(0.0, distance) * 1000.0 / ARROW_BLOCKS_PER_SECOND);
    }

    /**
     * When you have to release at the latest: the block turns red {@link #BLOCK_LIFE_MS} after it appears; we see it appear half the packet's travel time
     * later and the arrow needs its flight time - both are subtracted from the time. An unknown (negative) ping counts as zero.
     */
    static long endTime(long now, long pingMs, double distance) {
        return now + BLOCK_LIFE_MS - Math.max(0L, pingMs) - travelMillis(distance);
    }

    /** How many seconds left until the end; never below zero */
    static float secondsLeft(long end, long now) {
        return Math.max((end - now) / 1000f, 0f);
    }

    /** The text for the time: two decimal places, always with a dot (Skyblocker: 0.00) */
    static String text(float seconds) {
        return String.format(Locale.ROOT, "%.2f", seconds);
    }

    /**
     * A block update of the test: a green wool block goes to the back of the queue (one already in it keeps its time), a block that becomes air drops out;
     * everything else (for example the block turning red) changes nothing.
     */
    static void apply(BlockPos pos, boolean limeWool, boolean air, long now, long pingMs, double distance) {
        if (pos == null) return;
        if (limeWool) {
            if (!endTimes.containsKey(pos)) {
                BlockPos fixed = pos.immutable();
                order.add(fixed);
                endTimes.put(fixed, endTime(now, pingMs, distance));
            }
        } else if (air) {
            if (endTimes.remove(pos) != null) order.remove(pos);
        }
    }

    /** The blocks in the order of appearance (for the test) */
    static List<BlockPos> order() {
        return order;
    }

    /** The end of a block's time, or null if it is not in the queue (for the test) */
    static Long endTimeOf(BlockPos pos) {
        return endTimes.get(pos);
    }

    static void clear() {
        order.clear();
        endTimes.clear();
        generation = -1;
        logged = 0;
    }

    /** A new test invalidates the old queue. Returns whether it was cleared */
    static boolean syncGeneration(int current) {
        if (current == generation) return false;
        generation = current;
        order.clear();
        endTimes.clear();
        logged = 0;
        return true;
    }

    // ------------------------------------------------------------------ Game

    /** Is the helper currently running: switched on, in the arena and in the Test of Mastery? */
    public static boolean active() {
        return FeatureGate.dojoMastery() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.MASTERY;
    }

    /** A block update in the running test (from DojoBlocks): distance to me and ping now, then calculate */
    public static void onBlockUpdate(BlockPos pos, boolean limeWool, boolean air) {
        syncGeneration(DojoState.generation());
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || pos == null) return;
        double distance = client.player.position().distanceTo(Vec3.atCenterOf(pos));
        long ping = PerformanceState.ping();
        long now = System.currentTimeMillis();
        int before = order.size();
        apply(pos, limeWool, air, now, ping, distance);
        if (limeWool && order.size() > before && logged < LOG_MAX) {
            logged++;
            ShokiMod.LOGGER.info("[Dojo] Mastery: green block at {} {} {}, {} in line, distance {} blocks, ping {} ms, {} s to release",
                    pos.getX(), pos.getY(), pos.getZ(), order.size(), String.format(Locale.ROOT, "%.1f", distance), ping,
                    text(secondsLeft(endTimes.get(pos), now)));
        }
    }

    /** Draw lines and times. Called from the frame (WorldTextRenderMixin) */
    public static void emitGizmos(Minecraft client) {
        if (client == null || client.level == null || !active()) return;
        syncGeneration(DojoState.generation());
        if (order.isEmpty()) return;

        // From the crosshair to the oldest block and from there to the next
        Vec3 first = Vec3.atCenterOf(order.get(0));
        GizmoProperties toFirst = Gizmos.line(WorldTextRenderer.crosshair(), first, LINE_ARGB, LINE_WIDTH);
        toFirst.setAlwaysOnTop();
        if (order.size() >= 2) {
            GizmoProperties toSecond = Gizmos.line(first, Vec3.atCenterOf(order.get(1)), LINE_ARGB, LINE_WIDTH);
            toSecond.setAlwaysOnTop();
        }

        long now = System.currentTimeMillis();
        for (BlockPos pos : order) {
            Long end = endTimes.get(pos);
            if (end == null) continue;
            WorldTextRenderer.renderGizmoLabel(text(secondsLeft(end, now)), pos, TEXT_ARGB);
        }
    }
}
