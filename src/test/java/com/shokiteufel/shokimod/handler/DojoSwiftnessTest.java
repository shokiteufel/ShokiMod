package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dojo > Swiftness helper (requested by the user, 6.12.; rules from Skyblocker): which block is the green wool block, which block stays the newest and when the helper
 * works. The box itself and the packets need the game; the pure parts are here.
 */
class DojoSwiftnessTest {

    private static final String START = "[NPC] Master Tao: Ahhh, here we go! Let's get you into the Arena.";
    private ModConfig saved;

    @BeforeEach
    void vorher() {
        saved = ModConfig.INSTANCE;
        ModConfig.INSTANCE = new ModConfig();
        DojoState.reset();
        DojoSwiftness.clear();
    }

    @AfterEach
    void nachher() {
        ModConfig.INSTANCE = saved;
        DojoState.reset();
        DojoSwiftness.clear();
    }

    private static void startTest(String test) {
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of " + test + " OBJECTIVES");
    }

    // ------------------------------------------------------------------ the green block

    @Test
    void theGreenWoolIsRecognisedByItsNameInTheRegister() {
        assertTrue(DojoBlocks.isLimeWoolPath("lime_wool"));
        assertFalse(DojoBlocks.isLimeWoolPath("green_wool"), "green is not lime");
        assertFalse(DojoBlocks.isLimeWoolPath("lime_concrete"));
        assertFalse(DojoBlocks.isLimeWoolPath("white_wool"));
        assertFalse(DojoBlocks.isLimeWoolPath("air"));
        assertFalse(DojoBlocks.isLimeWoolPath(""));
        assertFalse(DojoBlocks.isLimeWoolPath(null));
        assertFalse(DojoBlocks.isLimeWool(null));
    }

    // ------------------------------------------------------------------ the newest block

    @Test
    void theNewestGreenBlockWins() {
        ModConfig.INSTANCE.dojo.swiftness = true;
        startTest("Swiftness");
        assertNull(DojoSwiftness.lastBlock(), "no block yet");
        DojoSwiftness.onBlockUpdate(new BlockPos(1, 64, 2), true);
        assertEquals(new BlockPos(1, 64, 2), DojoSwiftness.lastBlock());
        DojoSwiftness.onBlockUpdate(new BlockPos(5, 64, 9), true);
        assertEquals(new BlockPos(5, 64, 9), DojoSwiftness.lastBlock(), "the new block replaces the old one");
    }

    @Test
    void otherBlocksChangeNothing() {
        ModConfig.INSTANCE.dojo.swiftness = true;
        startTest("Swiftness");
        DojoSwiftness.onBlockUpdate(new BlockPos(1, 64, 2), true);
        DojoSwiftness.onBlockUpdate(new BlockPos(7, 64, 7), false);
        DojoSwiftness.onBlockUpdate(null, true);
        assertEquals(new BlockPos(1, 64, 2), DojoSwiftness.lastBlock(), "a block that is not green and a missing spot change nothing");
    }

    @Test
    void theBlockIsAFixedCopyOfThePosition() {
        // The packet with many updates passes on the same mutable position again and again
        ModConfig.INSTANCE.dojo.swiftness = true;
        startTest("Swiftness");
        BlockPos.MutableBlockPos moving = new BlockPos.MutableBlockPos(3, 70, 4);
        DojoSwiftness.onBlockUpdate(moving, true);
        moving.set(9, 9, 9);
        assertEquals(new BlockPos(3, 70, 4), DojoSwiftness.lastBlock(), "the copy stays where it was");
        assertNotSame(moving, DojoSwiftness.lastBlock());
    }

    @Test
    void aNewTestForgetsTheOldBlock() {
        ModConfig.INSTANCE.dojo.swiftness = true;
        startTest("Swiftness");
        DojoSwiftness.onBlockUpdate(new BlockPos(1, 64, 2), true);
        assertEquals(new BlockPos(1, 64, 2), DojoSwiftness.lastBlock());
        DojoState.onChatMessage("  CHALLENGE COMPLETED");
        startTest("Swiftness");
        // The first block of the new test arrives: the number of the old test is gone, and so is the old block
        DojoSwiftness.onBlockUpdate(new BlockPos(8, 64, 8), false);
        assertNull(DojoSwiftness.lastBlock(), "a block from the old test must not stay");
        DojoSwiftness.onBlockUpdate(new BlockPos(8, 64, 8), true);
        assertEquals(new BlockPos(8, 64, 8), DojoSwiftness.lastBlock());
    }

    // ------------------------------------------------------------------ when the helper works

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfSwiftness() {
        assertFalse(DojoSwiftness.active(), "switch off");
        ModConfig.INSTANCE.dojo.swiftness = true;
        assertFalse(DojoSwiftness.active(), "not in the arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoSwiftness.active(), "the test has not been named yet");
        DojoState.onChatMessage("  Test of Mastery OBJECTIVES");
        assertFalse(DojoSwiftness.active(), "a different test");
        DojoState.reset();
        startTest("Swiftness");
        assertTrue(DojoSwiftness.active());
        DojoState.onChatMessage("  CHALLENGE FAILED");
        assertFalse(DojoSwiftness.active(), "test over");
    }

    @Test
    void theSwitchOf263StopsItAndTheOtherHelpersStayOut() {
        ModConfig.INSTANCE.dojo.swiftness = true;
        startTest("Swiftness");
        assertTrue(DojoSwiftness.active());
        assertFalse(DojoForce.active());
        assertFalse(DojoDiscipline.active());
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoSwiftness.active(), "with the 26.3 switch off the helper rests, the setting remains");
        assertTrue(ModConfig.INSTANCE.dojo.swiftness);
    }
}
