package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.scanner.PerformanceState;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Dojo > Control helper (idea and rules from Skyblocker, ControlTestHelper): In the Test of Control a wither skeleton walks around that you have to hit with the bow.
 * The arrow needs time, the skeleton keeps walking - if you aim at the skeleton, you shoot past behind it. The helper draws a box where you have to
 * aim: a bit ahead of the skeleton, as far as it moves on during the arrow's flight time and the travel time to the server (ping). If the crosshair points into the box,
 * it turns green.
 *
 * Every three ticks it is measured how far the skeleton has walked (the height only to one tenth: it hops, but the target is the middle); on screen the
 * box flows between the last and the second-to-last reading so that it does not jerk. The calculation is pure and testable without the game. Only the number
 * of the skeleton is remembered, not the skeleton - otherwise the mod would hold on to the whole world after the test.
 */
public final class DojoControl {

    /** This many ticks lie between two readings (Skyblocker: every 3 ticks), and this many milliseconds that is */
    static final int UPDATE_TICKS = 3;
    static final long UPDATE_MS = 150L;
    /** The box is one block in size, around the target spot */
    static final double HALF_BOX = 0.5;
    /** This far the line of sight searches for the box (blocks) */
    static final double LOOK_RANGE = 30.0;
    /** The skeleton only counts if it is this close when first seen (blocks horizontally, vertically) - as in Skyblocker */
    private static final double NEAR_SQR = 50.0 * 50.0;
    private static final double NEAR_Y = 5.0;
    private static final float LINE_WIDTH = 3.0F;
    /** Green when you look at it, otherwise light gray */
    private static final int LOOKING_ARGB = 0xFF00FF00;
    private static final int IDLE_ARGB = 0xFFC0C0C0;
    private static final int LOG_MAX = 6;

    private static int selectedId = -1;
    private static Vec3 lastPos = null;
    private static long lastUpdate = -1L;
    private static Vec3 pingOffset = null;
    private static Vec3 lastPingOffset = null;
    private static int ticks = 0;
    private static int generation = -1;
    private static int logged = 0;

    private DojoControl() {
    }

    // ------------------------------------------------------------------ pure

    /** How far the skeleton has walked since the last reading; the height only counts to one tenth (Skyblocker) */
    static Vec3 movement(Vec3 now, Vec3 last) {
        return now.subtract(last).multiply(1.0, 0.1, 1.0);
    }

    /** Where the skeleton walks on to until the hit: the movement, enlarged by the time until the next reading (3 ticks = 0.15 s) and the ping in seconds */
    static Vec3 lead(Vec3 movement, double pingSeconds) {
        return movement.scale(1.0 + UPDATE_TICKS / 20.0 + Math.max(0.0, pingSeconds));
    }

    /** How much of the time between two readings has already passed, from 0 to 1 (no further on delay: a jitter in the timing should not carry the box away) */
    static double updatePercent(long now, long lastUpdate) {
        double p = (double) (now - lastUpdate) / UPDATE_MS;
        return Math.max(0.0, Math.min(1.0, p));
    }

    /** The target spot: the skeleton's eyes plus the lead, blended from the last and the second-to-last reading */
    static Vec3 aim(Vec3 eye, Vec3 pingOffset, Vec3 lastPingOffset, double percent) {
        return eye.add(pingOffset.scale(percent)).add(lastPingOffset.scale(1.0 - percent));
    }

    /** The box around the target spot */
    static AABB boxAround(Vec3 centre) {
        return new AABB(centre.add(-HALF_BOX, -HALF_BOX, -HALF_BOX), centre.add(HALF_BOX, HALF_BOX, HALF_BOX));
    }

    /** Does the view (from the eyes in the look direction, {@link #LOOK_RANGE} blocks far) point into the box? */
    static boolean looking(AABB box, Vec3 eye, Vec3 view) {
        return box.clip(eye, eye.add(view.scale(LOOK_RANGE))).isPresent();
    }

    /** The color of the box: green when you look at it, otherwise light gray */
    static int colour(boolean looking) {
        return looking ? LOOKING_ARGB : IDLE_ARGB;
    }

