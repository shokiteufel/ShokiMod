package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PartyActions.Action;
import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Das Menue des Rechtsklicks im Party-Kasten (Wunsch des Users, 6.12.): Player Kick, Open PV, Trade Request - was zu wem passt und welche Befehle dahinter stehen */
class PartyActionsTest {

    @Test
    void anOrdinaryMemberOffersAllThreeInTheOrderOfTheWish() {
        assertEquals(List.of(Action.KICK, Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Alex", false, false)));
    }

    @Test
    void theLeaderCannotBeKicked() {
        assertEquals(List.of(Action.OPEN_PV, Action.TRADE), PartyActions.actionsFor(new Entry("Steve", true, false)));
    }

    @Test
    void youOnlyGetTheProfile() {
        assertEquals(List.of(Action.OPEN_PV), PartyActions.actionsFor(new Entry("Me", false, true)));
        assertEquals(List.of(Action.OPEN_PV), PartyActions.actionsFor(new Entry("Me", true, true)), "auch als Leiter: kein Rauswurf, kein Handel mit sich selbst");
    }

    @Test
    void noEntryNoMenu() {
        assertEquals(List.of(), PartyActions.actionsFor(null));
    }

    @Test
    void theLabelsAreTheWordsOfTheWish() {
        assertEquals("Player Kick", Action.KICK.label());
        assertEquals("Open PV", Action.OPEN_PV.label());
        assertEquals("Trade Request", Action.TRADE.label());
    }

    @Test
    void theCommandsHaveNoSlash() {
        assertEquals("party kick Alex", PartyActions.command(Action.KICK, "Alex"));
        assertEquals("pv Alex", PartyActions.command(Action.OPEN_PV, "Alex"));
        assertEquals("trade Name_123", PartyActions.command(Action.TRADE, "Name_123"));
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
