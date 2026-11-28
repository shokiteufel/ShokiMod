package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig.HudCategory.HudWhen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Wann ein Kasten zu sehen ist (HUD-Editor: Always, Outside only, Inventory only). Bei der Karte der Plots meint "Inventory only" das eigene Inventar: Sie stand mit "jedes offene
 * Fenster" auch im Basar, im Auktionshaus und im Handwerks-Fenster (Meldung des Users, 28.11., mit einem Bild: "nur wenn das normale Inventar auf ist").
 */
class PanelShowsWhenTest {

    private static boolean shows(HudWhen when, boolean menuOpen, boolean ownInventoryOpen, boolean ownOnly) {
        return SafariHud.Panel.showsFor(when, menuOpen, ownInventoryOpen, ownOnly);
    }

    // ------------------------------------------------------------------ die Karte der Plots: nur das eigene Inventar

    @Test
    void thePlotMapMeansTheOwnInventoryWhenItSaysInventoryOnly() {
        assertTrue(SafariHud.Panel.GARDEN_PLOTS.ownInventoryOnly());
    }

    @Test
    void thePlotMapShowsWithTheOwnInventoryOpen() {
        assertTrue(shows(HudWhen.INVENTORY, true, true, true), "das normale Inventar: Bild 1 des Users");
    }

    @Test
    void thePlotMapDoesNotShowInAnotherWindow() {
        // Basar, Auktionshaus, Handwerks-Fenster, Kisten: ein Fenster ist offen, aber nicht das eigene Inventar
        assertFalse(shows(HudWhen.INVENTORY, true, false, true));
    }

    @Test
    void thePlotMapDoesNotShowWithoutAnyWindow() {
        assertFalse(shows(HudWhen.INVENTORY, false, false, true));
    }

    // ------------------------------------------------------------------ alle anderen Kaesten: wie bisher

    @Test
    void everyOtherBoxStillMeansAnyOpenWindow() {
        for (SafariHud.Panel panel : SafariHud.Panel.values()) {
            if (panel == SafariHud.Panel.GARDEN_PLOTS) continue;
            assertFalse(panel.ownInventoryOnly(), panel + " soll sich nicht aendern");
        }
        assertTrue(shows(HudWhen.INVENTORY, true, false, false), "irgendein Fenster");
        assertTrue(shows(HudWhen.INVENTORY, true, true, false));
        assertFalse(shows(HudWhen.INVENTORY, false, false, false), "kein Fenster");
    }

    // ------------------------------------------------------------------ Outside only und Always: fuer alle gleich

    @Test
    void outsideOnlyMeansNoWindowAtAll() {
        for (boolean ownOnly : new boolean[] {false, true}) {
            assertTrue(shows(HudWhen.WORLD, false, false, ownOnly), "kein Fenster offen");
            assertFalse(shows(HudWhen.WORLD, true, false, ownOnly), "ein Fenster offen (Basar ...): auch bei der Karte der Plots nicht draussen");
            assertFalse(shows(HudWhen.WORLD, true, true, ownOnly), "das eigene Inventar ist ein Fenster");
        }
    }

    @Test
    void alwaysShowsInEveryCase() {
        for (boolean menu : new boolean[] {false, true}) {
            for (boolean own : new boolean[] {false, true}) {
                for (boolean ownOnly : new boolean[] {false, true}) {
                    assertTrue(shows(HudWhen.ALWAYS, menu, own, ownOnly));
                }
            }
        }
    }
}
