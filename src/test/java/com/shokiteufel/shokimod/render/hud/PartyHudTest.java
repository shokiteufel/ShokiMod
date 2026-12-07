package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Das Menue des Party-Kastens: wo es steht (immer ganz auf dem Bildschirm) und was es zeigt */
class PartyHudTest {

    @Test
    void theMenuStandsWhereTheClickWasIfThereIsRoom() {
        assertEquals(100, PartyHud.fit(100.4, 60, 400));
        assertEquals(100, PartyHud.fit(99.6, 60, 400), "gerundet");
    }

    @Test
    void theMenuIsPushedBackOntoTheScreenAtTheRightAndBottomEdge() {
        assertEquals(340, PartyHud.fit(390, 60, 400), "rechts: so weit zurueck, dass es endet, wo der Bildschirm endet");
        assertEquals(0, PartyHud.fit(-5, 60, 400), "nie vor den linken Rand");
    }

    @Test
    void aMenuLargerThanTheScreenStartsAtTheEdge() {
        assertEquals(0, PartyHud.fit(50, 500, 400));
    }

    @Test
    void theMenuHasTheNameAsTitleAndOneRowPerAction() {
        // Ueberschrift + drei Zeilen bei einem Mitglied, das schon Freund ist; Ueberschrift + zwei bei einem selbst (Open PV, Leave Party)
        assertEquals(4, PartyHud.menuPanel(new Entry("Alex", false, false), true, false, -1).rowCount());
        assertEquals(3, PartyHud.menuPanel(new Entry("Steve", true, false), true, false, -1).rowCount());
        assertEquals(3, PartyHud.menuPanel(new Entry("Me", false, true), true, false, -1).rowCount());
    }

    @Test
    void someoneWhoIsNoFriendYetGetsOneRowMoreForAddFriend() {
        assertEquals(5, PartyHud.menuPanel(new Entry("Alex", false, false), false, false, -1).rowCount());
        assertEquals(4, PartyHud.menuPanel(new Entry("Steve", true, false), false, false, -1).rowCount());
        assertEquals(3, PartyHud.menuPanel(new Entry("Me", false, true), false, false, -1).rowCount(), "bei einem selbst nie Add Friend - aber immer Leave Party");
    }

    @Test
    void whileYouLeadTheOthersGetOneRowMoreForTransfer() {
        assertEquals(5, PartyHud.menuPanel(new Entry("Alex", false, false), true, true, -1).rowCount(), "Ueberschrift + Kick, Transfer, PV, Trade");
        assertEquals(6, PartyHud.menuPanel(new Entry("Alex", false, false), false, true, -1).rowCount(), "und Add Friend");
        assertEquals(3, PartyHud.menuPanel(new Entry("Me", true, true), false, true, -1).rowCount(), "bei einem selbst nie Transfer");
    }
}
