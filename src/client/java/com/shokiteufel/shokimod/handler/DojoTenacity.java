package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.paket.PaketBus;
import com.shokiteufel.shokimod.paket.PaketPhase;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Dojo > Tenacity helper (idea and rules from Skyblocker, TenacityTestHelper): In the Test of Tenacity fireballs fly towards the player, each one an armor stand.
 * The helper draws a red line for each in its flight direction and colors the block it hits red - that way you see which paths you have to dodge.
 *
 * The direction is the stretch from the spot where the fireball appeared to where it is now. The flame particles it leaves behind shift the
 * whole line by the offset between particle and armor stand (the armor stand sits beside the visible flame). As in Skyblocker, every armor stand in the
 * arena counts as a fireball.
 *
 * Only numbers and positions are remembered, not the armor stands themselves - otherwise the mod would hold on to the world after the test. The lines are calculated in the tick (the
 * ray to the block is expensive) and only drawn in the frame. The calculation is pure and testable without the game.
 */
public final class DojoTenacity {

    /** A line has to be at least this long (blocks), otherwise the direction is missing (Skyblocker: 0.02) */
    static final double MIN_DISTANCE = 0.02;
    /** This long the line is drawn (blocks): far enough to hit every wall of the arena */
    static final double LINE_LENGTH = 100.0;
    /** A particle may be this far from a fireball to belong to it (blocks) */
    static final double PARTICLE_RANGE = 50.0;
    /** An armor stand only counts if it is this close when it appears (blocks horizontally, vertically) - as in Skyblocker */
    private static final double NEAR_SQR = 50.0 * 50.0;
    private static final double NEAR_Y = 5.0;
    private static final int LINE_ARGB = 0xFFFF0000;
    private static final int HIT_ARGB = 0x80FF0000;
    private static final float LINE_WIDTH = 3.0F;
    private static final int LOG_MAX = 5;

    /** A calculated path: from where to where, and the block it hits (or null) */
    private record Path(Vec3 from, Vec3 to, BlockPos hit) {
    }

    /** The spot per fireball (number) where it appeared, and the offset of its flame particles */
    private static final Map<Integer, Vec3> starts = new HashMap<>();
    private static final Map<Integer, Vec3> offsets = new HashMap<>();
    /** The paths of this tick, for the frame */
    private static List<Path> paths = new ArrayList<>();
    private static int generation = -1;
    private static int loggedBalls = 0;
    private static int loggedParticles = 0;

    private DojoTenacity() {
    }

    // ------------------------------------------------------------------ pure

    /** Is an armor stand close enough to the player when it appears (distances to the player)? */
    static boolean spawnNear(double dx, double dy, double dz) {
        return dx * dx + dz * dz < NEAR_SQR && Math.abs(dy) < NEAR_Y;
    }

    /**
     * The line of a fireball: from its starting spot (shifted by the offset) towards its current position, {@link #LINE_LENGTH} blocks long. null if it
     * has not yet moved far enough to have a direction. The offset shifts the line as a whole.
     */
    static Vec3[] trajectory(Vec3 start, Vec3 current, Vec3 offset) {
        Vec3 from = start.add(offset);
        Vec3 delta = current.add(offset).subtract(from);
        if (delta.length() <= MIN_DISTANCE) return null;
        return new Vec3[]{from, from.add(delta.normalize().scale(LINE_LENGTH))};
    }

    /** The fireball a particle belongs to: the closest one under {@link #PARTICLE_RANGE} blocks; -1 if none is close enough */
    static int nearestFireball(Vec3 particle, Map<Integer, Vec3> positions) {
        int best = -1;
        double bestDistance = PARTICLE_RANGE;
        for (Map.Entry<Integer, Vec3> e : positions.entrySet()) {
            double d = e.getValue().distanceTo(particle);
            if (d < bestDistance) {
                bestDistance = d;
                best = e.getKey();
            }
        }
        return best;
    }

    /** The offset between the particle and the armor stand */
    static Vec3 offsetFor(Vec3 particle, Vec3 fireball) {
        return particle.subtract(fireball);
    }

    static void track(int id, Vec3 position) {
        starts.put(id, position);
    }

    static void untrack(int id) {
        starts.remove(id);
        offsets.remove(id);
    }

    static Map<Integer, Vec3> starts() {
        return starts;
    }

    static Map<Integer, Vec3> offsets() {
        return offsets;
    }

    static void clear() {
        starts.clear();
        offsets.clear();
        paths = new ArrayList<>();
        generation = -1;
        loggedBalls = 0;
        loggedParticles = 0;
    }

