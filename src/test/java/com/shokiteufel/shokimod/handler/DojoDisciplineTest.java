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
 * Dojo > Discipline helper (Wunsch des Users, 6.12.; Regeln von Skyblocker): welches Schwert ein Zombie verlangt, welches in der Hand liegt und wann der Helfer laeuft.
 * Das Umranden selbst braucht das Spiel; hier stehen die reinen Teile.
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

    // ------------------------------------------------------------------ Name des Zombies

    @Test
    void theNameOfAZombieNamesTheSword() {
        assertEquals(Sword.WOOD, DojoDiscipline.needed(" Wood"));
        assertEquals(Sword.IRON, DojoDiscipline.needed(" Iron"));
        assertEquals(Sword.GOLD, DojoDiscipline.needed(" Gold"));
        assertEquals(Sword.DIAMOND, DojoDiscipline.needed(" Diamond"));
    }

    @Test
    void theSymbolAndTheColourCodesDoNotMatter() {
        assertEquals(Sword.DIAMOND, DojoDiscipline.needed("Diamond"), "ohne Zeichen");
        assertEquals(Sword.GOLD, DojoDiscipline.needed("§e §6Gold"), "mit Farbcodes");
        assertEquals(Sword.IRON, DojoDiscipline.needed("     iron  "), "Abstaende und Kleinschreibung");
        assertEquals(Sword.WOOD, DojoDiscipline.needed("☠ WOOD"), "ein anderes Zeichen davor");
    }

    @Test
    void anythingElseNamesNoSword() {
        assertNull(DojoDiscipline.needed(null));
        assertNull(DojoDiscipline.needed(""));
        assertNull(DojoDiscipline.needed(" Stone"));
        assertNull(DojoDiscipline.needed("Wood Sword"), "nur der Name, nicht der Satz");
        assertNull(DojoDiscipline.needed("Master Tao"));
        assertNull(DojoDiscipline.needed("§c-30"), "ein Zombie aus dem Test of Force");
    }

    // ------------------------------------------------------------------ Schwert in der Hand

    @Test
    void theSwordInHandComesFromTheSkyBlockId() {
        assertEquals(Sword.WOOD, DojoDiscipline.held("WOOD_SWORD", null));
        assertEquals(Sword.IRON, DojoDiscipline.held("IRON_SWORD", null));
        assertEquals(Sword.GOLD, DojoDiscipline.held("GOLD_SWORD", null));
        assertEquals(Sword.DIAMOND, DojoDiscipline.held("DIAMOND_SWORD", null));
        assertEquals(Sword.DIAMOND, DojoDiscipline.held("diamond_sword", null), "Gross- und Kleinschreibung gleich");
    }

    @Test
    void withoutAnIdTheItemOfTheGameDecides() {
        assertEquals(Sword.WOOD, DojoDiscipline.held(null, "wooden_sword"));
        assertEquals(Sword.IRON, DojoDiscipline.held(null, "iron_sword"));
        assertEquals(Sword.GOLD, DojoDiscipline.held(null, "golden_sword"));
        assertEquals(Sword.DIAMOND, DojoDiscipline.held(null, "diamond_sword"));
        assertEquals(Sword.GOLD, DojoDiscipline.held("SOMETHING_ELSE", "golden_sword"), "eine fremde Kennung: der Gegenstand entscheidet");
    }

    @Test
    void anythingElseInHandIsNoSword() {
        assertNull(DojoDiscipline.held(null, null), "leere Hand");
        assertNull(DojoDiscipline.held("ASPECT_OF_THE_END", "diamond_shovel"));
        assertNull(DojoDiscipline.held(null, "bow"));
        assertNull(DojoDiscipline.held("STONE_SWORD", "stone_sword"), "Stein gehoert nicht zum Test");
    }

    // ------------------------------------------------------------------ Umriss

    @Test
    void onlyTheRightSwordOutlinesTheZombie() {
        for (Sword needed : Sword.values()) {
            for (Sword held : Sword.values()) {
                assertEquals(needed == held, DojoDiscipline.shouldGlow(needed, held), needed + " mit " + held);
            }
            assertFalse(DojoDiscipline.shouldGlow(needed, null), "kein Schwert in der Hand");
        }
        assertFalse(DojoDiscipline.shouldGlow(null, Sword.WOOD), "ein Zombie ohne Schwertname");
        assertFalse(DojoDiscipline.shouldGlow(null, null));
    }

    @Test
    void theColoursAreTheOnesOfSkyblocker() {
        assertEquals(0xA52A2A, Sword.WOOD.rgb);
        assertEquals(0xC0C0C0, Sword.IRON.rgb);
        assertEquals(0xFFD700, Sword.GOLD.rgb);
        assertEquals(0x00FFFF, Sword.DIAMOND.rgb);
    }

    // ------------------------------------------------------------------ wann der Helfer laeuft

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfDiscipline() {
        assertFalse(DojoDiscipline.active(), "Schalter aus");
        ModConfig.INSTANCE.dojo.discipline = true;
        assertFalse(DojoDiscipline.active(), "nicht in der Arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoDiscipline.active(), "der Test ist noch nicht genannt");
        DojoState.onChatMessage("  Test of Force OBJECTIVES");
        assertFalse(DojoDiscipline.active(), "ein anderer Test");
        DojoState.reset();
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Discipline OBJECTIVES");
        assertTrue(DojoDiscipline.active());
        DojoState.onChatMessage("  CHALLENGE COMPLETED");
        assertFalse(DojoDiscipline.active(), "Test zu Ende");
    }

    @Test
    void theSwitchOf263StopsIt() {
        ModConfig.INSTANCE.dojo.discipline = true;
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Discipline OBJECTIVES");
        assertTrue(DojoDiscipline.active());
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoDiscipline.active(), "mit dem 26.3-Schalter aus tut der Helfer nichts, die Einstellung bleibt");
        assertTrue(ModConfig.INSTANCE.dojo.discipline);
    }
}
