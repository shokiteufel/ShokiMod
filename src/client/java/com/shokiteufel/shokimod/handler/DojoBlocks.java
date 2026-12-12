package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.paket.PaketBus;
import com.shokiteufel.shokimod.paket.PaketPhase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The block updates for the dojo helpers that look at blocks (Swiftness, Mastery). Hypixel places the green wool blocks of the tests with block updates; the
 * packets come through the mod's packet bus (as for the position log), on the main thread and before the game processes them. Reading only happens while a dojo helper is
 * on - and it is only passed on to the helper whose test is currently running.
 */
public final class DojoBlocks {

    private DojoBlocks() {
    }

    /** Register at mod startup (after PaketBus.init) */
    public static void init() {
        PaketBus.abonnieren(ClientboundBlockUpdatePacket.class, PaketPhase.VOR, "Dojo Block",
                (p, k) -> update(p.getPos(), p.getBlockState()));
        PaketBus.abonnieren(ClientboundSectionBlocksUpdatePacket.class, PaketPhase.VOR, "Dojo Bloecke", (p, k) -> {
            if (!FeatureGate.dojo()) return;
            p.runUpdates(DojoBlocks::update);
        });
    }

    private static void update(BlockPos pos, BlockState state) {
        if (pos == null || state == null || !FeatureGate.dojo()) return;
        boolean swiftness = DojoSwiftness.active();
        boolean mastery = DojoMastery.active();
        if (!swiftness && !mastery) return;
        boolean lime = isLimeWool(state.getBlock());
        if (swiftness) DojoSwiftness.onBlockUpdate(pos, lime);
        if (mastery) DojoMastery.onBlockUpdate(pos, lime, state.isAir());
    }

    /** Is this the green wool block of the tests? By the name in the registry, not by a constant: that way it does not depend on any version of the game */
    static boolean isLimeWool(Block block) {
        return block != null && isLimeWoolPath(BuiltInRegistries.BLOCK.getKey(block).getPath());
    }

    /** The name in the registry without "minecraft:" */
    static boolean isLimeWoolPath(String path) {
        return "lime_wool".equals(path);
    }
}
