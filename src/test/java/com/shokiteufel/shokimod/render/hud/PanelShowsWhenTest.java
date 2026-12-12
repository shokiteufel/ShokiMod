package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig.HudCategory.HudWhen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * When a box is visible (HUD editor: Always, Outside only, Inventory only). For the map of the plots "Inventory only" means your own inventory: with "any open
 * window" it was also shown in the Bazaar, in the Auction House and in the crafting window (user's report, 28.11., with a picture: "only when the normal inventory is open").
 */
class PanelShowsWhenTest {

    private static boolean shows(HudWhen when, boolean menuOpen, boolean ownInventoryOpen, boolean ownOnly) {
        return SafariHud.Panel.showsFor(when, menuOpen, ownInventoryOpen, ownOnly);
    }

    // ------------------------------------------------------------------ the map of the plots: only your own inventory

    @Test
    void thePlotMapMeansTheOwnInventoryWhenItSaysInventoryOnly() {
        assertTrue(SafariHud.Panel.GARDEN_PLOTS.ownInventoryOnly());
    }

    @Test
    void thePlotMapShowsWithTheOwnInventoryOpen() {
        assertTrue(shows(HudWhen.INVENTORY, true, true, true), "the normal inventory: the user's picture 1");
    }

    @Test
    void thePlotMapDoesNotShowInAnotherWindow() {
        // Bazaar, Auction House, crafting window, chests: a window is open, but not your own inventory
        assertFalse(shows(HudWhen.INVENTORY, true, false, true));
    }

    @Test
    void thePlotMapDoesNotShowWithoutAnyWindow() {
        assertFalse(shows(HudWhen.INVENTORY, false, false, true));
    }

    // ------------------------------------------------------------------ all other boxes: as before

    @Test
    void everyOtherBoxStillMeansAnyOpenWindow() {
        for (SafariHud.Panel panel : SafariHud.Panel.values()) {
            if (panel == SafariHud.Panel.GARDEN_PLOTS) continue;
            assertFalse(panel.ownInventoryOnly(), panel + " should not change");
        }
        assertTrue(shows(HudWhen.INVENTORY, true, false, false), "any window");
        assertTrue(shows(HudWhen.INVENTORY, true, true, false));
        assertFalse(shows(HudWhen.INVENTORY, false, false, false), "no window");
    }

    // ------------------------------------------------------------------ Outside only and Always: the same for all

    @Test
    void outsideOnlyMeansNoWindowAtAll() {
        for (boolean ownOnly : new boolean[] {false, true}) {
            assertTrue(shows(HudWhen.WORLD, false, false, ownOnly), "no window open");
            assertFalse(shows(HudWhen.WORLD, true, false, ownOnly), "a window open (Bazaar ...): not outside, not for the map of the plots either");
            assertFalse(shows(HudWhen.WORLD, true, true, ownOnly), "your own inventory is a window");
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
