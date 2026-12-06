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
 * Dojo > Mastery helper (Idee und Regeln von Skyblocker, MasteryTestHelper): Im Test of Mastery erscheinen gruene Wollbloecke, die man mit dem Bogen treffen muss, bevor
 * sie nach gut sechseinhalb Sekunden rot werden. Der Helfer zeichnet den Weg - eine Linie vom Fadenkreuz zum aeltesten Block und weiter zum naechsten - und schreibt
 * ueber jeden Block, wie viele Sekunden bleiben, bis man loslassen muss: Die Laufzeit zum Server (Ping) und der Flug des Pfeils (60 Bloecke je Sekunde bei vollem Zug)
 * sind schon abgezogen.
 *
 * Die Bloecke kommen von {@link DojoBlocks} (Block-Updates): ein gruener Wollblock kommt hinten in die Reihe, ein Block, der zu Luft wird, faellt heraus. Die Rechnung ist
 * rein und ohne Spiel pruefbar; den Ping liefert PerformanceState (alle zwei Sekunden selbst gemessen).
 */
public final class DojoMastery {

    /** Wie lange ein gruener Block steht, bevor er rot wird (Skyblocker: 6550 ms) */
    static final long BLOCK_LIFE_MS = 6_550L;
    /** Wie schnell ein voll gespannter Pfeil fliegt, in Bloecken je Sekunde (Skyblocker: etwa 60) */
    static final double ARROW_BLOCKS_PER_SECOND = 60.0;
    /** Linien hellgrau (Skyblocker: Color.LIGHT_GRAY), Zeit weiss */
    private static final int LINE_ARGB = 0xFFC0C0C0;
    private static final float LINE_WIDTH = 2.0F;
    private static final int TEXT_ARGB = 0xFFFFFFFF;
    /** So viele Bloecke schreibt das Protokoll je Test: Es soll zeigen, dass die Updates ankommen und was gerechnet wird */
    private static final int LOG_MAX = 5;

    /** Die gruenen Bloecke in der Reihenfolge, in der sie kamen (der aelteste vorn), und das Ende der Zeit je Block (Millisekunden der Uhr) */
    private static final List<BlockPos> order = new ArrayList<>();
    private static final Map<BlockPos, Long> endTimes = new HashMap<>();
    private static int generation = -1;
    private static int logged = 0;

    private DojoMastery() {
    }

    // ------------------------------------------------------------------ rein

    /** Wie lange der Pfeil zu einem Block unterwegs ist, in Millisekunden (Entfernung / 60 Bloecke je Sekunde) */
    static long travelMillis(double distance) {
        return (long) (Math.max(0.0, distance) * 1000.0 / ARROW_BLOCKS_PER_SECOND);
    }

    /**
     * Wann man spaetestens loslassen muss: Der Block wird {@link #BLOCK_LIFE_MS} nach seinem Erscheinen rot; das Erscheinen sehen wir um die halbe Laufzeit des Pakets
     * spaeter und der Pfeil braucht seine Flugzeit - beides kommt von der Zeit ab. Ein unbekannter (negativer) Ping zaehlt als null.
     */
    static long endTime(long now, long pingMs, double distance) {
        return now + BLOCK_LIFE_MS - Math.max(0L, pingMs) - travelMillis(distance);
    }

    /** Wie viele Sekunden noch bis zum Ende; nie unter null */
    static float secondsLeft(long end, long now) {
        return Math.max((end - now) / 1000f, 0f);
    }

    /** Der Text zur Zeit: zwei Stellen nach dem Komma, immer mit Punkt (Skyblocker: 0.00) */
    static String text(float seconds) {
        return String.format(Locale.ROOT, "%.2f", seconds);
    }

    /**
     * Ein Block-Update des Tests: ein gruener Wollblock kommt hinten in die Reihe (wer schon drin ist, behaelt seine Zeit), ein Block, der zu Luft wird, faellt heraus;
     * alles andere (zum Beispiel der Block, der rot wird) aendert nichts.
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

    /** Die Bloecke in der Reihenfolge des Erscheinens (fuer den Test) */
    static List<BlockPos> order() {
        return order;
    }

    /** Das Ende der Zeit eines Blocks, oder null, wenn er nicht in der Reihe steht (fuer den Test) */
    static Long endTimeOf(BlockPos pos) {
        return endTimes.get(pos);
    }

    static void clear() {
        order.clear();
        endTimes.clear();
        generation = -1;
        logged = 0;
    }

    /** Ein neuer Test macht die alte Reihe ungueltig. Gibt zurueck, ob geleert wurde */
    static boolean syncGeneration(int current) {
        if (current == generation) return false;
        generation = current;
        order.clear();
        endTimes.clear();
        logged = 0;
        return true;
    }

    // ------------------------------------------------------------------ Spiel

    /** Laeuft der Helfer gerade: eingeschaltet, in der Arena und im Test of Mastery? */
    public static boolean active() {
        return FeatureGate.dojoMastery() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.MASTERY;
    }

    /** Ein Block-Update im laufenden Test (von DojoBlocks): Entfernung zu mir und Ping jetzt, dann rechnen */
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

    /** Linien und Zeiten zeichnen. Aus dem Bild gerufen (WorldTextRenderMixin) */
    public static void emitGizmos(Minecraft client) {
        if (client == null || client.level == null || !active()) return;
        syncGeneration(DojoState.generation());
        if (order.isEmpty()) return;

        // Vom Fadenkreuz zum aeltesten Block und von dort zum naechsten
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
