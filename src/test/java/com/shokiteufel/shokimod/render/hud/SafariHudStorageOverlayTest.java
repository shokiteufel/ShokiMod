package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.render.hud.SafariHud.Panel;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bei Skysofts Lager-Uebersicht (Storage Overlay) liegt von allen Kaesten nur Chest value DAVOR, alles andere dahinter (Wunsch des Users, 5.12., Bild der Uebersicht mit Profit Tracker, Gilden-Kasten,
 * Forge und Bobbin ueber den Seiten: "von dem ganzen HUD soll alles hinter dem Storage overlay sein, nur die Chest value davor"). Das Zeichnen braucht das Spiel; geprueft wird hier, wer in welchem
 * Durchgang gezeichnet wird.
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
        assertTrue(SafariHud.drawsAtStorage(Panel.PROFIT, true), "der Profit Tracker des Bildes");
        assertTrue(SafariHud.drawsAtStorage(Panel.GUILD, true), "der Gilden-Kasten");
        assertTrue(SafariHud.drawsAtStorage(Panel.FORGE, true), "die Forge");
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
            assertFalse(SafariHud.drawsAtStorage(panel, true), panel.name() + " liegt schon unter dem Fenster, nicht noch einmal dahinter");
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
            assertEquals(1, places, panel + ": unter dem Fenster, dahinter oder davor - genau einmal, nie zweimal und nie gar nicht");
        }
    }
}
