package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.EntityHighlightManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Beehives in the Forest biome of the Critter Safari.
 *
 * A recreation of crittermod's NestTracker. Unlike walls or mounds, hives are real
 * blocks, so a look at the terrain is enough - in return they remain standing after
 * being harvested. That is why it is recorded where one has already struck: only what
 * is still untouched gets marked.
 */
public class NestTracker {

    /** Search only every two seconds. The box is large, that is perfectly enough */
    private static final int SCAN_INTERVAL_TICKS = 40;
    private static final int SCAN_RADIUS = 24;
    private static final int SCAN_HEIGHT = 12;
    /** A pass is split into this many strips - one per tick */
    private static final int SCAN_SLICES = 8;

    private static final Set<BlockPos> known = new LinkedHashSet<>();
    private static final Set<BlockPos> punched = new LinkedHashSet<>();
    private static int ticks = 0;
    /** -1: no pass at the moment. Otherwise the strip that is up next */
    private static int slice = -1;
    /** The centre of the running pass, so that the box does not move along */
    private static BlockPos scanCentre = BlockPos.ZERO;

    /** A found hive with distance, so that the list can be sorted sensibly */
    public record Nest(BlockPos pos, boolean unpunched, double distance) {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
            onAttack(pos);
            return InteractionResult.PASS;
        });
    }

    public static void reset() {
        known.clear();
        punched.clear();
    }

    /** Striking means harvesting. The hive stays standing, but should no longer glow */
    private static void onAttack(BlockPos pos) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        if (client.level.getBlockState(pos).getBlock() != Blocks.BEE_NEST) return;

        BlockPos immutable = pos.immutable();
        known.add(immutable);
        punched.add(immutable);
    }

    /**
     * The search run, in slices.
     *
     * The box spans 49 by 25 by 49 blocks, so a good sixty thousand. Querying all of them in
     * one tick was a stutter every two seconds. Now one slice is processed
     * per tick; after {@value #SCAN_SLICES} ticks the same box has been
     * searched, just without a spike.
     *
     * The centre is fixed at the start of a pass. Otherwise the box would shift
     * with the player while walking, and gaps would remain
     * between the slices.
     */
    private static void tick() {
        if (slice < 0) {
            // Between two passes: wait until the pause is over
            if (++ticks < SCAN_INTERVAL_TICKS) return;
            ticks = 0;

            if (!ModConfig.INSTANCE.safari.highlightNests) return;
            if (!GameState.Server.isSafari()) return;

            Minecraft client = Minecraft.getInstance();
            if (client.level == null || client.player == null) return;

            scanCentre = client.player.blockPosition();
            slice = 0;
        }

        if (!ModConfig.INSTANCE.safari.highlightNests || !GameState.Server.isSafari()) {
            slice = -1;
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) {
            slice = -1;
            return;
        }

        // The slice of this tick: a strip in X, over the full height and depth
        int width = SCAN_RADIUS * 2 + 1;
        int fromOffset = -SCAN_RADIUS + slice * width / SCAN_SLICES;
        int toOffset = -SCAN_RADIUS + (slice + 1) * width / SCAN_SLICES - 1;
        BlockPos from = scanCentre.offset(fromOffset, -SCAN_HEIGHT, -SCAN_RADIUS);
        BlockPos to = scanCentre.offset(toOffset, SCAN_HEIGHT, SCAN_RADIUS);

        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (!client.level.isLoaded(pos)) continue;
            if (client.level.getBlockState(pos).getBlock() != Blocks.BEE_NEST) continue;
            known.add(pos.immutable());
        }

        if (++slice >= SCAN_SLICES) slice = -1;
    }

    /** All known hives: untouched ones first, then by distance */
    public static List<Nest> nests() {
        List<Nest> out = new ArrayList<>();
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return out;

        for (BlockPos pos : known) {
            // Outside the loaded world nothing can be said about the block
            if (!client.level.isLoaded(pos)) continue;

            double distance = Math.sqrt(client.player.position()
                    .distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5));
            out.add(new Nest(pos, !punched.contains(pos), distance));
        }

        out.sort(Comparator.comparing((Nest n) -> !n.unpunched())
                .thenComparingDouble(Nest::distance));
        return out;
    }

    /** Show markers? Hives only exist in the Forest */
    public static boolean isActive() {
        Minecraft client = Minecraft.getInstance();
        if (!ModConfig.INSTANCE.safari.highlightNests) return false;
        if (!GameState.Server.isSafari()) return false;
        if (client.player == null) return false;

        return !ModConfig.INSTANCE.safari.safariBiomeOnly
                || EntityHighlightManager.inSafariForest(client.player.blockPosition());
    }
}
