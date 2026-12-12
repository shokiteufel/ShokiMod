package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.render.hud.SafariHud.Panel;

import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * With inventory, chest and storage, skill progress and its bar lie BELOW the window (user's report, 4.12., picture of the Skysoft storage with the line "[105] +901.4 Fishing" and the red bar
 * above it: "exp bar should be under inv. and storage"). The drawing needs the game; what is checked here is who is drawn in which pass.
 */
class SafariHudBelowWindowsTest {

    @Test
    void onlyTheSkillProgressBoxesLieBelowTheWindows() {
        for (Panel panel : Panel.values()) {
            boolean expected = panel == Panel.SKILL_PROGRESS || panel == Panel.SKILL_BAR;
            assertEquals(expected, panel.belowWindows(), panel.name());
        }
    }

    @Test
    void theInventoryAndEveryWindowWithSlotsCount() {
        assertTrue(SafariHud.isWindowWithSlots(InventoryScreen.class), "the inventory from the picture");
        assertTrue(SafariHud.isWindowWithSlots(ContainerScreen.class), "a chest, the storage, the Bazaar");
        assertTrue(SafariHud.isWindowWithSlots(AbstractContainerScreen.class));
    }

    @Test
    void otherWindowsAndNoWindowDoNot() {
        assertFalse(SafariHud.isWindowWithSlots(ChatScreen.class));
        assertFalse(SafariHud.isWindowWithSlots(PauseScreen.class));
        assertFalse(SafariHud.isWindowWithSlots(null));
    }

    @Test
    void withoutAWindowTheUsualPassDrawsEverything() {
        for (Panel panel : Panel.values()) {
            assertTrue(SafariHud.drawsInPass(panel, false, false), panel.name());
            assertFalse(SafariHud.drawsInPass(panel, false, true), "the lower pass does not run without a window: " + panel.name());
        }
    }

    @Test
    void withAWindowTheLowerBoxesMoveToTheLowerPass() {
        assertFalse(SafariHud.drawsInPass(Panel.SKILL_BAR, true, false), "not above the window");
        assertTrue(SafariHud.drawsInPass(Panel.SKILL_BAR, true, true), "but below it");
        assertFalse(SafariHud.drawsInPass(Panel.SKILL_PROGRESS, true, false));
        assertTrue(SafariHud.drawsInPass(Panel.SKILL_PROGRESS, true, true));
        assertTrue(SafariHud.drawsInPass(Panel.PROFIT, true, false), "all others stay above the window");
        assertFalse(SafariHud.drawsInPass(Panel.PROFIT, true, true));
    }

    @Test
    void everyBoxIsDrawnInExactlyOnePassInEveryState() {
        for (Panel panel : Panel.values()) {
            for (boolean window : new boolean[] {false, true}) {
                boolean usual = SafariHud.drawsInPass(panel, window, false);
                boolean lower = SafariHud.drawsInPass(panel, window, true);
                assertTrue(usual ^ lower, panel + " with window=" + window + ": exactly one pass, never two and never none");
            }
        }
    }
}
