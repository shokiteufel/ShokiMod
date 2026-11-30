package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mining > Map (30.11.2026): das Mass der Karte, die Grundgroesse der Punkte, die Zeile darunter und wann der Kasten erscheint */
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
        int titleWidth = 80;
        int left = CrystalMapPanel.mapLeft(titleWidth);
        assertTrue(left >= 1, "links bleibt Platz fuer den Rand");
        assertTrue(left + CrystalMapPanel.MAP + 1 <= CrystalMapPanel.widthFor(titleWidth), "rechts auch");
        assertTrue(CrystalMapPanel.mapTop() + CrystalMapPanel.MAP + 1 < CrystalMapPanel.heightFor(), "unten bleibt Platz fuer die Zeile darunter");
    }

    @Test
    void aWideTitleCentresTheMap() {
        int narrow = CrystalMapPanel.mapLeft(40);
        int wide = CrystalMapPanel.mapLeft(CrystalMapPanel.MAP + 42);
        assertTrue(wide > narrow, "eine breitere Ueberschrift schiebt die Karte nach rechts");
        assertEquals(CrystalMapPanel.widthFor(CrystalMapPanel.MAP + 42), CrystalMapPanel.MAP + 42 + 2 * HudPanel.padding());
    }

    @Test
    void theHeightDoesNotDependOnTheContent() {
        assertEquals(CrystalMapPanel.heightFor(), CrystalMapPanel.heightFor());
        assertTrue(CrystalMapPanel.heightFor() > CrystalMapPanel.MAP);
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

    // ------------------------------------------------------------------ Zeile unter der Karte

    @Test
    void theCaptionCountsTheRealPlaces() {
        assertEquals(12, CrystalMapPanel.PLACES, "13 Orte, ohne Unknown");
        assertEquals("§7" + 3 + " of 12 found", CrystalMapPanel.caption(3, false));
        assertEquals("§8Nothing found yet", CrystalMapPanel.caption(0, false));
    }

    @Test
    void theSampleInTheEditorShowsAFixedCount() {
        assertEquals("§73 of 12 found", CrystalMapPanel.caption(0, true));
        CrystalMapPanel sample = new CrystalMapPanel(null, true, 6);
        assertEquals("§73 of 12 found", sample.captionText(), "das Beispiel nennt eine feste Zahl");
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
