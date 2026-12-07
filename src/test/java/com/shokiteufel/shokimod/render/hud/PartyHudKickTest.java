package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Kick by role im Menue des Party-Kastens: eine Zeile weniger, wenn "Player Kick" nicht steht */
class PartyHudKickTest {

    @Test
    void theMenuOfAMemberHasOneRowLessWithoutKick() {
        assertEquals(4, PartyHud.menuPanel(new Entry("Alex", false, false), true, false, true, -1).rowCount(), "Ueberschrift + Kick, PV, Trade");
        assertEquals(3, PartyHud.menuPanel(new Entry("Alex", false, false), true, false, false, -1).rowCount(), "Ueberschrift + PV, Trade");
        assertEquals(4, PartyHud.menuPanel(new Entry("Alex", false, false), false, false, false, -1).rowCount(), "und Add Friend");
    }

    @Test
    void theOldFourArgumentMenuStillHasKick() {
        assertEquals(PartyHud.menuPanel(new Entry("Alex", false, false), true, false, -1).rowCount(), PartyHud.menuPanel(new Entry("Alex", false, false), true, false, true, -1).rowCount());
    }

    @Test
    void yourOwnMenuAndTheLeadersDoNotChange() {
        assertEquals(3, PartyHud.menuPanel(new Entry("Me", false, true), true, false, false, -1).rowCount(), "Ueberschrift + Open PV, Leave Party");
        assertEquals(3, PartyHud.menuPanel(new Entry("Steve", true, false), true, false, false, -1).rowCount(), "der Leiter hatte nie Kick");
    }
}
