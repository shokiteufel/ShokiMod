package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.TextCodes;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Safari > Marker Settings: a frame around the critters that hide as part of the scenery (Hideonwall, Hideonfloor, Duplico).
 *
 * On purpose weaker than the other markers (user's request, 25.12.): only within {@link #RANGE} blocks and never through walls -
 * a frame drawn without "always on top" is covered by whatever stands in front of it. No glow and no name, both show through walls.
 */
public final class HiddenCritterRenderer {

    static final double RANGE = 10.0;
    private static final float LINE_WIDTH = 2.5f;
    /** Just outside the block, otherwise the lines disappear in its faces */
    private static final double OUTSIDE = 0.01;
    /** The critters stand still: the world is searched this often, not every frame */
    private static final long SCAN_MILLIS = 250L;

    enum Kind { HIDEONWALL, HIDEONFLOOR, DUPLICO }

    private record Target(Entity name, Entity body, Kind kind) {
    }

    private static final List<Target> targets = new ArrayList<>();
    private static long scannedAt;

    private HiddenCritterRenderer() {
    }

    /** The critter a name plate belongs to, null for every other name */
    static Kind kindOf(String name) {
        if (name == null) return null;
        String plain = TextCodes.strip(name);
        if (plain.contains("Hideonwall")) return Kind.HIDEONWALL;
        if (plain.contains("Hideonfloor")) return Kind.HIDEONFLOOR;
        if (plain.contains("Duplico")) return Kind.DUPLICO;
        return null;
    }

    private static boolean wanted(Kind kind) {
        ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
        return switch (kind) {
            case HIDEONWALL, HIDEONFLOOR -> c.markHideon;
            case DUPLICO -> c.markDuplico;
        };
    }

    public static void emitGizmos(Minecraft client, float partialTicks) {
        ModConfig.SafariCategory c = ModConfig.INSTANCE.safari;
        if (client.player == null || client.level == null || (!c.markHideon && !c.markDuplico) || !GameState.Server.isSafari()) {
            targets.clear();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - scannedAt >= SCAN_MILLIS) {
            scannedAt = now;
            scan(client);
        }
        Vec3 eye = client.player.getEyePosition(partialTicks);
        for (Target target : targets) {
            if (target.name().isRemoved() || (target.body() != null && target.body().isRemoved()) || !wanted(target.kind())) continue;
            AABB box = boxOf(target);
            if (box.distanceToSqr(eye) > RANGE * RANGE) continue;
            int colour = target.kind() == Kind.DUPLICO ? c.duplicoColorRGB() : c.hideonColorRGB();
            Gizmos.cuboid(box.inflate(OUTSIDE), GizmoStyle.stroke(0xFF000000 | colour, LINE_WIDTH));
        }
    }

    /** A display has no hitbox of its own: its block is the one it stands in */
    private static AABB boxOf(Target target) {
        Entity body = target.body();
        if (body == null) return new AABB(BlockPos.containing(target.name().position().subtract(0, 1.0, 0)));
        return body instanceof Display ? new AABB(body.blockPosition()) : body.getBoundingBox();
    }

    private static void scan(Minecraft client) {
        targets.clear();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand)) continue;
            Component name = entity.getCustomName();
            Kind kind = name == null ? null : kindOf(name.getString());
            if (kind == null || !wanted(kind)) continue;
            Entity body = null;
            for (Entity near : client.level.getEntities(entity, entity.getBoundingBox().inflate(0.5, 1.6, 0.5),
                    e -> e instanceof Shulker || e instanceof Display.ItemDisplay || e instanceof Display.BlockDisplay)) {
                if (body == null || near.distanceToSqr(entity) < body.distanceToSqr(entity)) body = near;
            }
            targets.add(new Target(entity, body, kind));
        }
    }
}
