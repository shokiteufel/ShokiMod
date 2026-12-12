package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;

/**
 * Dojo > Swiftness helper (idea and rules from Skyblocker, SwiftnessTestHelper): In the Test of Swiftness Hypixel keeps placing the next green wool block that you have
 * to run to. The helper puts a green box, visible through walls too, around the newest one.
 *
 * The blocks come from {@link DojoBlocks} (block updates); here only the newest one is remembered and drawn. A new test forgets the old block
 * (DojoState.generation()).
 */
public final class DojoSwiftness {

    /** Green, half transparent (Skyblocker: 0/1/0, opacity 0.5) */
    private static final int FILL_ARGB = 0x8000FF00;
    /** This many blocks the log writes per test: it is meant to show that the updates arrive, not list every block */
    private static final int LOG_MAX = 5;

    private static BlockPos lastBlock = null;
    private static int generation = -1;
    private static int logged = 0;

    private DojoSwiftness() {
    }

    /** Is the helper currently running: switched on, in the arena and in the Test of Swiftness? */
    public static boolean active() {
        return FeatureGate.dojoSwiftness() && DojoState.inArena() && DojoState.challenge() == DojoState.Challenge.SWIFTNESS;
    }

    /** A new test invalidates the old block. Returns whether it was forgotten */
    static boolean syncGeneration(int current) {
        if (current == generation) return false;
        generation = current;
        lastBlock = null;
        logged = 0;
        return true;
    }

    /** The newest green block of this test, or null if none has come yet (for the test) */
    static BlockPos lastBlock() {
        return lastBlock;
    }

    static void clear() {
        lastBlock = null;
        generation = -1;
        logged = 0;
    }

    /** A block update in the running test: a green wool block is the new target block, everything else changes nothing */
    public static void onBlockUpdate(BlockPos pos, boolean limeWool) {
        syncGeneration(DojoState.generation());
        if (!limeWool || pos == null) return;
        // The packet may reuse its position object again and again: a fixed copy of our own
        lastBlock = pos.immutable();
        if (logged < LOG_MAX) {
            logged++;
            ShokiMod.LOGGER.info("[Dojo] Swiftness: new green block at {} {} {}", pos.getX(), pos.getY(), pos.getZ());
        }
    }

    /** Draw the box around the newest block. Called from the frame (WorldTextRenderMixin) */
    public static void emitGizmos(Minecraft client) {
        if (client == null || client.level == null || !active()) return;
        syncGeneration(DojoState.generation());
        if (lastBlock == null) return;
        GizmoProperties box = Gizmos.cuboid(lastBlock, GizmoStyle.fill(FILL_ARGB));
        box.setAlwaysOnTop();
    }
}
