package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.EntityHighlightManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Marker for gatherables lying on the ground (Floor Drop).
 * Visually it is three ItemDisplays holding minecraft:string overlapping in the same block,
 * and no block is actually placed, so the HAPPY_VILLAGER particle emitted on spawn is the only clue.
 *
 * Implementation based on Skyblocker's Floor Drops (skyblock/hunting/FloorDrops.java).
 * The original works in Galatea / Torrhus Canyon / Critter Safari, but this one is limited to Critter Safari.
 */
public class FloorDropHandler {

    // Number of ItemDisplays that make up one Floor Drop
    private static final int FLOOR_DROP_DISPLAY_COUNT = 3;
    // Recheck at this interval that it still exists, so markers are not left behind
    private static final long RECHECK_INTERVAL_MS = 2000L;
    // Once this time has passed since the last confirmation, treat it as collected and remove the marker
    private static final long EXPIRE_MS = 5000L;
    // Upper limit so entries do not pile up when only particles arrive and ticks do not run
    private static final int MAX_PENDING = 256;
    // Maximum time to remember a position cleared by a click.
    // A safeguard so it is not remembered forever if the visual never disappears
    private static final long DISMISS_MAX_MS = 30_000L;

    // Particles arrive on the network thread. Touching the world there breaks things,
    // so only record the position here and do the actual matching on the tick side
    private static final Queue<BlockPos> pending = new ConcurrentLinkedQueue<>();
    // Positions of found Floor Drops and the last time their existence was confirmed.
    // A concurrent map, as both the tick thread and the render thread touch it
    private static final Map<BlockPos, Long> nodes = new ConcurrentHashMap<>();
    // Positions cleared by a click, and when.
    // The visual lingers for a while right after collecting; used to avoid re-registering it meanwhile
    private static final Map<BlockPos, Long> dismissed = new ConcurrentHashMap<>();

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FloorDropHandler::tick);

        // Collecting also removes the ItemDisplays, but the marker can take up to EXPIRE_MS to disappear.
        // Dropping the interacted block right away makes the marker reflect the collection immediately
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
            dismiss(pos);
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            dismiss(hitResult.getBlockPos());
            return InteractionResult.PASS;
        });
    }

    // Called from the network thread
    public static void onFloorDropParticle(double x, double y, double z) {
        if (pending.size() >= MAX_PENDING) return;
        // The particle appears one block above the Floor Drop, so move down to the block below
        pending.add(BlockPos.containing(x, y - 1, z));
    }

    public static void reset() {
        pending.clear();
        nodes.clear();
        dismissed.clear();
    }

    // Takes down the marker and remembers it so it is not re-registered until the visual is gone.
    // Without this, particles arriving after collecting would bring the marker back
    private static void dismiss(BlockPos pos) {
        if (nodes.remove(pos) == null) return;
        dismissed.put(pos.immutable(), System.currentTimeMillis());
    }

    // Whether markers may be shown in the current situation
    public static boolean isActive() {
        return ModConfig.INSTANCE.safari.enableFloorDrops && GameState.Server.isSafari();
    }

    // Marker positions, read by the rendering side
    public static Set<BlockPos> positions() {
        return nodes.keySet();
    }

    private static void tick(Minecraft client) {
        if (!isActive() || client.level == null || client.player == null) {
            if (!pending.isEmpty() || !nodes.isEmpty()) reset();
            return;
        }

        long now = System.currentTimeMillis();
        // As with Critter Safari's Mob Visuals, only handle the biome you are currently in,
        // because near the center even the neighboring biome's Floor Drops would be visible
        double originX = client.player.getX();
        double originZ = client.player.getZ();

        // Particles also arrive for things other than Floor Drops,
        // so only register places where the ItemDisplays are actually all present
        BlockPos pos;
        while ((pos = pending.poll()) != null) {
            if (nodes.containsKey(pos)) continue;
            // Ones cleared by a click are not re-registered until the visual is gone
            if (dismissed.containsKey(pos)) continue;
            if (!EntityHighlightManager.inSameSafariBiome(pos, originX, originZ)) continue;
            if (isFloorDrop(client, pos)) nodes.put(pos, now);
        }

        // Drop the ones that were collected and are gone. Recounting every tick is wasteful, so check every RECHECK_INTERVAL_MS
        for (Map.Entry<BlockPos, Long> entry : nodes.entrySet()) {
            // After moving across biomes, take down the markers of the previous biome
            if (!EntityHighlightManager.inSameSafariBiome(entry.getKey(), originX, originZ)) {
                nodes.remove(entry.getKey());
                continue;
            }

            long lastConfirmed = entry.getValue();
            if (lastConfirmed + RECHECK_INTERVAL_MS > now) continue;

            if (isFloorDrop(client, entry.getKey())) {
                entry.setValue(now);
            } else if (lastConfirmed + EXPIRE_MS <= now) {
                nodes.remove(entry.getKey());
            }
        }

        // Once the visual is actually gone, stop remembering it,
        // so that something spawning again at the same place gets a marker again
        for (Map.Entry<BlockPos, Long> entry : dismissed.entrySet()) {
            if (entry.getValue() + DISMISS_MAX_MS <= now || !isFloorDrop(client, entry.getKey())) {
                dismissed.remove(entry.getKey());
            }
        }
    }

    // Whether the block has the complete Floor Drop visual
    private static boolean isFloorDrop(Minecraft client, BlockPos pos) {
        if (client.level == null) return false;

        AABB box = AABB.ofSize(Vec3.atCenterOf(pos), 1.0, 1.0, 1.0);
        int strings = 0;
        for (Display.ItemDisplay display : client.level.getEntitiesOfClass(Display.ItemDisplay.class, box)) {
            Display.ItemDisplay.ItemRenderState state = display.itemRenderState();
            if (state == null) continue;

            ItemStack stack = state.itemStack();
            if (!stack.isEmpty() && stack.getItem() == Items.STRING) strings++;
        }
        return strings == FLOOR_DROP_DISPLAY_COUNT;
    }
}
