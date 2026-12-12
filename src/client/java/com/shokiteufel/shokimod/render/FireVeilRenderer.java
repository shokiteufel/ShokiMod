package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.data.ColourText;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.IqCategory;
import com.shokiteufel.shokimod.data.ModConfig.IqCategory.FireVeilRender;
import com.shokiteufel.shokimod.handler.FireVeil;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

/**
 * The area of effect of the Fire Veil Wand: a thick ring on the ground or a wall of rings and strokes.
 *
 * Origin: IQ (Apache-2.0, PeHenrii and DarkJota), {@code FireVeilOverlayFeature} and {@code WorldRenderUtils}
 * ({@code drawThickCircleOutline}, {@code drawCircleWireframeWall}). Taken over are the dimensions - radius 3.5 blocks, ring thickness 0.08,
 * 60 segments, wall height 1 block, three rings at ground, half and full height, plus vertical strokes (at least 8, here 12), the
 * center at the player figure (interpolated between frames, 0.02 above the ground). Different is the drawing itself: IQ
 * brings its own render layer, here Minecraft's Gizmos system paints (as with the hotspot circles); "through walls" is
 * {@code setAlwaysOnTop} there.
 *
 * It is only drawn in the 5 seconds after the throw and only if the feature is on and "Default" is not selected.
 */
public final class FireVeilRenderer {

    private static final double RADIUS = 3.5;
    private static final double RING_THICKNESS = 0.08;
    private static final int SEGMENTS = 60;
    private static final double WALL_HEIGHT = 1.0;
    private static final int WALL_MARKERS = Math.max(8, SEGMENTS / 5);
    private static final float LINE_WIDTH = 2.5f;

    private FireVeilRenderer() {
    }

    public static void emitGizmos(Minecraft client, float partialTicks) {
        if (client.player == null || !FeatureGate.fireVeil()) return;
        IqCategory cfg = ModConfig.INSTANCE.iq;
        if (cfg.fireVeilRender == FireVeilRender.DEFAULT) return;
        if (!FireVeil.isAbilityActive(System.currentTimeMillis())) return;

        Vec3 centre = client.player.getPosition(partialTicks).add(0.0, 0.02, 0.0);
        int argb = argb(cfg);
        if (cfg.fireVeilRender == FireVeilRender.WALL) wall(centre, argb, cfg.fireVeilThroughWalls);
        else ring(centre, argb, cfg.fireVeilThroughWalls);
    }

    /** The color together with opacity in percent */
    static int argb(IqCategory cfg) {
        int rgb = ColourText.rgb(cfg.fireVeilColour, 0xFFAA00);
        int alpha = (int) Math.round(Math.max(0, Math.min(100, cfg.fireVeilOpacity)) * 2.55);
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    /** A ring of 60 narrow quads: from radius - thickness/2 to radius + thickness/2 */
    private static void ring(Vec3 centre, int argb, boolean throughWalls) {
        double half = Math.min(RING_THICKNESS / 2.0, RADIUS);
        double inner = Math.max(0.0, RADIUS - half);
        double outer = RADIUS + half;
        GizmoStyle fill = GizmoStyle.fill(argb);
        Vec3 innerPrev = onCircle(centre, inner, 0.0);
        Vec3 outerPrev = onCircle(centre, outer, 0.0);
        for (int i = 1; i <= SEGMENTS; i++) {
            double angle = Math.PI * 2.0 * i / SEGMENTS;
            Vec3 innerNext = onCircle(centre, inner, angle);
            Vec3 outerNext = onCircle(centre, outer, angle);
            // Both sides, as with IQ (four triangles per piece): otherwise a face can only be seen from one side
            top(Gizmos.rect(innerPrev, outerPrev, outerNext, innerNext, fill), throughWalls);
            top(Gizmos.rect(innerNext, outerNext, outerPrev, innerPrev, fill), throughWalls);
            innerPrev = innerNext;
            outerPrev = outerNext;
        }
    }

    /** Three rings (ground, half and full height) and vertical strokes between them */
    private static void wall(Vec3 centre, int argb, boolean throughWalls) {
        for (double height : new double[]{0.0, WALL_HEIGHT * 0.5, WALL_HEIGHT}) {
            Vec3 level = centre.add(0.0, height, 0.0);
            Vec3 prev = onCircle(level, RADIUS, 0.0);
            for (int i = 1; i <= SEGMENTS; i++) {
                Vec3 next = onCircle(level, RADIUS, Math.PI * 2.0 * i / SEGMENTS);
                top(Gizmos.line(prev, next, argb, LINE_WIDTH), throughWalls);
                prev = next;
            }
        }
        for (int i = 0; i < WALL_MARKERS; i++) {
            Vec3 foot = onCircle(centre, RADIUS, Math.PI * 2.0 * i / WALL_MARKERS);
            top(Gizmos.line(foot, foot.add(0.0, WALL_HEIGHT, 0.0), argb, LINE_WIDTH), throughWalls);
        }
    }

    private static Vec3 onCircle(Vec3 centre, double radius, double angle) {
        return new Vec3(centre.x + Math.cos(angle) * radius, centre.y, centre.z + Math.sin(angle) * radius);
    }

    private static void top(GizmoProperties props, boolean throughWalls) {
        if (throughWalls) props.setAlwaysOnTop();
    }
}
