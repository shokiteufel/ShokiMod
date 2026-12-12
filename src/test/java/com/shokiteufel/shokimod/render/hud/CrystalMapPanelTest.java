package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mining > Map (30.11.2026): the dimensions of the map (since 2.9.11 without a heading and without a line below), the base size of the dots and when the box appears */
class CrystalMapPanelTest {

    private String savedMap;
    private String savedGametype;

    @BeforeEach
    void freshState() {
        ModConfig.INSTANCE = new ModConfig();
        savedMap = GameState.Server.map;
        savedGametype = GameState.Server.gametype;
    }

    @AfterEach
    void restore() {
        GameState.Server.map = savedMap;
        GameState.Server.gametype = savedGametype;
    }

    // ------------------------------------------------------------------ Dimensions

    @Test
    void theMapFitsInsideThePanelWithItsEdge() {
        int left = CrystalMapPanel.mapLeft();
        assertTrue(left >= 1, "on the left there is room for the border");
        assertTrue(left + CrystalMapPanel.MAP + 1 <= CrystalMapPanel.widthFor(), "on the right too");
        assertTrue(CrystalMapPanel.mapTop() >= 1, "at the top there is room for the border");
        assertTrue(CrystalMapPanel.mapTop() + CrystalMapPanel.MAP + 1 <= CrystalMapPanel.heightFor(), "at the bottom too");
    }

    @Test
    void thePanelIsOnlyAsBigAsTheMapAndItsFrame() {
        // Since 2.9.11: no heading above and no line below - only the map (with its border of one pixel) and the frame
        int expected = CrystalMapPanel.MAP + 2 + 2 * HudPanel.padding();
        assertEquals(expected, CrystalMapPanel.widthFor());
        assertEquals(expected, CrystalMapPanel.heightFor(), "quadratisch");
    }

    @Test
    void theMapSitsInTheMiddleOfItsFrame() {
        // The frame around the border of the map (one pixel left and top, one pixel right and bottom) is equally wide on all four sides
        int frame = HudPanel.padding();
        assertEquals(frame, CrystalMapPanel.mapLeft() - 1, "links");
        assertEquals(frame, CrystalMapPanel.mapTop() - 1, "oben");
        assertEquals(frame, CrystalMapPanel.widthFor() - (CrystalMapPanel.mapLeft() + CrystalMapPanel.MAP + 1), "rechts");
        assertEquals(frame, CrystalMapPanel.heightFor() - (CrystalMapPanel.mapTop() + CrystalMapPanel.MAP + 1), "unten");
    }

    @Test
    void theSampleInTheEditorHasTheSameSize() {
        CrystalMapPanel sample = new CrystalMapPanel(null, true, 6);
        assertEquals(CrystalMapPanel.widthFor(), sample.width(null), "the width does not depend on any font");
        assertEquals(CrystalMapPanel.heightFor(), sample.height());
        assertFalse(sample.isEmpty());
    }

    // ------------------------------------------------------------------ Dots

    @Test
    void aSmallPlaceGetsHalfTheDot() {
        assertEquals(6, CrystalMapPanel.dotSize(false, 6));
        assertEquals(3, CrystalMapPanel.dotSize(true, 6));
    }

    @Test
    void aDotIsNeverSmallerThanTwoPoints() {
        assertEquals(2, CrystalMapPanel.dotSize(true, 3));
        assertEquals(2, CrystalMapPanel.dotSize(false, 0));
        assertEquals(2, CrystalMapPanel.dotSize(true, 0));
    }

    // ------------------------------------------------------------------ when the box appears

    @Test
    void theBoxStaysAwayWhileTheSwitchIsOff() {
        GameState.Server.gametype = "SKYBLOCK";
        GameState.Server.map = "Crystal Hollows";
        assertFalse(CrystalMapHud.shownNow());
    }

    @Test
    void theBoxShowsInTheHollowsWhenSwitchedOn() {
        ModConfig.INSTANCE.mining.map.showMap = true;
        GameState.Server.gametype = "SKYBLOCK";
        GameState.Server.map = "Crystal Hollows";
        assertTrue(CrystalMapHud.shownNow());
    }

    @Test
    void theBoxStaysAwayOutsideTheHollows() {
        ModConfig.INSTANCE.mining.map.showMap = true;
        GameState.Server.gametype = "SKYBLOCK";
        GameState.Server.map = "Dwarven Mines";
        assertFalse(CrystalMapHud.shownNow());
    }

    @Test
    void theBoxIsAPanelOfTheHudEditorAndNotPartOfThe263Functions() {
        SafariHud.Panel panel = SafariHud.Panel.CRYSTAL_MAP;
        assertEquals("Crystal Hollows map", panel.settingsSearch(), "this is what /shoki hud searches for in the settings window - the name is in the description of Show map");
        assertFalse(panel.from263(), "a function of its own: never rests with the 26.3 switch");
    }

    @Test
    void thePanelRemembersItsPlaceInTheConfig() {
        SafariHud.Panel panel = SafariHud.Panel.CRYSTAL_MAP;
        panel.setPosition(0.4f, 0.6f);
        assertEquals(0.4f, ModConfig.INSTANCE.mining.map.hudX, 1e-6f);
        assertEquals(0.6f, ModConfig.INSTANCE.mining.map.hudY, 1e-6f);
        assertEquals(0.4f, panel.x(), 1e-6f);
        assertEquals(0.6f, panel.y(), 1e-6f);
    }
}
