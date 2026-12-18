package com.shokiteufel.shokimod.handler;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Alerts > Reminder > Cake > Skip Ferocity Cake: finds the Century Cake that gives Ferocity among the heads around the player, so that it can be framed in red and not be eaten by
 * mistake. The cake is the "Latest Update Century Cake" (EPOCH_CAKE_ORANGE); it is told by the skin of its head. Both ways a head can stand in the world are read: as a block and
 * on an armor stand.
 */
public final class FerocityCake {

    /** The stat as the Yum! line names it */
    public static final String STAT = "Ferocity";
    /** The skin of the Latest Update Century Cake, the last part of its texture address */
    static final String TEXTURE = "f58cd2750884471c0836343343ec6e188229da054ef3671013ae8d43d6b02548";
    private static final int CHECK_TICKS = 20;
    /** Chunks around the player whose heads are read */
    private static final int RADIUS = 3;

    private static volatile List<AABB> boxes = List.of();
    private static int ticks = 0;

    private FerocityCake() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FerocityCake::tick);
    }

    public static boolean enabled() {
        return ModConfig.INSTANCE.chat.reminder.skipFerocityCake;
    }

    /** The cakes found last, for the frames in the world */
    public static List<AABB> boxes() {
        return boxes;
    }

    public static void reset() {
        boxes = List.of();
    }

    /** Pure: is this the head of the Ferocity cake? The value is the Base64 JSON of the skin property */
    static boolean isFerocityCake(String base64) {
        if (base64 == null || base64.isEmpty()) return false;
        try {
            return new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8).contains(TEXTURE);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static void tick(Minecraft client) {
        if (++ticks < CHECK_TICKS) return;
        ticks = 0;
        if (!enabled() || client.player == null || client.level == null || !GameState.Server.isSkyblock()) {
            if (!boxes.isEmpty()) boxes = List.of();
            return;
        }
        List<AABB> found = new ArrayList<>();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand)) continue;
            ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
            if (head.isEmpty() || !isFerocityCake(texture(head.get(DataComponents.PROFILE)))) continue;
            double y = stand.getY() + (stand.isSmall() ? 0.7 : 1.4);
            found.add(new AABB(stand.getX() - 0.35, y, stand.getZ() - 0.35, stand.getX() + 0.35, y + 0.7, stand.getZ() + 0.35));
        }
        int pcx = client.player.getBlockX() >> 4;
        int pcz = client.player.getBlockZ() >> 4;
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                LevelChunk chunk = client.level.getChunkSource().getChunkNow(pcx + dx, pcz + dz);
                if (chunk == null) continue;
                for (BlockEntity block : chunk.getBlockEntities().values()) {
                    if (!(block instanceof SkullBlockEntity skull) || !isFerocityCake(texture(skull.getOwnerProfile()))) continue;
                    BlockPos pos = skull.getBlockPos();
                    found.add(new AABB(pos));
                }
            }
        }
        boxes = List.copyOf(found);
    }

    private static String texture(ResolvableProfile profile) {
        if (profile == null) return "";
        GameProfile gp = profile.partialProfile();
        if (gp == null) return "";
        for (Property property : gp.properties().get("textures")) {
            return property.value();
        }
        return "";
    }
}
