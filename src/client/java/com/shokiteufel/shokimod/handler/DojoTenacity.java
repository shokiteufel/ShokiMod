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
 * Dojo > Tenacity helper (Idee und Regeln von Skyblocker, TenacityTestHelper): Im Test of Tenacity fliegen Feuerbaelle auf den Spieler zu, jeder ein Armor Stand.
 * Der Helfer zieht fuer jeden eine rote Linie in seine Flugrichtung und faerbt den Block rot, in den er einschlaegt - so sieht man, welchen Bahnen man ausweichen muss.
 *
 * Die Richtung ist die Strecke vom Ort, an dem der Feuerball auftauchte, bis dorthin, wo er jetzt ist. Die Flammen-Partikel, die er hinter sich laesst, verschieben die
 * ganze Linie um den Versatz zwischen Partikel und Armor Stand (der Armor Stand sitzt neben der sichtbaren Flamme). Wie bei Skyblocker gilt jeder Armor Stand in der
 * Arena als Feuerball.
 *
 * Gemerkt werden nur Nummern und Orte, nicht die Armor Stands selbst - sonst hielte die Mod nach dem Test die Welt fest. Die Linien werden im Tick berechnet (der
 * Strahl bis zum Block ist teuer), im Bild nur gezeichnet. Die Rechnung ist rein und ohne Spiel pruefbar.
 */
public final class DojoTenacity {

    /** Eine Linie muss mindestens so lang sein (Bloecke), sonst fehlt die Richtung (Skyblocker: 0,02) */
    static final double MIN_DISTANCE = 0.02;
    /** So lang wird die Linie gezogen (Bloecke): weit genug, um jede Wand der Arena zu treffen */
    static final double LINE_LENGTH = 100.0;
    /** So weit darf ein Partikel von einem Feuerball entfernt sein, um zu ihm zu gehoeren (Bloecke) */
    static final double PARTICLE_RANGE = 50.0;
    /** Ein Armor Stand zaehlt nur, wenn er beim Auftauchen so nah ist (Bloecke waagrecht, senkrecht) - wie bei Skyblocker */
    private static final double NEAR_SQR = 50.0 * 50.0;
    private static final double NEAR_Y = 5.0;
    private static final int LINE_ARGB = 0xFFFF0000;
    private static final int HIT_ARGB = 0x80FF0000;
    private static final float LINE_WIDTH = 3.0F;
    private static final int LOG_MAX = 5;

    /** Eine berechnete Bahn: von wo bis wo, und der Block, in den sie einschlaegt (oder null) */
    private record Path(Vec3 from, Vec3 to, BlockPos hit) {
    }

    /** Der Ort je Feuerball (Nummer), an dem er auftauchte, und der Versatz seiner Flammen-Partikel */
    private static final Map<Integer, Vec3> starts = new HashMap<>();
    private static final Map<Integer, Vec3> offsets = new HashMap<>();
    /** Die Bahnen dieses Ticks, fuer das Bild */
    private static List<Path> paths = new ArrayList<>();
    private static int generation = -1;
    private static int loggedBalls = 0;
    private static int loggedParticles = 0;

    private DojoTenacity() {
    }

    // ------------------------------------------------------------------ rein

    /** Liegt ein Armor Stand beim Auftauchen nah genug am Spieler (Abstaende zum Spieler)? */
    static boolean spawnNear(double dx, double dy, double dz) {
        return dx * dx + dz * dz < NEAR_SQR && Math.abs(dy) < NEAR_Y;
    }

    /**
     * Die Linie eines Feuerballs: von seinem Startort (um den Versatz verschoben) in Richtung seiner jetzigen Lage, {@link #LINE_LENGTH} Bloecke lang. null, wenn er sich
     * noch nicht weit genug bewegt hat, um eine Richtung zu haben. Der Versatz verschiebt die Linie als Ganzes.
     */
    static Vec3[] trajectory(Vec3 start, Vec3 current, Vec3 offset) {
        Vec3 from = start.add(offset);
        Vec3 delta = current.add(offset).subtract(from);
        if (delta.length() <= MIN_DISTANCE) return null;
        return new Vec3[]{from, from.add(delta.normalize().scale(LINE_LENGTH))};
    }

    /** Der Feuerball, zu dem ein Partikel gehoert: der naechste unter {@link #PARTICLE_RANGE} Bloecken; -1, wenn keiner nah genug ist */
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

    /** Der Versatz zwischen dem Partikel und dem Armor Stand */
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

    /** Ein neuer Test macht alles ungueltig. Gibt zurueck, ob geleert wurde */
    static boolean syncGeneration(int current) {
        if (current == generation) return false;
        clear();
        generation = current;
        return true;
    }

    // ------------------------------------------------------------------ Spiel

    /** Laeuft der Helfer gerade: eingeschaltet, in der Arena und im Test of Tenacity? */
    public static boolean active() {
        return FeatureGate.dojoTenacity() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.TENACITY;
    }

    /** Beim Start der Mod anmelden (nach PaketBus.init): neue und verschwundene Armor Stands und die Flammen-Partikel */
    public static void init() {
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> onLoad(entity));
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> onUnload(entity));
        PaketBus.abonnieren(ClientboundLevelParticlesPacket.class, PaketPhase.VOR, "Dojo Partikel", (p, k) -> onParticle(p));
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

    /** Einmal je Tick aus der Mob-Markierung gerufen: die Bahnen neu berechnen (Strahl bis zum ersten Block) */
    public static void tick(Minecraft client) {
        if (client == null || client.level == null || client.player == null || !active()) return;
        syncGeneration(DojoState.generation());
        List<Path> next = new ArrayList<>();
        for (Iterator<Map.Entry<Integer, Vec3>> it = starts.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Vec3> e = it.next();
            Entity ball = client.level.getEntity(e.getKey());
            if (!(ball instanceof ArmorStand) || ball.isRemoved()) {
                // Nicht mehr da (das Entladen kam nicht an): vergessen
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

    /** Linien und Einschlagbloecke zeichnen. Aus dem Bild gerufen (WorldTextRenderMixin) */
    public static void emitGizmos(Minecraft client) {
        if (client == null || client.level == null || paths.isEmpty() || !active()) return;
        for (Path path : paths) {
            // Wie bei Skyblocker nicht durch Waende (ohne setAlwaysOnTop); die Bahn endet an der Wand, in die sie einschlaegt
            Vec3 to = path.hit() == null ? path.to() : Vec3.atCenterOf(path.hit());
            Gizmos.line(path.from(), to, LINE_ARGB, LINE_WIDTH);
            if (path.hit() != null) Gizmos.cuboid(path.hit(), GizmoStyle.fill(HIT_ARGB));
        }
    }
}
