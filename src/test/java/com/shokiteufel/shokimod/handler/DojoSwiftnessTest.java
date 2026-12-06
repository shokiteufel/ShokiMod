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
 * Dojo > Swiftness helper (Wunsch des Users, 6.12.; Regeln von Skyblocker): welcher Block der gruene Wollblock ist, welcher Block der neueste bleibt und wann der Helfer
 * arbeitet. Der Kasten selbst und die Pakete brauchen das Spiel; hier stehen die reinen Teile.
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

    // ------------------------------------------------------------------ der gruene Block

    @Test
    void theGreenWoolIsRecognisedByItsNameInTheRegister() {
        assertTrue(DojoBlocks.isLimeWoolPath("lime_wool"));
        assertFalse(DojoBlocks.isLimeWoolPath("green_wool"), "gruen ist nicht limone");
        assertFalse(DojoBlocks.isLimeWoolPath("lime_concrete"));
        assertFalse(DojoBlocks.isLimeWoolPath("white_wool"));
        assertFalse(DojoBlocks.isLimeWoolPath("air"));
        assertFalse(DojoBlocks.isLimeWoolPath(""));
        assertFalse(DojoBlocks.isLimeWoolPath(null));
        assertFalse(DojoBlocks.isLimeWool(null));
    }

    // ------------------------------------------------------------------ der neueste Block

    @Test
    void theNewestGreenBlockWins() {
        ModConfig.INSTANCE.dojo.swiftness = true;
        startTest("Swiftness");
        assertNull(DojoSwiftness.lastBlock(), "noch kein Block");
        DojoSwiftness.onBlockUpdate(new BlockPos(1, 64, 2), true);
        assertEquals(new BlockPos(1, 64, 2), DojoSwiftness.lastBlock());
        DojoSwiftness.onBlockUpdate(new BlockPos(5, 64, 9), true);
        assertEquals(new BlockPos(5, 64, 9), DojoSwiftness.lastBlock(), "der neue Block loest den alten ab");
    }

    @Test
    void otherBlocksChangeNothing() {
        ModConfig.INSTANCE.dojo.swiftness = true;
        startTest("Swiftness");
        DojoSwiftness.onBlockUpdate(new BlockPos(1, 64, 2), true);
        DojoSwiftness.onBlockUpdate(new BlockPos(7, 64, 7), false);
        DojoSwiftness.onBlockUpdate(null, true);
        assertEquals(new BlockPos(1, 64, 2), DojoSwiftness.lastBlock(), "ein Block, der nicht gruen ist, und eine fehlende Stelle aendern nichts");
    }

    @Test
    void theBlockIsAFixedCopyOfThePosition() {
        // Das Paket mit vielen Updates reicht dieselbe veraenderliche Position wieder und wieder weiter
        ModConfig.INSTANCE.dojo.swiftness = true;
        startTest("Swiftness");
        BlockPos.MutableBlockPos moving = new BlockPos.MutableBlockPos(3, 70, 4);
        DojoSwiftness.onBlockUpdate(moving, true);
        moving.set(9, 9, 9);
        assertEquals(new BlockPos(3, 70, 4), DojoSwiftness.lastBlock(), "die Kopie bleibt, wo sie war");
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
        // Der erste Block des neuen Tests kommt: Die Zahl des alten Tests ist weg, der alte Block auch
        DojoSwiftness.onBlockUpdate(new BlockPos(8, 64, 8), false);
        assertNull(DojoSwiftness.lastBlock(), "ein Block aus dem alten Test darf nicht stehen bleiben");
        DojoSwiftness.onBlockUpdate(new BlockPos(8, 64, 8), true);
        assertEquals(new BlockPos(8, 64, 8), DojoSwiftness.lastBlock());
    }

    // ------------------------------------------------------------------ wann der Helfer arbeitet

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfSwiftness() {
        assertFalse(DojoSwiftness.active(), "Schalter aus");
        ModConfig.INSTANCE.dojo.swiftness = true;
        assertFalse(DojoSwiftness.active(), "nicht in der Arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoSwiftness.active(), "der Test ist noch nicht genannt");
        DojoState.onChatMessage("  Test of Mastery OBJECTIVES");
        assertFalse(DojoSwiftness.active(), "ein anderer Test");
        DojoState.reset();
        startTest("Swiftness");
        assertTrue(DojoSwiftness.active());
        DojoState.onChatMessage("  CHALLENGE FAILED");
        assertFalse(DojoSwiftness.active(), "Test zu Ende");
    }

    @Test
    void theSwitchOf263StopsItAndTheOtherHelpersStayOut() {
        ModConfig.INSTANCE.dojo.swiftness = true;
        startTest("Swiftness");
        assertTrue(DojoSwiftness.active());
        assertFalse(DojoForce.active());
        assertFalse(DojoDiscipline.active());
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoSwiftness.active(), "mit dem 26.3-Schalter aus ruht der Helfer, die Einstellung bleibt");
        assertTrue(ModConfig.INSTANCE.dojo.swiftness);
    }
}
