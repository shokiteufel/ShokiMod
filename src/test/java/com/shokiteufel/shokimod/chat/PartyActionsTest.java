package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PartyActions.Action;
import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Das Menue des Rechtsklicks im Party-Kasten (Wunsch des Users, 6.12.: Player Kick, Open PV, Trade Request; 7.12.: dazu Add Friend fuer wen noch nicht auf der Freundesliste steht) - was zu wem
 * passt und welche Befehle dahinter stehen
 */
class PartyActionsTest {

    @Test
    void anOrdinaryMemberWhoIsAFriendOffersTheThreeOfTheWishInOrder() {
        assertEquals(List.of(Action.KICK, Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Alex", false, false), true, false));
    }

    @Test
    void someoneWhoIsNotAFriendGetsAddFriendAtTheEnd() {
        assertEquals(List.of(Action.KICK, Action.OPEN_PV, Action.TRADE, Action.ADD_FRIEND), PartyActions.actionsFor(new Entry("Alex", false, false), false, false));
    }

    @Test
    void theLeaderCannotBeKicked() {
        assertEquals(List.of(Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Steve", true, false), true, false));
        assertEquals(List.of(Action.OPEN_PV, Action.TRADE, Action.ADD_FRIEND), PartyActions.actionsFor(new Entry("Steve", true, false), false, false));
    }

    @Test
    void youGetTheProfileAndLeavePartyAtTheBottom() {
        for (boolean friend : new boolean[] {true, false}) {
            assertEquals(List.of(Action.OPEN_PV, Action.LEAVE), PartyActions.actionsFor(new Entry("Me", false, true), friend, false));
            assertEquals(List.of(Action.OPEN_PV, Action.LEAVE), PartyActions.actionsFor(new Entry("Me", true, true), friend, true), "auch als Leiter: kein Rauswurf, kein Handel, keine Freundschaft mit sich selbst - aber austreten");
        }
    }

    @Test
    void leavePartyIsOnlyOfferedForYourself() {
        for (boolean friend : new boolean[] {true, false}) {
            for (boolean youLead : new boolean[] {true, false}) {
                assertFalse(PartyActions.actionsFor(new Entry("Alex", false, false), friend, youLead).contains(Action.LEAVE));
                assertFalse(PartyActions.actionsFor(new Entry("Steve", true, false), friend, youLead).contains(Action.LEAVE), "auch nicht beim Leiter, wenn er ein anderer ist");
            }
        }
        assertEquals(Action.LEAVE, PartyActions.actionsFor(new Entry("Me", false, true), true, false).get(1), "ganz unten");
    }

    @Test
    void whileYouLeadThePartyEveryoneElseCanGetTheLead() {
        assertEquals(List.of(Action.KICK, Action.TRANSFER, Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Alex", false, false), true, true),
                "Transfer gleich unter Player Kick");
        assertEquals(List.of(Action.KICK, Action.TRANSFER, Action.OPEN_PV, Action.TRADE, Action.ADD_FRIEND), PartyActions.actionsFor(new Entry("Alex", false, false), false, true));
        assertEquals(List.of(Action.KICK, Action.TRANSFER, Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Away", false, false, true), true, true), "auch bei einem, dessen Verbindung weg ist: Hypixel sagt, wenn es nicht geht");
    }

    @Test
    void withoutTheLeadThereIsNoTransfer() {
        for (boolean friend : new boolean[] {true, false}) {
            assertFalse(PartyActions.actionsFor(new Entry("Alex", false, false), friend, false).contains(Action.TRANSFER), "wer den Lead nicht hat, kann ihn nicht abgeben");
            assertFalse(PartyActions.actionsFor(new Entry("Steve", true, false), friend, false).contains(Action.TRANSFER));
            assertFalse(PartyActions.actionsFor(new Entry("Steve", true, false), friend, true).contains(Action.TRANSFER), "dem, der schon Leiter ist, gibt man ihn nicht");
        }
    }

    @Test
    void yourOwnMenuNeverOffersTransfer() {
        assertEquals(List.of(Action.OPEN_PV, Action.LEAVE), PartyActions.actionsFor(new Entry("Me", true, true), true, true), "sich selbst den Lead geben gibt es nicht");
    }

    @Test
    void noEntryNoMenu() {
        assertEquals(List.of(), PartyActions.actionsFor(null, false, false));
        assertEquals(List.of(), PartyActions.actionsFor(null, true, true));
    }

    @Test
    void theLabelsAreTheWordsOfTheWish() {
        assertEquals("Player Kick", Action.KICK.label());
        assertEquals("Transfer", Action.TRANSFER.label());
        assertEquals("Open PV", Action.OPEN_PV.label());
        assertEquals("Trade Request", Action.TRADE.label());
        assertEquals("Add Friend", Action.ADD_FRIEND.label());
        assertEquals("Leave Party", Action.LEAVE.label());
    }

    @Test
    void theCommandsHaveNoSlash() {
        assertEquals("party kick Alex", PartyActions.command(Action.KICK, "Alex"));
        assertEquals("party transfer Alex", PartyActions.command(Action.TRANSFER, "Alex"));
        assertEquals("pv Alex", PartyActions.command(Action.OPEN_PV, "Alex"));
        assertEquals("trade Name_123", PartyActions.command(Action.TRADE, "Name_123"));
        assertEquals("friend add Alex", PartyActions.command(Action.ADD_FRIEND, "Alex"));
        assertEquals("party leave", PartyActions.command(Action.LEAVE, "Me"));
    }

    @Test
    void leavingNeverCarriesAnythingFromTheDisplay() {
        assertEquals("party leave", PartyActions.command(Action.LEAVE, null), "der Befehl braucht keinen Namen");
        assertEquals("party leave", PartyActions.command(Action.LEAVE, "a; b"), "und nimmt keinen mit");
        assertEquals("party leave", PartyActions.command(Action.LEAVE, "WayTooLongForAPlayerName"));
    }

    @Test
    void nothingIsSentForAnythingThatIsNoName() {
        for (Action action : Action.values()) {
            if (action == Action.LEAVE) continue; // "party leave" hat keinen Namen: siehe leavingNeverCarriesAnythingFromTheDisplay
            assertNull(PartyActions.command(action, null));
            assertNull(PartyActions.command(action, ""));
            assertNull(PartyActions.command(action, "two words"), "kein Name: nichts schicken");
            assertNull(PartyActions.command(action, "a; b"), "nichts, was einen zweiten Befehl einschleusen koennte");
            assertNull(PartyActions.command(action, "WayTooLongForAPlayerName"), "laenger als 16 Zeichen ist kein Name");
        }
        assertNull(PartyActions.command(null, "Alex"));
    }
}
