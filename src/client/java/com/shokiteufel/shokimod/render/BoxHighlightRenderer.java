package com.shokiteufel.shokimod.render;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * The second kind of highlight: a box around the mob instead of an outline.
 *
 * The Glow needs a visible body and only colors its edges; the
 * box draws the hitbox and can also be seen on invisible or tiny
 * mobs. Both may be on at the same time.
 *
 * Who gets the box is decided by the tick (EntityHighlightManager); this
 * only draws. The box is shifted by the fraction of a frame the mob has moved
 * since the last tick - otherwise it lags behind it.
 */
public final class BoxHighlightRenderer {

    private static final float LINE_WIDTH = 2.0f;

    private BoxHighlightRenderer() {
    }

    public static void emitGizmos(Minecraft client, float partialTicks) {
        if (client.player == null) return;
        if (EntityHighlightManager.boxedEntities.isEmpty()) return;

        for (Map.Entry<Entity, Integer> entry : EntityHighlightManager.boxedEntities.entrySet()) {
            Entity entity = entry.getKey();
            if (entity.isRemoved()) continue;

            Vec3 shift = entity.getPosition(partialTicks).subtract(entity.position());
            AABB box = entity.getBoundingBox().move(shift);
            GizmoProperties props = Gizmos.cuboid(box, GizmoStyle.stroke(entry.getValue(), LINE_WIDTH));
            props.setAlwaysOnTop();
        }
    }
}
