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
 * Skill progress und sein Balken liegen bei Inventar, Kiste und Storage UNTER dem Fenster (Meldung des Users, 4.12., Bild des Skysoft-Lagers mit der Zeile "[105] +901.4 Fishing" und dem roten Balken
 * darueber: "exp bar soll unter inv. und storage sein"). Das Zeichnen braucht das Spiel; geprueft wird hier, wer in welchem Durchgang gezeichnet wird.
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
        assertTrue(SafariHud.isWindowWithSlots(InventoryScreen.class), "das Inventar des Bildes");
        assertTrue(SafariHud.isWindowWithSlots(ContainerScreen.class), "eine Kiste, das Storage, der Basar");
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
            assertFalse(SafariHud.drawsInPass(panel, false, true), "der untere Durchgang laeuft ohne Fenster nicht: " + panel.name());
        }
    }

    @Test
    void withAWindowTheLowerBoxesMoveToTheLowerPass() {
        assertFalse(SafariHud.drawsInPass(Panel.SKILL_BAR, true, false), "nicht ueber dem Fenster");
        assertTrue(SafariHud.drawsInPass(Panel.SKILL_BAR, true, true), "sondern darunter");
        assertFalse(SafariHud.drawsInPass(Panel.SKILL_PROGRESS, true, false));
        assertTrue(SafariHud.drawsInPass(Panel.SKILL_PROGRESS, true, true));
        assertTrue(SafariHud.drawsInPass(Panel.PROFIT, true, false), "alle anderen bleiben ueber dem Fenster");
        assertFalse(SafariHud.drawsInPass(Panel.PROFIT, true, true));
    }

    @Test
    void everyBoxIsDrawnInExactlyOnePassInEveryState() {
        for (Panel panel : Panel.values()) {
            for (boolean window : new boolean[] {false, true}) {
                boolean usual = SafariHud.drawsInPass(panel, window, false);
                boolean lower = SafariHud.drawsInPass(panel, window, true);
                assertTrue(usual ^ lower, panel + " mit Fenster=" + window + ": genau ein Durchgang, nie zwei und nie keiner");
            }
        }
    }
}