    /** A new test invalidates everything. Returns whether it was cleared */
    static boolean syncGeneration(int current) {
        if (current == generation) return false;
        clear();
        generation = current;
        return true;
    }

    // ------------------------------------------------------------------ Game

    /** Is the helper currently running: switched on, in the arena and in the Test of Tenacity? */
    public static boolean active() {
        return FeatureGate.dojoTenacity() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.TENACITY;
    }

    /** Register at mod startup (after PaketBus.init): new and vanished armor stands and the flame particles */
    public static void init() {
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> onLoad(entity));
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> onUnload(entity));
        PaketBus.abonnieren(ClientboundLevelParticlesPacket.class, PaketPhase.VOR, "Dojo particles", (p, k) -> onParticle(p));
    }

    private static void onLoad(Entity entity) {
        if (!(entity instanceof ArmorStand) || !active()) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        if (!spawnNear(entity.getX() - client.player.getX(), entity.getY() - client.player.getY(), entity.getZ() - client.player.getZ())) return;
        syncGeneration(DojoState.generation());
        track(entity.getId(), entity.position());
        if (loggedBalls < LOG_MAX) {
            loggedBalls++;
            ShokiMod.LOGGER.info("[Dojo] Tenacity: fireball #{} appeared at {} {} {}", entity.getId(),
                    String.format(Locale.ROOT, "%.1f", entity.getX()), String.format(Locale.ROOT, "%.1f", entity.getY()), String.format(Locale.ROOT, "%.1f", entity.getZ()));
        }
    }

    private static void onUnload(Entity entity) {
        if (entity instanceof ArmorStand) untrack(entity.getId());
    }

    private static void onParticle(ClientboundLevelParticlesPacket packet) {
        if (starts.isEmpty() || !active()) return;
        ParticleOptions options = ParticlePacketView.particle(packet);
        if (options == null || !ParticleTypes.FLAME.equals(options.getType())) return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        Vec3 particle = new Vec3(ParticlePacketView.x(packet), ParticlePacketView.y(packet), ParticlePacketView.z(packet));
        Map<Integer, Vec3> positions = new HashMap<>();
        for (Integer id : starts.keySet()) {
            Entity ball = client.level.getEntity(id);
            if (ball != null && !ball.isRemoved()) positions.put(id, ball.position());
        }
        int id = nearestFireball(particle, positions);
        if (id < 0) return;
        Vec3 offset = offsetFor(particle, positions.get(id));
        offsets.put(id, offset);
        if (loggedParticles < LOG_MAX) {
            loggedParticles++;
            ShokiMod.LOGGER.info("[Dojo] Tenacity: flame particle belongs to fireball #{}, offset {} {} {}", id,
                    String.format(Locale.ROOT, "%.2f", offset.x), String.format(Locale.ROOT, "%.2f", offset.y), String.format(Locale.ROOT, "%.2f", offset.z));
        }
    }

    /** Called once per tick from the mob highlighting: recalculate the paths (ray up to the first block) */
    public static void tick(Minecraft client) {
        if (client == null || client.level == null || client.player == null || !active()) return;
        syncGeneration(DojoState.generation());
        List<Path> next = new ArrayList<>();
        for (Iterator<Map.Entry<Integer, Vec3>> it = starts.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Vec3> e = it.next();
            Entity ball = client.level.getEntity(e.getKey());
            if (!(ball instanceof ArmorStand) || ball.isRemoved()) {
                // No longer there (the unload did not arrive): forget
                offsets.remove(e.getKey());
                it.remove();
                continue;
            }
            Vec3 offset = offsets.getOrDefault(e.getKey(), Vec3.ZERO);
            Vec3[] line = trajectory(e.getValue(), ball.position(), offset);
            if (line == null) continue;
            BlockPos hit = null;
            HitResult result = client.level.clip(new ClipContext(line[0], line[1], ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, ball));
            if (result.getType() == HitResult.Type.BLOCK && result instanceof BlockHitResult block) hit = block.getBlockPos();
            next.add(new Path(line[0], line[1], hit));
        }
        paths = next;
    }

    /** Draw lines and impact blocks. Called from the frame (WorldTextRenderMixin) */
    public static void emitGizmos(Minecraft client) {
        if (client == null || client.level == null || paths.isEmpty() || !active()) return;
        for (Path path : paths) {
            // As in Skyblocker not through walls (without setAlwaysOnTop); the path ends at the wall it hits
            Vec3 to = path.hit() == null ? path.to() : Vec3.atCenterOf(path.hit());
            Gizmos.line(path.from(), to, LINE_ARGB, LINE_WIDTH);
            if (path.hit() != null) Gizmos.cuboid(path.hit(), GizmoStyle.fill(HIT_ARGB));
        }
    }
}
