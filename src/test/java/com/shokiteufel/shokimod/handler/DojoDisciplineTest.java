package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.DojoDiscipline.Sword;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dojo > Discipline helper (requested by the user, 6.12.; rules from Skyblocker): which sword a zombie demands, which one is in your hand and when the helper runs.
 * The outlining itself needs the game; the pure parts are here.
 */
class DojoDisciplineTest {

    private static final String START = "[NPC] Master Tao: Ahhh, here we go! Let's get you into the Arena.";
    private ModConfig saved;

    @BeforeEach
    void vorher() {
        saved = ModConfig.INSTANCE;
        ModConfig.INSTANCE = new ModConfig();
        DojoState.reset();
    }

    @AfterEach
    void nachher() {
        ModConfig.INSTANCE = saved;
        DojoState.reset();
    }

    // ------------------------------------------------------------------ name of the zombie

    @Test
    void theNameOfAZombieNamesTheSword() {
        assertEquals(Sword.WOOD, DojoDiscipline.needed(" Wood"));
        assertEquals(Sword.IRON, DojoDiscipline.needed(" Iron"));
        assertEquals(Sword.GOLD, DojoDiscipline.needed(" Gold"));
        assertEquals(Sword.DIAMOND, DojoDiscipline.needed(" Diamond"));
    }

    @Test
    void theSymbolAndTheColourCodesDoNotMatter() {
        assertEquals(Sword.DIAMOND, DojoDiscipline.needed("Diamond"), "without a symbol");
        assertEquals(Sword.GOLD, DojoDiscipline.needed("§e §6Gold"), "with colour codes");
        assertEquals(Sword.IRON, DojoDiscipline.needed("     iron  "), "spacing and lower case");
        assertEquals(Sword.WOOD, DojoDiscipline.needed("☠ WOOD"), "a different symbol in front");
    }

    @Test
    void anythingElseNamesNoSword() {
        assertNull(DojoDiscipline.needed(null));
        assertNull(DojoDiscipline.needed(""));
        assertNull(DojoDiscipline.needed(" Stone"));
        assertNull(DojoDiscipline.needed("Wood Sword"), "only the name, not the sentence");
        assertNull(DojoDiscipline.needed("Master Tao"));
        assertNull(DojoDiscipline.needed("§c-30"), "a zombie from the Test of Force");
    }

    // ------------------------------------------------------------------ sword in hand

    @Test
    void theSwordInHandComesFromTheSkyBlockId() {
        assertEquals(Sword.WOOD, DojoDiscipline.held("WOOD_SWORD", null));
        assertEquals(Sword.IRON, DojoDiscipline.held("IRON_SWORD", null));
        assertEquals(Sword.GOLD, DojoDiscipline.held("GOLD_SWORD", null));
        assertEquals(Sword.DIAMOND, DojoDiscipline.held("DIAMOND_SWORD", null));
        assertEquals(Sword.DIAMOND, DojoDiscipline.held("diamond_sword", null), "upper and lower case are the same");
    }

    @Test
    void withoutAnIdTheItemOfTheGameDecides() {
        assertEquals(Sword.WOOD, DojoDiscipline.held(null, "wooden_sword"));
        assertEquals(Sword.IRON, DojoDiscipline.held(null, "iron_sword"));
        assertEquals(Sword.GOLD, DojoDiscipline.held(null, "golden_sword"));
        assertEquals(Sword.DIAMOND, DojoDiscipline.held(null, "diamond_sword"));
        assertEquals(Sword.GOLD, DojoDiscipline.held("SOMETHING_ELSE", "golden_sword"), "a foreign ID: the item decides");
    }

    @Test
    void anythingElseInHandIsNoSword() {
        assertNull(DojoDiscipline.held(null, null), "empty hand");
        assertNull(DojoDiscipline.held("ASPECT_OF_THE_END", "diamond_shovel"));
        assertNull(DojoDiscipline.held(null, "bow"));
        assertNull(DojoDiscipline.held("STONE_SWORD", "stone_sword"), "stone is not part of the test");
    }

    // ------------------------------------------------------------------ outline

    @Test
    void onlyTheRightSwordOutlinesTheZombie() {
        for (Sword needed : Sword.values()) {
            for (Sword held : Sword.values()) {
                assertEquals(needed == held, DojoDiscipline.shouldGlow(needed, held), needed + " with " + held);
            }
            assertFalse(DojoDiscipline.shouldGlow(needed, null), "no sword in hand");
        }
        assertFalse(DojoDiscipline.shouldGlow(null, Sword.WOOD), "a zombie without a sword name");
        assertFalse(DojoDiscipline.shouldGlow(null, null));
    }

    @Test
    void theColoursAreTheOnesOfSkyblocker() {
        assertEquals(0xA52A2A, Sword.WOOD.rgb);
        assertEquals(0xC0C0C0, Sword.IRON.rgb);
        assertEquals(0xFFD700, Sword.GOLD.rgb);
        assertEquals(0x00FFFF, Sword.DIAMOND.rgb);
    }

    // ------------------------------------------------------------------ when the helper runs

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfDiscipline() {
        assertFalse(DojoDiscipline.active(), "switch off");
        ModConfig.INSTANCE.dojo.discipline = true;
        assertFalse(DojoDiscipline.active(), "not in the arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoDiscipline.active(), "the test has not been named yet");
        DojoState.onChatMessage("  Test of Force OBJECTIVES");
        assertFalse(DojoDiscipline.active(), "a different test");
        DojoState.reset();
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Discipline OBJECTIVES");
        assertTrue(DojoDiscipline.active());
        DojoState.onChatMessage("  CHALLENGE COMPLETED");
        assertFalse(DojoDiscipline.active(), "test over");
    }

    @Test
    void theSwitchOf263StopsIt() {
        ModConfig.INSTANCE.dojo.discipline = true;
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Discipline OBJECTIVES");
        assertTrue(DojoDiscipline.active());
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoDiscipline.active(), "with the 26.3 switch off the helper does nothing, the setting remains");
        assertTrue(ModConfig.INSTANCE.dojo.discipline);
    }
}
