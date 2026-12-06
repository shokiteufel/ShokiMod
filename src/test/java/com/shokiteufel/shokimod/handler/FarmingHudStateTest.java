package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Farming HUD: was als Schlag zaehlt, und wann der Kasten steht */
class FarmingHudStateTest {

    private ModConfig savedConfig;
    private String savedMap;

    @BeforeEach
    void setUp() {
        savedConfig = ModConfig.INSTANCE;
        savedMap = GameState.Server.map;
        ModConfig.INSTANCE = new ModConfig();
        FarmingHudState.reset();
    }

    @AfterEach
    void tearDown() {
        FarmingHudState.reset();
        ModConfig.INSTANCE = savedConfig;
        GameState.Server.map = savedMap;
    }

    @Test
    void aRipeCropCounts() {
        assertTrue(FarmingHudState.countBreak("wheat", 7, 1L, 10_000L));
        assertEquals(1L, FarmingHudState.blocks());
        assertTrue(FarmingHudState.bps(10_000L) > 0.0);
    }

    @Test
    void aYoungPlantDoesNotCount() {
        assertFalse(FarmingHudState.countBreak("wheat", 0, 1L, 10_000L));
        assertFalse(FarmingHudState.countBreak("carrots", 0, 2L, 10_000L));
        assertEquals(0L, FarmingHudState.blocks());
        assertEquals(0.0, FarmingHudState.bps(10_000L));
    }

    @Test
    void youngSugarCaneAndCactusDoCount() {
        assertTrue(FarmingHudState.countBreak("sugar_cane", 0, 1L, 10_000L));
        assertTrue(FarmingHudState.countBreak("cactus", 0, 2L, 10_050L));
        assertEquals(2L, FarmingHudState.blocks());
    }

    @Test
    void noCropNeverCounts() {
        assertFalse(FarmingHudState.countBreak("stone", -1, 1L, 10_000L));
        assertFalse(FarmingHudState.countBreak("farmland", -1, 2L, 10_000L));
        assertEquals(0L, FarmingHudState.blocks());
    }

    @Test
    void theSameBlockTwiceInARowCountsOnce() {
        assertTrue(FarmingHudState.countBreak("melon", -1, 5L, 10_000L));
        assertFalse(FarmingHudState.countBreak("melon", -1, 5L, 10_050L));
        assertFalse(FarmingHudState.countBreak("melon", -1, 5L, 10_100L));
        assertEquals(1L, FarmingHudState.blocks());
    }

    @Test
    void goingBackToAnEarlierBlockCountsAgain() {
        assertTrue(FarmingHudState.countBreak("melon", -1, 5L, 10_000L));
        assertTrue(FarmingHudState.countBreak("melon", -1, 6L, 10_050L));
        assertTrue(FarmingHudState.countBreak("melon", -1, 5L, 10_100L));
        assertEquals(3L, FarmingHudState.blocks());
    }

    @Test
    void aBlockThatDoesNotCountDoesNotTakeTheSpotOfTheLastOne() {
        // SkyHanni merkt sich den Ort erst nach den Pruefungen: ein junges Weizenfeld dazwischen aendert nichts
        assertTrue(FarmingHudState.countBreak("wheat", 7, 5L, 10_000L));
        assertFalse(FarmingHudState.countBreak("wheat", 0, 6L, 10_020L));
        assertFalse(FarmingHudState.countBreak("wheat", 7, 5L, 10_040L));
        assertEquals(1L, FarmingHudState.blocks());
    }

    @Test
    void resetForgetsBlocksAndRate() {
        FarmingHudState.countBreak("wheat", 7, 1L, 10_000L);
        FarmingHudState.reset();
        assertEquals(0L, FarmingHudState.blocks());
        assertEquals(0.0, FarmingHudState.bps(10_000L));
        assertTrue(FarmingHudState.countBreak("wheat", 7, 1L, 10_100L), "nach dem Vergessen zaehlt derselbe Block wieder");
    }

    // ------------------------------------------------------------------ wann der Kasten steht

    @Test
    void outsideTheGardenTheBoxIsNeverActive() {
        GameState.Server.map = "Hub";
        ModConfig.INSTANCE.garden.farmingHud.onlyWithTool = false;
        assertFalse(FarmingHudState.activeNow(10_000L));
    }

    @Test
    void inTheGardenWithoutAToolAndWithoutABreakTheBoxStaysAway() {
        GameState.Server.map = "Garden";
        assertTrue(ModConfig.INSTANCE.garden.farmingHud.onlyWithTool, "von Haus aus nur mit Werkzeug");
        assertFalse(FarmingHudState.activeNow(10_000L));
    }

    @Test
    void aRecentBreakShowsTheBoxEvenWithAToolTheListDoesNotKnow() {
        GameState.Server.map = "The Garden";
        FarmingHudState.countBreak("wheat", 7, 1L, 10_000L);
        assertTrue(FarmingHudState.activeNow(10_000L));
        assertTrue(FarmingHudState.activeNow(14_900L));
        assertFalse(FarmingHudState.activeNow(15_000L), "fuenf Sekunden nach dem letzten Schlag ist er wieder weg");
    }

    @Test
    void withTheToolSwitchOffTheBoxStandsInTheWholeGarden() {
        GameState.Server.map = "Garden";
        ModConfig.INSTANCE.garden.farmingHud.onlyWithTool = false;
        assertTrue(FarmingHudState.activeNow(10_000L));
    }
}
