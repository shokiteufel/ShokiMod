package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The mining box: What is selected in the HUD editor under "Areas" (picture 1) takes priority over "Show where" in the settings window (picture 2)
 * (user 16.11.: "the view in /shoki hud should take priority instead of screen 2").
 */
class MiningPanelAreasVorrangTest {

    private String mapVorher;

    @BeforeEach
    void frischeConfig() {
        ModConfig.INSTANCE = new ModConfig();
        mapVorher = GameState.Server.map;
    }

    @AfterEach
    void aufraeumen() {
        GameState.Server.map = mapVorher;
    }

    private static boolean zeigtHier() {
        return SafariHud.Panel.MINING.showsHere();
    }

    private static void areas(String... gewaehlt) {
        ModConfig.INSTANCE.hud.areasFor("MINING").addAll(java.util.List.of(gewaehlt));
    }

    @Test
    void withoutAChoiceTheSettingDecides() {
        GameState.Server.map = "Crimson Isle";
        ModConfig.INSTANCE.mining.hud.visibility = ModConfig.HudVisibility.MINING_ISLANDS;
        assertFalse(zeigtHier(), "Mining islands: on the Crimson Isle the tab list reads no commissions, the box stays away");

        ModConfig.INSTANCE.mining.hud.visibility = ModConfig.HudVisibility.EVERYWHERE;
        assertTrue(zeigtHier(), "Everywhere: ueberall");
    }

    @Test
    void aChosenAreaOverridesMiningIslands() {
        GameState.Server.map = "Crimson Isle";
        ModConfig.INSTANCE.mining.hud.visibility = ModConfig.HudVisibility.MINING_ISLANDS;
        areas("Crimson Isle");
        assertTrue(zeigtHier(), "the choice in the HUD editor overrides Mining islands");
    }

    @Test
    void aChosenAreaOverridesEverywhere() {
        GameState.Server.map = "Crimson Isle";
        ModConfig.INSTANCE.mining.hud.visibility = ModConfig.HudVisibility.EVERYWHERE;
        areas("Dwarven Mines");
        assertFalse(zeigtHier(), "the choice in the HUD editor overrides Everywhere: only in the Dwarven Mines");

        GameState.Server.map = "Dwarven Mines";
        assertTrue(zeigtHier());
    }

    @Test
    void clearingTheChoiceGivesTheDecisionBackToTheSetting() {
        GameState.Server.map = "Crimson Isle";
        ModConfig.INSTANCE.mining.hud.visibility = ModConfig.HudVisibility.EVERYWHERE;
        areas("Dwarven Mines");
        assertFalse(zeigtHier());

        ModConfig.INSTANCE.hud.areasFor("MINING").clear();
        assertTrue(zeigtHier(), "Clear all in the picker: Show where applies again");
    }
}
