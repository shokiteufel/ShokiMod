package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.LineGizmo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

// Targets and colors are decided on the tick side (EntityHighlightManager), so this only draws lines.
// It reads a set independent of Highlight, so Tracer works on its own even with Highlight off
public class EntityTracerRenderer {

    public static void emitGizmos(Minecraft client, float partialTicks) {
        if (client.player == null) return;
        if (!GameState.Server.isSkyblock()) return;

        if (EntityHighlightManager.tracerEntities.isEmpty()) return;

        // In third person the camera sits behind the player, so starting at the camera position
        // makes the line seem to come from behind; only then is the player's eye position used.
        //
        // In first person the camera position is the start point. While sneaking, the camera
        // is interpolated to approach eye height a little each frame and does not match
        // the height of getEyePosition(). That difference would directly skew the line's direction,
        // so the camera is used as the reference to keep the start point at the screen center.
        // Offset along the view direction, since a start point at the camera origin would make the line invisible
        Camera camera = client.gameRenderer.mainCamera();
        Vec3 basePos = camera.isDetached() ? client.player.getEyePosition(partialTicks) : camera.position();
        Vec3 startPos = basePos.add(client.player.getViewVector(partialTicks).scale(0.2));

        for (Map.Entry<Entity, Integer> entry : EntityHighlightManager.tracerEntities.entrySet()) {
            Entity entity = entry.getKey();
            if (entity.isRemoved()) continue;

            Vec3 entityCenter = entity.getPosition(partialTicks).add(0, EntityHighlightManager.renderAnchorHeight(entity), 0);
            GizmoProperties props = Gizmos.addGizmo(
                new LineGizmo(startPos, entityCenter, entry.getValue(), 4.0f)
            );
            props.setAlwaysOnTop();
        }
    }
}
