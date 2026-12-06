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
 * Dojo > Control helper (Idee und Regeln von Skyblocker, ControlTestHelper): Im Test of Control laeuft ein Wither-Skelett herum, das man mit dem Bogen treffen muss.
 * Der Pfeil braucht Zeit, das Skelett laeuft weiter - zielt man auf das Skelett, trifft man hinter ihm vorbei. Der Helfer zeichnet einen Kasten dorthin, wo man hinzielen
 * muss: ein Stueck vor das Skelett, so weit, wie es sich in der Zeit des Pfeils und der Laufzeit zum Server (Ping) weiterbewegt. Zeigt das Fadenkreuz in den Kasten,
 * wird er gruen.
 *
 * Alle drei Ticks wird gemessen, wie weit das Skelett gelaufen ist (die Hoehe nur zu einem Zehntel: Es huepft, aber das Ziel ist die Mitte); im Bild fliesst der
 * Kasten zwischen der letzten und der vorletzten Messung hin und her, damit er nicht ruckt. Die Rechnung ist rein und ohne Spiel pruefbar. Gemerkt wird nur die Nummer
 * des Skeletts, nicht das Skelett - sonst hielte die Mod nach dem Test die ganze Welt fest.
 */
public final class DojoControl {

    /** So viele Ticks liegen zwischen zwei Messungen (Skyblocker: alle 3 Ticks) und so viele Millisekunden sind das */
    static final int UPDATE_TICKS = 3;
    static final long UPDATE_MS = 150L;
    /** Der Kasten ist einen Block gross, um die Zielstelle herum */
    static final double HALF_BOX = 0.5;
    /** So weit sucht der Blick nach dem Kasten (Bloecke) */
    static final double LOOK_RANGE = 30.0;
    /** Das Skelett zaehlt nur, wenn es beim ersten Sehen so nah ist (Bloecke waagrecht, senkrecht) - wie bei Skyblocker */
    private static final double NEAR_SQR = 50.0 * 50.0;
    private static final double NEAR_Y = 5.0;
    private static final float LINE_WIDTH = 3.0F;
    /** Gruen, wenn man hinschaut, sonst hellgrau */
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

    // ------------------------------------------------------------------ rein

    /** Wie weit das Skelett seit der letzten Messung gelaufen ist; die Hoehe zaehlt nur zu einem Zehntel (Skyblocker) */
    static Vec3 movement(Vec3 now, Vec3 last) {
        return now.subtract(last).multiply(1.0, 0.1, 1.0);
    }

    /** Wohin das Skelett bis zum Treffer weiterlaeuft: die Bewegung, vergroessert um die Zeit bis zur naechsten Messung (3 Ticks = 0,15 s) und den Ping in Sekunden */
    static Vec3 lead(Vec3 movement, double pingSeconds) {
        return movement.scale(1.0 + UPDATE_TICKS / 20.0 + Math.max(0.0, pingSeconds));
    }

    /** Wie weit die Zeit zwischen zwei Messungen schon gelaufen ist, von 0 bis 1 (bei Verzug nicht weiter: ein Zittern des Takts soll den Kasten nicht wegtragen) */
    static double updatePercent(long now, long lastUpdate) {
        double p = (double) (now - lastUpdate) / UPDATE_MS;
        return Math.max(0.0, Math.min(1.0, p));
    }

    /** Die Zielstelle: die Augen des Skeletts plus der Vorhalt, gemischt aus der letzten und der vorletzten Messung */
    static Vec3 aim(Vec3 eye, Vec3 pingOffset, Vec3 lastPingOffset, double percent) {
        return eye.add(pingOffset.scale(percent)).add(lastPingOffset.scale(1.0 - percent));
    }

    /** Der Kasten um die Zielstelle */
    static AABB boxAround(Vec3 centre) {
        return new AABB(centre.add(-HALF_BOX, -HALF_BOX, -HALF_BOX), centre.add(HALF_BOX, HALF_BOX, HALF_BOX));
    }

    /** Zeigt der Blick (von den Augen aus in Blickrichtung, {@link #LOOK_RANGE} Bloecke weit) in den Kasten? */
    static boolean looking(AABB box, Vec3 eye, Vec3 view) {
        return box.clip(eye, eye.add(view.scale(LOOK_RANGE))).isPresent();
    }

    /** Die Farbe des Kastens: gruen, wenn man hinschaut, sonst hellgrau */
    static int colour(boolean looking) {
        return looking ? LOOKING_ARGB : IDLE_ARGB;
    }

    /**
     * Welches Skelett gilt: das bisherige, solange es da ist; sonst das mit der kleinsten Nummer (das zuerst angelegte - Hypixel vergibt die Nummern aufsteigend);
     * -1, wenn keins da ist.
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

    /** Ein neuer Test macht alles ungueltig. Gibt zurueck, ob geleert wurde */
    static boolean syncGeneration(int current) {
        if (current == generation) return false;
        int keep = current;
        clear();
        generation = keep;
        return true;
    }

    /** Die Nummer des Skeletts, dem gefolgt wird, oder -1 (fuer den Test) */
    static int selectedId() {
        return selectedId;
    }

    // ------------------------------------------------------------------ Spiel

    /** Laeuft der Helfer gerade: eingeschaltet, in der Arena und im Test of Control? */
    public static boolean active() {
        return FeatureGate.dojoControl() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.CONTROL;
    }

    /** Einmal je Tick aus der Mob-Markierung gerufen; gemessen wird bei jedem dritten */
    public static void tick(Minecraft client) {
        if (client == null || client.level == null || client.player == null || !active()) return;
        syncGeneration(DojoState.generation());
        if (++ticks < UPDATE_TICKS) return;
        ticks = 0;

        // Welches Skelett: das bisherige, solange es da ist, sonst das zuerst angelegte in der Naehe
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

    /** Den Kasten zeichnen. Aus dem Bild gerufen (WorldTextRenderMixin) */
    public static void emitGizmos(Minecraft client, float partialTicks) {
        if (client == null || client.level == null || client.player == null || !active()) return;
        syncGeneration(DojoState.generation());
        // Erst nach drei Messungen: Die Vorhalte der letzten und der vorletzten gehoeren zusammen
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
