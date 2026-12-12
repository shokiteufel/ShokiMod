package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.SlayerCategory.SpawnParticleMode;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The particles with which a slayer boss appears: hide them, or always show them despite Sodium Extra.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code HideSlayerSpawnParticles}, "Spawn Particles"). The rule from there: when the last quest mob dies,
 * three kinds of particles rise in its place - white (enchant), purple (witch) and the "Slayer specific" ones (entity_effect, colored differently per slayer).
 * They only apply while you have a slayer quest, and only near a mob that has just died (here: a bit over two blocks, for three seconds).
 *
 * Unlike SkyHanni, which can only hide them, every kind has three positions here: as it is, hide, or always show. "Always show"
 * goes the same way as "Show always" in the Particles tab ({@link ParticleForce}): the particle is created by the mod itself before Sodium Extra
 * can cancel the kind - whoever has switched off "Enchantment" or "Witch" there still sees the spawn.
 *
 * The question is asked on the main thread when a packet arrives ({@link ParticleHider#decide}); the dead mobs are searched for by a tick every two ticks, only
 * as long as a setting intervenes and a quest is running.
 */
public final class SlayerSpawnParticles {

    /** The three kinds as SkyHanni names them: "White", "Purple", "Slayer Specific" */
    enum Kind { WHITE, PURPLE, SLAYER }

    /** This is how long a mob counts as having just died */
    static final long DEATH_MEMORY_MILLIS = 3_000L;
    /** Square of the distance up to which a particle belongs to the death (SkyHanni: under 5) */
    static final double NEAR_DISTANCE_SQ = 5.0;
    private static final int MAX_DEATHS = 32;
    private static final int SCAN_EVERY_TICKS = 2;
    private static final int QUEST_EVERY_TICKS = 10;
    /** Farther away than that you do not see the spawn */
    private static final double SCAN_RANGE_SQ = 48.0 * 48.0;
    private static final String QUEST_LINE = "Slayer Quest";

    private static final double[] deathX = new double[MAX_DEATHS];
    private static final double[] deathY = new double[MAX_DEATHS];
    private static final double[] deathZ = new double[MAX_DEATHS];
    private static final long[] deathAt = new long[MAX_DEATHS];
    private static int deaths = 0;
    private static int nextSlot = 0;
    /** Which mobs are already noted as dead (ID and time) - a dead mob stays standing for a while */
    private static final Map<Integer, Long> noted = new HashMap<>();

    private static boolean questActive = false;
    private static int ticks = 0;
    private static Object lastLevel = null;

    /** How many packets were hidden, how many were forced through - for checking */
    private static int hidden = 0;
    private static int forced = 0;

    private SlayerSpawnParticles() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SlayerSpawnParticles::tick);
    }

    public static int hidden() {
        return hidden;
    }

    public static int forced() {
        return forced;
    }

    /** Which kind is this? The name of the particle type without "minecraft:" - or null if it is none of the three */
    static Kind kindOf(String type) {
        if (type == null) return null;
        return switch (type) {
            case "enchant" -> Kind.WHITE;
            case "witch" -> Kind.PURPLE;
            case "entity_effect" -> Kind.SLAYER;
            default -> null;
        };
    }

    /** What the setting says for this kind */
    static SpawnParticleMode modeOf(Kind kind, ModConfig.SlayerCategory c) {
        return switch (kind) {
            case WHITE -> c.spawnWhite;
            case PURPLE -> c.spawnPurple;
            case SLAYER -> c.spawnSlayer;
        };
    }

    /** What should happen to the packet if it belongs to a death and the position is as follows */
    static ParticleHider.Action actionFor(SpawnParticleMode mode) {
        if (mode == SpawnParticleMode.HIDE) return ParticleHider.Action.HIDE;
        if (mode == SpawnParticleMode.SHOW_ALWAYS) return ParticleHider.Action.FORCE;
        return ParticleHider.Action.NONE;
    }

    // ---------------------------------------------------------------- dead mobs

    /** Note a death; the list is a ring, the oldest entry is overwritten */
    static void recordDeath(double x, double y, double z, long now) {
        deathX[nextSlot] = x;
        deathY[nextSlot] = y;
        deathZ[nextSlot] = z;
        deathAt[nextSlot] = now;
        nextSlot = (nextSlot + 1) % MAX_DEATHS;
        if (deaths < MAX_DEATHS) deaths++;
    }

    /** Is a death of the last three seconds close enough to the point? */
    static boolean nearRecentDeath(double x, double y, double z, long now) {
        for (int i = 0; i < deaths; i++) {
            if (now - deathAt[i] > DEATH_MEMORY_MILLIS) continue;
            double dx = deathX[i] - x;
            double dy = deathY[i] - y;
            double dz = deathZ[i] - z;
            if (dx * dx + dy * dy + dz * dz < NEAR_DISTANCE_SQ) return true;
        }
        return false;
    }

    /** For the test: forget everything */
    static void resetForTest() {
        deaths = 0;
        nextSlot = 0;
        noted.clear();
        questActive = false;
        ticks = 0;
        lastLevel = null;
        hidden = 0;
        forced = 0;
    }

    /** Is a slayer quest visible under the heading of the sidebar? The line is called "Slayer Quest" */
    static boolean questIn(List<String> sidebarLines) {
        for (String line : sidebarLines) {
            if (QUEST_LINE.equals(ScoreboardUtils.stripColor(line).trim())) return true;
        }
        return false;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.slayerSpawnParticles()) {
            questActive = false;
            return;
        }
        if (client.player == null || client.level == null || !GameState.Server.isSkyblock()) {
            questActive = false;
            return;
        }
        // A new world forgets everything
        if (client.level != lastLevel) {
            lastLevel = client.level;
            deaths = 0;
            nextSlot = 0;
            noted.clear();
            questActive = false;
        }
        ticks++;
        if (ticks % QUEST_EVERY_TICKS == 0) {
            List<String> lines = ScoreboardUtils.getSidebarLines(client);
            // If the sidebar is not there right now, the last state applies
            if (!lines.isEmpty()) questActive = questIn(lines);
        }
        if (!questActive || ticks % SCAN_EVERY_TICKS != 0) return;

        long now = System.currentTimeMillis();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof Mob mob) || !mob.isDeadOrDying()) continue;
            if (mob.distanceToSqr(client.player) > SCAN_RANGE_SQ) continue;
            if (noted.putIfAbsent(mob.getId(), now) == null) {
                recordDeath(mob.getX(), mob.getY(), mob.getZ(), now);
            }
        }
        // Whatever lies further back than the memory time is forgotten - the list stays small
        Iterator<Map.Entry<Integer, Long>> it = noted.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue() > 2 * DEATH_MEMORY_MILLIS) it.remove();
        }
    }

    /**
     * What should happen to this particle packet. Called from the hook in {@link ParticleHider#decide} - for every packet, which is why the
     * cheap checks come first: whether a setting intervenes and whether a quest is running.
     */
    static ParticleHider.Action decide(ClientboundLevelParticlesPacket packet) {
        ModConfig.SlayerCategory c = ModConfig.INSTANCE.slayer;
        if (!c.anySpawnParticle() || !questActive) return ParticleHider.Action.NONE;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !client.isSameThread()) return ParticleHider.Action.NONE;
        try {
            ParticleOptions options = ParticlePacketView.particle(packet);
            String type = String.valueOf(BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType())).replace("minecraft:", "");
            Kind kind = kindOf(type);
            if (kind == null) return ParticleHider.Action.NONE;
            ParticleHider.Action action = actionFor(modeOf(kind, c));
            if (action == ParticleHider.Action.NONE) return action;
            if (!nearRecentDeath(ParticlePacketView.x(packet), ParticlePacketView.y(packet), ParticlePacketView.z(packet),
                    System.currentTimeMillis())) {
                return ParticleHider.Action.NONE;
            }
            if (action == ParticleHider.Action.HIDE) hidden++;
            else forced++;
            return action;
        } catch (RuntimeException | LinkageError e) {
            return ParticleHider.Action.NONE;
        }
    }
}
