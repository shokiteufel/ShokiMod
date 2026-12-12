package com.shokiteufel.shokimod.render.hud;

import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fishing Hook Display (2.10.10, user's report with a picture of the inventory and the alarm text "ALARM!" right across it): With a window with slots open, the box is not there.
 */
class FishingHookHudWindowTest {

    @Test
    void theInventoryAndEveryContainerWindowCovers() {
        assertTrue(FishingHookHud.windowCovers(InventoryScreen.class), "the inventory from the picture");
        assertTrue(FishingHookHud.windowCovers(ContainerScreen.class), "a chest, the Bazaar, a menu");
        assertTrue(FishingHookHud.windowCovers(AbstractContainerScreen.class));
    }

    @Test
    void otherWindowsDoNot() {
        assertFalse(FishingHookHud.windowCovers(ChatScreen.class), "the chat does not lie over items");
        assertFalse(FishingHookHud.windowCovers(PauseScreen.class));
    }

    @Test
    void noWindowIsNoCover() {
        assertFalse(FishingHookHud.windowCovers(null));
    }
}
