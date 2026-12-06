package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PartyActions.Action;
import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Das Menue des Rechtsklicks im Party-Kasten (Wunsch des Users, 6.12.: Player Kick, Open PV, Trade Request; 7.12.: dazu Add Friend fuer wen noch nicht auf der Freundesliste steht) - was zu wem
 * passt und welche Befehle dahinter stehen
 */
class PartyActionsTest {

    @Test
    void anOrdinaryMemberWhoIsAFriendOffersTheThreeOfTheWishInOrder() {
        assertEquals(List.of(Action.KICK, Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Alex", false, false), true));
    }

    @Test
    void someoneWhoIsNotAFriendGetsAddFriendAtTheEnd() {
        assertEquals(List.of(Action.KICK, Action.OPEN_PV, Action.TRADE, Action.ADD_FRIEND), PartyActions.actionsFor(new Entry("Alex", false, false), false));
    }

    @Test
    void theLeaderCannotBeKicked() {
        assertEquals(List.of(Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Steve", true, false), true));
        assertEquals(List.of(Action.OPEN_PV, Action.TRADE, Action.ADD_FRIEND), PartyActions.actionsFor(new Entry("Steve", true, false), false));
    }

    @Test
    void youOnlyGetTheProfile() {
        for (boolean friend : new boolean[] {true, false}) {
            assertEquals(List.of(Action.OPEN_PV), PartyActions.actionsFor(new Entry("Me", false, true), friend));
            assertEquals(List.of(Action.OPEN_PV), PartyActions.actionsFor(new Entry("Me", true, true), friend), "auch als Leiter: kein Rauswurf, kein Handel, keine Freundschaft mit sich selbst");
        }
    }

    @Test
    void noEntryNoMenu() {
        assertEquals(List.of(), PartyActions.actionsFor(null, false));
        assertEquals(List.of(), PartyActions.actionsFor(null, true));
    }

    @Test
    void theLabelsAreTheWordsOfTheWish() {
        assertEquals("Player Kick", Action.KICK.label());
        assertEquals("Open PV", Action.OPEN_PV.label());
        assertEquals("Trade Request", Action.TRADE.label());
        assertEquals("Add Friend", Action.ADD_FRIEND.label());
    }

    @Test
    void theCommandsHaveNoSlash() {
        assertEquals("party kick Alex", PartyActions.command(Action.KICK, "Alex"));
        assertEquals("pv Alex", PartyActions.command(Action.OPEN_PV, "Alex"));
        assertEquals("trade Name_123", PartyActions.command(Action.TRADE, "Name_123"));
        assertEquals("friend add Alex", PartyActions.command(Action.ADD_FRIEND, "Alex"));
    }

    @Test
    void nothingIsSentForAnythingThatIsNoName() {
        for (Action action : Action.values()) {
            assertNull(PartyActions.command(action, null));
            assertNull(PartyActions.command(action, ""));
            assertNull(PartyActions.command(action, "two words"), "kein Name: nichts schicken");
            assertNull(PartyActions.command(action, "a; b"), "nichts, was einen zweiten Befehl einschleusen koennte");
            assertNull(PartyActions.command(action, "WayTooLongForAPlayerName"), "laenger als 16 Zeichen ist kein Name");
        }
        assertNull(PartyActions.command(null, "Alex"));
    }
}
