package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.data.ColourText;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.DeployableHudCategory;
import com.shokiteufel.shokimod.data.ModConfig.RingShape;
import com.shokiteufel.shokimod.handler.DeployableTimers;
import com.shokiteufel.shokimod.handler.DeployableTimers.Ring;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The range of a deployable, drawn: as a sphere around the stand (like the lootshare range that fishing mods draw around rare
 * sea creatures) or as a flat ring. Only the edge; if desired, a fill lightly tints the inside of the sphere.
 *
 * Which ones exist is determined by {@link DeployableTimers#rings}: the same as in the timer panel, with the range of the respective kind and
 * none in the Mineshaft. The color shows whether you are standing inside: inside in the chosen color, outside in the second one (default white).
 * The measurement is the same as for the range itself, as a straight line from me to the stand.
 *
 * It is drawn as a polyline and with quads (Minecraft's Gizmos): Minecraft's ready-made circle (Gizmos.circle) has few corners and
 * looks angular at a radius of 30 blocks.
 */
public final class DeployableRangeRenderer {

    private static final int SEGMENTS = 120;
    private static final float LINE_WIDTH = 2.5f;
    /** A touch above the standing point, so the line of the flat ring does not disappear into the plate under the stand */
    private static final double LIFT = 0.05;
    private static final int DEFAULT_RGB = 0x55FF55;
    private static final int DEFAULT_OUTSIDE_RGB = 0xFFFFFF;

    /** The sphere: circles of latitude (without the poles) and circles of longitude from pole to pole, each split into this many pieces */
    private static final int STACKS = 16;
    private static final int SLICES = 24;
    private static final int PARALLEL_STEPS = 48;
    private static final int MERIDIAN_STEPS = 32;
    /** The fill: strips and wedges, one quad each */
    private static final int FILL_STACKS = 12;
    private static final int FILL_SLICES = 24;
    /** The fill is one fifth as opaque as the edge */
    private static final double FILL_FACTOR = 0.2;
    /** Farther away than range plus this much, nothing is drawn: you can no longer see the sphere there */
    private static final double CULL_MARGIN = 160.0;

    /** How many lines and quads the last frame drew - for the test */
    private static int emitted = 0;

    private DeployableRangeRenderer() {
    }

    public static void emitGizmos(Minecraft client) {
        emitted = 0;
        if (client.player == null || !GameState.Server.isSkyblock() || !FeatureGate.deployableHud()) return;
        DeployableHudCategory cfg = ModConfig.INSTANCE.deployables.hud;
        if (cfg == null || !cfg.rangeRing) return;

        List<Ring> rings = DeployableTimers.rings(DeployableTimers.tickTime());
        if (rings.isEmpty()) return;

        Vec3 me = client.player.position();
        for (Ring ring : rings) {
            Vec3 centre = new Vec3(ring.x(), ring.y(), ring.z());
            double away = me.distanceTo(centre);
            if (away > ring.range() + CULL_MARGIN) continue;

            int rgb = rimRgb(away < ring.range(), cfg);
            // The rings of other players' deployables half as clearly: your own should be the one you look at
            int percent = ring.mine() ? cfg.ringOpacity : cfg.ringOpacity / 2;
            if (cfg.ringShape == RingShape.RING) {
                circle(ring, argb(percent, rgb), cfg.ringThroughWalls);
            } else {
                sphere(centre, ring.range(), argb(percent, rgb), cfg.ringFilled ? argb((int) Math.round(percent * FILL_FACTOR), rgb) : 0,
                        cfg.ringThroughWalls);
            }
        }
    }

    /** The color of the edge: inside the chosen one, outside the range the second one */
    public static int rimRgb(boolean inside, DeployableHudCategory cfg) {
        return inside ? ColourText.rgb(cfg.ringColour, DEFAULT_RGB) : ColourText.rgb(cfg.ringColourOutside, DEFAULT_OUTSIDE_RGB);
    }

    /** How many lines and quads the last frame drew */
    public static int emittedLastFrame() {
        return emitted;
    }

    private static void circle(Ring ring, int argb, boolean throughWalls) {
        Vec3 prev = onCircle(ring, 0.0);
        for (int i = 1; i <= SEGMENTS; i++) {
            Vec3 next = onCircle(ring, Math.PI * 2.0 * i / SEGMENTS);
            line(prev, next, argb, throughWalls);
            prev = next;
        }
    }

    private static Vec3 onCircle(Ring ring, double angle) {
        return new Vec3(ring.x() + Math.cos(angle) * ring.range(), ring.y() + LIFT, ring.z() + Math.sin(angle) * ring.range());
    }

    /** The sphere: the edge as a wireframe, and with fill != 0 also the fill */
    private static void sphere(Vec3 centre, double radius, int rim, int fill, boolean throughWalls) {
        for (int i = 1; i < STACKS; i++) {
            double polar = Math.PI * i / STACKS;
            Vec3 prev = onSphere(centre, radius, polar, 0.0);
            for (int k = 1; k <= PARALLEL_STEPS; k++) {
                Vec3 next = onSphere(centre, radius, polar, Math.PI * 2.0 * k / PARALLEL_STEPS);
                line(prev, next, rim, throughWalls);
                prev = next;
            }
        }
        for (int j = 0; j < SLICES; j++) {
            double azimuth = Math.PI * 2.0 * j / SLICES;
            Vec3 prev = onSphere(centre, radius, 0.0, azimuth);
            for (int s = 1; s <= MERIDIAN_STEPS; s++) {
                Vec3 next = onSphere(centre, radius, Math.PI * s / MERIDIAN_STEPS, azimuth);
                line(prev, next, rim, throughWalls);
                prev = next;
            }
        }
        if (fill != 0) fillSphere(centre, radius, fill, throughWalls);
    }

    private static void fillSphere(Vec3 centre, double radius, int argb, boolean throughWalls) {
        GizmoStyle style = GizmoStyle.fill(argb);
        for (int i = 0; i < FILL_STACKS; i++) {
            double north = Math.PI * i / FILL_STACKS;
            double south = Math.PI * (i + 1) / FILL_STACKS;
            for (int j = 0; j < FILL_SLICES; j++) {
                double west = Math.PI * 2.0 * j / FILL_SLICES;
                double east = Math.PI * 2.0 * (j + 1) / FILL_SLICES;
                GizmoProperties quad = Gizmos.rect(onSphere(centre, radius, north, west), onSphere(centre, radius, north, east),
                        onSphere(centre, radius, south, east), onSphere(centre, radius, south, west), style);
                if (throughWalls) quad.setAlwaysOnTop();
                emitted++;
            }
        }
    }

    /** A point on the sphere: polar from the north pole (0) to the south pole (PI), azimuth around the vertical axis */
    private static Vec3 onSphere(Vec3 centre, double radius, double polar, double azimuth) {
        double ring = Math.sin(polar) * radius;
        return new Vec3(centre.x + Math.cos(azimuth) * ring, centre.y + Math.cos(polar) * radius, centre.z + Math.sin(azimuth) * ring);
    }

    private static void line(Vec3 from, Vec3 to, int argb, boolean throughWalls) {
        GizmoProperties line = Gizmos.line(from, to, argb, LINE_WIDTH);
        if (throughWalls) line.setAlwaysOnTop();
        emitted++;
    }

    /** Opacity in percent applied to the color */
    static int argb(int percent, int rgb) {
        int alpha = (int) Math.round(Math.max(0, Math.min(100, percent)) * 2.55);
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }
}
