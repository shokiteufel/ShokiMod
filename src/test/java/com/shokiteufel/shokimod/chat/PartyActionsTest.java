package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PartyActions.Action;
import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The right-click menu in the party box (request from the user, 6.12.: Player Kick, Open PV, Trade Request; 7.12.: plus Add Friend for anyone not yet on the friend list) - what fits whom
 * and which commands are behind it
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
            assertEquals(List.of(Action.OPEN_PV, Action.LEAVE), PartyActions.actionsFor(new Entry("Me", true, true), friend, true), "even as leader: no kick, no trade, no friendship with yourself - but leaving");
        }
    }

    @Test
    void leavePartyIsOnlyOfferedForYourself() {
        for (boolean friend : new boolean[] {true, false}) {
            for (boolean youLead : new boolean[] {true, false}) {
                assertFalse(PartyActions.actionsFor(new Entry("Alex", false, false), friend, youLead).contains(Action.LEAVE));
                assertFalse(PartyActions.actionsFor(new Entry("Steve", true, false), friend, youLead).contains(Action.LEAVE), "not for the leader either when it is someone else");
            }
        }
        assertEquals(Action.LEAVE, PartyActions.actionsFor(new Entry("Me", false, true), true, false).get(1), "at the very bottom");
    }

    @Test
    void whileYouLeadThePartyEveryoneElseCanGetTheLead() {
        assertEquals(List.of(Action.KICK, Action.TRANSFER, Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Alex", false, false), true, true),
                "Transfer right below Player Kick");
        assertEquals(List.of(Action.KICK, Action.TRANSFER, Action.OPEN_PV, Action.TRADE, Action.ADD_FRIEND), PartyActions.actionsFor(new Entry("Alex", false, false), false, true));
        assertEquals(List.of(Action.KICK, Action.TRANSFER, Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Away", false, false, true), true, true), "also for someone whose connection is gone: Hypixel says if it does not work");
    }

    @Test
    void withoutTheLeadThereIsNoTransfer() {
        for (boolean friend : new boolean[] {true, false}) {
            assertFalse(PartyActions.actionsFor(new Entry("Alex", false, false), friend, false).contains(Action.TRANSFER), "whoever does not have the lead cannot hand it over");
            assertFalse(PartyActions.actionsFor(new Entry("Steve", true, false), friend, false).contains(Action.TRANSFER));
            assertFalse(PartyActions.actionsFor(new Entry("Steve", true, false), friend, true).contains(Action.TRANSFER), "you do not give it to the one who is already leader");
        }
    }

    @Test
    void yourOwnMenuNeverOffersTransfer() {
        assertEquals(List.of(Action.OPEN_PV, Action.LEAVE), PartyActions.actionsFor(new Entry("Me", true, true), true, true), "there is no giving yourself the lead");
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
        assertEquals("party leave", PartyActions.command(Action.LEAVE, null), "the command needs no name");
        assertEquals("party leave", PartyActions.command(Action.LEAVE, "a; b"), "and does not take one along");
        assertEquals("party leave", PartyActions.command(Action.LEAVE, "WayTooLongForAPlayerName"));
    }

    @Test
    void nothingIsSentForAnythingThatIsNoName() {
        for (Action action : Action.values()) {
            if (action == Action.LEAVE) continue; // "party leave" has no name: see leavingNeverCarriesAnythingFromTheDisplay
            assertNull(PartyActions.command(action, null));
            assertNull(PartyActions.command(action, ""));
            assertNull(PartyActions.command(action, "two words"), "not a name: send nothing");
            assertNull(PartyActions.command(action, "a; b"), "nothing that could smuggle in a second command");
            assertNull(PartyActions.command(action, "WayTooLongForAPlayerName"), "longer than 16 characters is not a name");
        }
        assertNull(PartyActions.command(null, "Alex"));
    }
}
