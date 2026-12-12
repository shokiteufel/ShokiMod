package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.render.hud.SafariHud.Panel;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * With Skysoft's storage overview (Storage Overlay), of all boxes only Chest value is IN FRONT of it, everything else behind (user's wish, 5.12., picture of the overview with Profit Tracker, guild box,
 * Forge and Bobbin over the pages: "of the whole HUD everything should be behind the Storage overlay, only the Chest value in front of it"). The drawing needs the game; what is checked here is who is drawn
 * in which pass.
 */
class SafariHudStorageOverlayTest {

    @Test
    void onlyChestValueIsDrawnInFrontOfTheOverview() {
        for (Panel panel : Panel.values()) {
            if (panel.belowWindows()) continue;
            assertEquals(panel == Panel.CHEST_VALUE, SafariHud.drawsAtStorage(panel, false), panel.name());
        }
    }

    @Test
    void everyOtherBoxIsDrawnBehindIt() {
        for (Panel panel : Panel.values()) {
            if (panel.belowWindows() || panel == Panel.CHEST_VALUE) continue;
            assertTrue(SafariHud.drawsAtStorage(panel, true), panel.name());
        }
        assertTrue(SafariHud.drawsAtStorage(Panel.PROFIT, true), "the Profit Tracker from the picture");
        assertTrue(SafariHud.drawsAtStorage(Panel.GUILD, true), "the guild box");
        assertTrue(SafariHud.drawsAtStorage(Panel.FORGE, true), "the Forge");
        assertTrue(SafariHud.drawsAtStorage(Panel.LEGION_BOBBIN, true), "Bobbin");
        assertTrue(SafariHud.drawsAtStorage(Panel.EFFECTS, true), "Effects");
    }

    @Test
    void chestValueIsNotDrawnBehind() {
        assertFalse(SafariHud.drawsAtStorage(Panel.CHEST_VALUE, true));
    }

    @Test
    void theBoxesBelowTheWindowStayInTheirOwnPassAndAreInNeitherOfThese() {
        for (Panel panel : Panel.values()) {
            if (!panel.belowWindows()) continue;
            assertFalse(SafariHud.drawsAtStorage(panel, true), panel.name() + " is already below the window, not behind it once more");
            assertFalse(SafariHud.drawsAtStorage(panel, false), panel.name());
        }
    }

    @Test
    void everyBoxIsDrawnInExactlyOnePlaceWhenTheOverviewCoversTheWindow() {
        for (Panel panel : Panel.values()) {
            boolean below = SafariHud.drawsInPass(panel, true, true);
            boolean behind = SafariHud.drawsAtStorage(panel, true);
            boolean front = SafariHud.drawsAtStorage(panel, false);
            int places = (below ? 1 : 0) + (behind ? 1 : 0) + (front ? 1 : 0);
            assertEquals(1, places, panel + ": below the window, behind or in front - exactly once, never twice and never not at all");
        }
    }
}
