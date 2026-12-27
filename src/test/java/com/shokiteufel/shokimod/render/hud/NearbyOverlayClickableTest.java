package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * When does a window accept clicks on the boxes? In your own inventory every box, in any other window only the hunting button and - since 2.5.11 - the
 * shopping list of the visitors (the user's request: click on the item so that the Bazaar search opens right away; it is also shown in front of the visitor window
 * and the Bazaar, and until now the click there went nowhere).
 */
class NearbyOverlayClickableTest {

    @Test
    void theVisitorListTakesClicksInAnyWindowItStandsIn() {
        // Not your own inventory (chat, visitor, Bazaar), only the list is shown
        assertTrue(NearbyOverlay.anyClickable(false, false, false, false, false, false, true, false, false));
    }

    @Test
    void inAForeignWindowNoOtherBoxTakesClicks() {
        // As before: Profit, Sea Tracker, Skill XP, Plots and Nearby belong to the window in a foreign window
        assertFalse(NearbyOverlay.anyClickable(false, false, true, true, true, true, false, true, false));
        assertFalse(NearbyOverlay.anyClickable(false, false, false, false, false, false, false, false, false));
    }

    @Test
    void theHuntingButtonStillWorksEverywhere() {
        assertTrue(NearbyOverlay.anyClickable(false, true, false, false, false, false, false, false, false));
        assertTrue(NearbyOverlay.anyClickable(true, true, false, false, false, false, false, false, false));
    }

    @Test
    void inTheOwnInventoryEveryBoxThatStandsCounts() {
        assertTrue(NearbyOverlay.anyClickable(true, false, true, false, false, false, false, false, false));
        assertTrue(NearbyOverlay.anyClickable(true, false, false, true, false, false, false, false, false));
        assertTrue(NearbyOverlay.anyClickable(true, false, false, false, true, false, false, false, false));
        assertTrue(NearbyOverlay.anyClickable(true, false, false, false, false, true, false, false, false));
        assertTrue(NearbyOverlay.anyClickable(true, false, false, false, false, false, true, false, false));
        assertTrue(NearbyOverlay.anyClickable(true, false, false, false, false, false, false, true, false));
        assertFalse(NearbyOverlay.anyClickable(true, false, false, false, false, false, false, false, false), "nothing without a box");
    }

    // ---- since 2.6.4: clicks are only accepted where the boxes are also drawn

    @Test
    void theBoxesAreDrawnOverContainerWindowsAndTheChat() {
        assertTrue(NearbyOverlay.panelsDrawnOver(net.minecraft.client.gui.screens.inventory.InventoryScreen.class), "own inventory");
        assertTrue(NearbyOverlay.panelsDrawnOver(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class), "every container (visitor, Bazaar ...)");
        assertTrue(NearbyOverlay.panelsDrawnOver(net.minecraft.client.gui.screens.ChatScreen.class), "Chat");
    }

    @Test
    void noBoxIsDrawnOverTheWindowsOfTheModOrAnyOtherScreen() {
        // The settings window (/shoki): the visitors' shopping list was there invisibly and swallowed clicks on the tabs
        assertFalse(NearbyOverlay.panelsDrawnOver(io.github.notenoughupdates.moulconfig.platform.MoulConfigScreenComponent.class), "Einstellungsfenster");
        assertFalse(NearbyOverlay.panelsDrawnOver(com.shokiteufel.shokimod.gui.HudEditorScreen.class), "HUD editor draws by itself");
        assertFalse(NearbyOverlay.panelsDrawnOver(com.shokiteufel.shokimod.gui.EffectsScreen.class), "another window of the mod");
        assertFalse(NearbyOverlay.panelsDrawnOver(net.minecraft.client.gui.screens.Screen.class), "every other window");
        assertFalse(NearbyOverlay.panelsDrawnOver((Class<?>) null), "no window: there is no click");
    }

    // ---- Party panel (6.12.): a click on a name opens its menu - in your own inventory and, since 2.17.19, in the Party Finder

    @Test
    void thePartyPanelTakesClicksWhereItsMenuOpens() {
        assertTrue(NearbyOverlay.anyClickable(true, false, false, false, false, false, false, false, true), "own inventory: a click on a name");
        assertTrue(NearbyOverlay.anyClickable(false, false, false, false, false, false, false, false, true), "the Party Finder: the caller says so");
    }

    @Test
    void onlyThePartyFinderCountsByItsTitle() {
        assertTrue(NearbyOverlay.partyFinderTitle("Party Finder"));
        assertTrue(NearbyOverlay.partyFinderTitle("Catacombs Party Finder"));
        assertFalse(NearbyOverlay.partyFinderTitle("Large Chest"));
        assertFalse(NearbyOverlay.partyFinderTitle(null));
    }
}
