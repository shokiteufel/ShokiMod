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
 * Fishing Hook Display (2.10.10, Meldung des Users mit Bild des Inventars und dem Alarmtext "ALARM!" quer darueber): Bei einem offenen Fenster mit Plaetzen steht der Kasten nicht da.
 */
class FishingHookHudWindowTest {

    @Test
    void theInventoryAndEveryContainerWindowCovers() {
        assertTrue(FishingHookHud.windowCovers(InventoryScreen.class), "das Inventar des Bildes");
        assertTrue(FishingHookHud.windowCovers(ContainerScreen.class), "eine Kiste, der Basar, ein Menue");
        assertTrue(FishingHookHud.windowCovers(AbstractContainerScreen.class));
    }

    @Test
    void otherWindowsDoNot() {
        assertFalse(FishingHookHud.windowCovers(ChatScreen.class), "der Chat liegt nicht ueber Gegenstaenden");
        assertFalse(FishingHookHud.windowCovers(PauseScreen.class));
    }

    @Test
    void noWindowIsNoCover() {
        assertFalse(FishingHookHud.windowCovers(null));
    }
}
