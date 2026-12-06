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
 * Die Block-Updates fuer die Dojo-Helfer, die auf Bloecke schauen (Swiftness, Mastery). Hypixel setzt die gruenen Wollbloecke der Tests mit Block-Updates; die
 * Pakete kommen ueber den Paket-Bus der Mod (wie beim Position log), im Haupt-Thread und vor der Bearbeitung durch das Spiel. Gelesen wird nur, solange ein Dojo-Helfer an
 * ist - und weitergereicht nur an den Helfer, dessen Test gerade laeuft.
 */
public final class DojoBlocks {

    private DojoBlocks() {
    }

    /** Beim Start der Mod anmelden (nach PaketBus.init) */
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

    /** Ist das der gruene Wollblock der Tests? Nach dem Namen im Register, nicht nach einer Konstante: So haengt es an keiner Fassung des Spiels */
    static boolean isLimeWool(Block block) {
        return block != null && isLimeWoolPath(BuiltInRegistries.BLOCK.getKey(block).getPath());
    }

    /** Der Name im Register ohne "minecraft:" */
    static boolean isLimeWoolPath(String path) {
        return "lime_wool".equals(path);
    }
}
