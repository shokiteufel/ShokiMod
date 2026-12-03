package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mining > Map (30.11.2026): das Mass der Karte (seit 2.9.11 ohne Ueberschrift und ohne Zeile darunter), die Grundgroesse der Punkte und wann der Kasten erscheint */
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

    // ------------------------------------------------------------------ Mass

    @Test
    void theMapFitsInsideThePanelWithItsEdge() {
        int left = CrystalMapPanel.mapLeft();
        assertTrue(left >= 1, "links bleibt Platz fuer den Rand");
        assertTrue(left + CrystalMapPanel.MAP + 1 <= CrystalMapPanel.widthFor(), "rechts auch");
        assertTrue(CrystalMapPanel.mapTop() >= 1, "oben bleibt Platz fuer den Rand");
        assertTrue(CrystalMapPanel.mapTop() + CrystalMapPanel.MAP + 1 <= CrystalMapPanel.heightFor(), "unten auch");
    }

    @Test
    void thePanelIsOnlyAsBigAsTheMapAndItsFrame() {
        // Seit 2.9.11: keine Ueberschrift darueber und keine Zeile darunter - nur die Karte (mit ihrem Rand von einem Punkt) und der Rahmen
        int expected = CrystalMapPanel.MAP + 2 + 2 * HudPanel.padding();
        assertEquals(expected, CrystalMapPanel.widthFor());
        assertEquals(expected, CrystalMapPanel.heightFor(), "quadratisch");
    }

    @Test
    void theMapSitsInTheMiddleOfItsFrame() {
        // Der Rahmen um den Rand der Karte (ein Punkt links und oben, ein Punkt rechts und unten) ist auf allen vier Seiten gleich breit
        int frame = HudPanel.padding();
        assertEquals(frame, CrystalMapPanel.mapLeft() - 1, "links");
        assertEquals(frame, CrystalMapPanel.mapTop() - 1, "oben");
        assertEquals(frame, CrystalMapPanel.widthFor() - (CrystalMapPanel.mapLeft() + CrystalMapPanel.MAP + 1), "rechts");
        assertEquals(frame, CrystalMapPanel.heightFor() - (CrystalMapPanel.mapTop() + CrystalMapPanel.MAP + 1), "unten");
    }

    @Test
    void theSampleInTheEditorHasTheSameSize() {
        CrystalMapPanel sample = new CrystalMapPanel(null, true, 6);
        assertEquals(CrystalMapPanel.widthFor(), sample.width(null), "die Breite haengt von keiner Schrift ab");
        assertEquals(CrystalMapPanel.heightFor(), sample.height());
        assertFalse(sample.isEmpty());
    }

    // ------------------------------------------------------------------ Punkte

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

    // ------------------------------------------------------------------ wann der Kasten erscheint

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
        assertEquals("Crystal Hollows map", panel.settingsSearch(), "danach sucht /shoki hud im Einstellungsfenster - der Name steht in der Beschreibung von Show map");
        assertFalse(panel.from263(), "eine eigene Funktion: ruht nie mit dem 26.3-Schalter");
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