    /**
     * Which skeleton applies: the previous one as long as it is there; otherwise the one with the smallest number (the one created first - Hypixel assigns the numbers in ascending order);
     * -1 if none is there.
     */
    static int chooseId(int current, boolean currentAlive, List<Integer> candidates) {
        if (current >= 0 && currentAlive) return current;
        int best = -1;
        for (int id : candidates) {
            if (best < 0 || id < best) best = id;
        }
        return best;
    }

    static void clear() {
        selectedId = -1;
        lastPos = null;
        lastUpdate = -1L;
        pingOffset = null;
        lastPingOffset = null;
        ticks = 0;
        generation = -1;
        logged = 0;
    }

    /** A new test invalidates everything. Returns whether it was cleared */
    static boolean syncGeneration(int current) {
        if (current == generation) return false;
        int keep = current;
        clear();
        generation = keep;
        return true;
    }

    /** The number of the skeleton being followed, or -1 (for the test) */
    static int selectedId() {
        return selectedId;
    }

    // ------------------------------------------------------------------ Game

    /** Is the helper currently running: switched on, in the arena and in the Test of Control? */
    public static boolean active() {
        return FeatureGate.dojoControl() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.CONTROL;
    }

    /** Called once per tick from the mob highlighting; a reading is taken on every third */
    public static void tick(Minecraft client) {
        if (client == null || client.level == null || client.player == null || !active()) return;
        syncGeneration(DojoState.generation());
        if (++ticks < UPDATE_TICKS) return;
        ticks = 0;

        // Which skeleton: the previous one as long as it is there, otherwise the nearby one created first
        boolean alive = false;
        List<Integer> candidates = new ArrayList<>();
        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof WitherSkeleton)) continue;
            if (e.getId() == selectedId && !e.isRemoved()) alive = true;
            else if (nearEnough(client, e)) candidates.add(e.getId());
        }
        int chosen = chooseId(selectedId, alive, candidates);
        if (chosen != selectedId) {
            selectedId = chosen;
            lastPos = null;
            lastUpdate = -1L;
            pingOffset = null;
            lastPingOffset = null;
            if (chosen >= 0 && logged < LOG_MAX) {
                logged++;
                ShokiMod.LOGGER.info("[Dojo] Control: following wither skeleton #{} ({} candidates), ping {} ms", chosen, candidates.size(), PerformanceState.ping());
            }
        }
        if (selectedId < 0) return;
        Entity skeleton = client.level.getEntity(selectedId);
        if (skeleton == null) return;

        if (lastPos != null) {
            lastPingOffset = pingOffset;
            double pingSeconds = Math.max(0, PerformanceState.ping()) / 1000.0;
            pingOffset = lead(movement(skeleton.position(), lastPos), pingSeconds);
        }
        lastPos = skeleton.position();
        lastUpdate = System.currentTimeMillis();
    }

    private static boolean nearEnough(Minecraft client, Entity e) {
        double dx = e.getX() - client.player.getX();
        double dz = e.getZ() - client.player.getZ();
        return dx * dx + dz * dz < NEAR_SQR && Math.abs(e.getY() - client.player.getY()) < NEAR_Y;
    }

    /** Draw the box. Called from the frame (WorldTextRenderMixin) */
    public static void emitGizmos(Minecraft client, float partialTicks) {
        if (client == null || client.level == null || client.player == null || !active()) return;
        syncGeneration(DojoState.generation());
        // Only after three readings: the leads of the last and the second-to-last belong together
        if (selectedId < 0 || pingOffset == null || lastPingOffset == null) return;
        Entity skeleton = client.level.getEntity(selectedId);
        if (!(skeleton instanceof WitherSkeleton) || skeleton.isRemoved()) return;

        Vec3 eye = skeleton.getEyePosition(partialTicks);
        Vec3 target = aim(eye, pingOffset, lastPingOffset, updatePercent(System.currentTimeMillis(), lastUpdate));
        AABB box = boxAround(target);
        boolean looking = looking(box, client.player.getEyePosition(partialTicks), client.player.getViewVector(partialTicks));
        GizmoProperties outline = Gizmos.cuboid(box, GizmoStyle.stroke(colour(looking), LINE_WIDTH));
        outline.setAlwaysOnTop();
    }
}
