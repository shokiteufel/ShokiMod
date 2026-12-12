package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.NearbyRareCategory;
import com.shokiteufel.shokimod.handler.SeaCreatureNear;

import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The box around a rare sea creature nearby: its hitbox, in the color of its rarity.
 *
 * Who gets a box is decided by {@link SeaCreatureNear}; here it is only drawn, and only for those who
 * are closer than the set range - the box is meant to show what is swimming next to you, and not every creature in the lake.
 * It can be seen through walls as long as "Through walls" is on (then it lies over everything in front of it); without that,
 * blocks hide it like any other line. The box is shifted by the partial frame that the mob has covered since the last
 * tick - otherwise it lags behind it (as with {@link BoxHighlightRenderer}).
 */
public final class SeaCreatureBoxRenderer {

    private static final float LINE_WIDTH = 3.0f;

    private SeaCreatureBoxRenderer() {
    }

    public static void emitGizmos(Minecraft client, float partialTicks) {
        if (client.player == null || client.level == null || !FeatureGate.nearbyRare()) return;
        NearbyRareCategory cfg = ModConfig.INSTANCE.fishing.nearby;
        if (!cfg.hitbox || !SeaCreatureNear.hasSightings()) return;

        for (SeaCreatureNear.Sighting sighting : SeaCreatureNear.sightings()) {
            Entity mob = client.level.getEntity(sighting.mobId);
            if (mob == null || mob.isRemoved()) continue;
            if (client.player.distanceTo(mob) > cfg.hitboxRange) continue;

            Vec3 shift = mob.getPosition(partialTicks).subtract(mob.position());
            AABB box = mob.getBoundingBox().move(shift);
            GizmoProperties props = Gizmos.cuboid(box, GizmoStyle.stroke(0xFF000000 | sighting.creature.colour(), LINE_WIDTH));
            if (cfg.hitboxThroughWalls) props.setAlwaysOnTop();
        }
    }
}
