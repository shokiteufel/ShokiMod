package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Was die Party-Liste von Skysofts Party Display uebernommen hat (6.12.): "ist die Party bekannt?", wer die Verbindung verloren hat ("has disconnected, they have 5 minutes to rejoin" und "has
 * rejoined"), und die weiteren Zeilen, an denen eine Party endet.
 */
class PartyRosterSkysoftTest {

    private static final String SELF = "Me";

    private static PartyRoster with(String... lines) {
        PartyRoster r = new PartyRoster();
        for (String line : lines) r.onLine(line, SELF);
        return r;
    }

    // ---- bekannt oder unbekannt

    @Test
    void aFreshListKnowsNothing() {
        assertFalse(new PartyRoster().isKnown(), "nichts gesehen: leer heisst nicht \"keine Party\"");
    }

    @Test
    void aListOfHypixelMakesThePartyKnown() {
        PartyRoster r = with("Party Members (2)", "Party Leader: [MVP+] Throwpo ●", "Party Members: [VIP] Second ●");
        assertTrue(r.isKnown());
        assertEquals(List.of("Throwpo", "Second"), r.members());
    }

    @Test
    void notBeingInAPartyIsKnownToo() {
        for (String line : List.of("You are not currently in a party.", "You are not in a party.", "You are not in a party right now.")) {
            PartyRoster r = with(line);
            assertTrue(r.isKnown(), line);
            assertFalse(r.inParty(), line);
        }
    }

    @Test
    void joiningAPartyMakesItKnown() {
        assertTrue(with("You have joined [MVP+] Throwpo's party!").isKnown());
        assertTrue(with("You'll be partying with: [VIP] Second").isKnown());
    }

    @Test
    void anotherOneJoiningTellsNothingAboutTheRest() {
        // Wer in eine unbekannte Party kommt, kennt die anderen damit nicht
        assertFalse(with("[VIP] Second joined the party.").isKnown());
    }

    @Test
    void theEndOfAPartyIsKnown() {
        PartyRoster r = with("[VIP] Second joined the party.", "You left the party.");
        assertTrue(r.isKnown());
        assertFalse(r.inParty());
    }

    @Test
    void clearForgetsEverythingIncludingThatItKnew() {
        PartyRoster r = with("Party Members (2)", "Party Leader: [MVP+] Throwpo ●");
        r.clear();
        assertFalse(r.isKnown());
        assertFalse(r.inParty());
    }

    // ---- wer die Verbindung verloren hat

    @Test
    void aMemberWhoLostTheConnectionStaysListedAsOffline() {
        PartyRoster r = with("[VIP] Second joined the party.", "Second has disconnected, they have 5 minutes to rejoin before they are removed from the party.");
        assertEquals(List.of("Second"), r.members());
        assertEquals(Set.of("second"), r.offline());
    }

    @Test
    void theLeaderCanLoseTheConnectionToo() {
        PartyRoster r = with("You have joined [MVP+] Throwpo's party!",
                "The party leader, [MVP+] Throwpo has disconnected, they have 5 minutes to rejoin before the party is disbanded.");
        assertEquals(Set.of("throwpo"), r.offline());
    }

    @Test
    void rejoiningTakesTheMarkAway() {
        PartyRoster r = with("[VIP] Second joined the party.", "Second has disconnected, they have 5 minutes to rejoin before they are removed from the party.",
                "[VIP] Second has rejoined.");
        assertEquals(Set.of(), r.offline());
        assertEquals(List.of("Second"), r.members());
    }

    @Test
    void someoneWhoIsRemovedForTheConnectionIsGoneFromBothLists() {
        PartyRoster r = with("[VIP] Second joined the party.", "Second has disconnected, they have 5 minutes to rejoin before they are removed from the party.",
                "Second was removed from your party because they disconnected.");
        assertFalse(r.contains("Second"));
        assertEquals(Set.of(), r.offline());
    }

    @Test
    void leavingTakesTheMarkAwayToo() {
        PartyRoster r = with("[VIP] Second joined the party.", "Second has disconnected, they have 5 minutes to rejoin before they are removed from the party.",
                "Second has left the party.");
        assertEquals(Set.of(), r.offline());
        assertFalse(r.contains("Second"));
    }

    @Test
    void youLosingTheConnectionIsNotMarked() {
        PartyRoster r = with("[VIP] Second joined the party.", "Me has disconnected, they have 5 minutes to rejoin before they are removed from the party.");
        assertEquals(Set.of(), r.offline());
        assertEquals(List.of("Second"), r.members(), "man selbst steht nie in der Liste");
    }

    @Test
    void theEndOfThePartyForgetsWhoWasOffline() {
        PartyRoster r = with("[VIP] Second joined the party.", "Second has disconnected, they have 5 minutes to rejoin before they are removed from the party.",
                "You left the party.");
        assertEquals(Set.of(), r.offline());
    }

    @Test
    void theNewLinesAreNoticedByTheCheapPreCheck() {
        assertTrue(PartyRoster.mightConcern("[VIP] Second has rejoined."));
        assertTrue(PartyRoster.mightConcern("Second has disconnected, they have 5 minutes to rejoin before they are removed from the party."));
        assertFalse(PartyRoster.mightConcern("Some ordinary line"));
    }

    // ---- weitere Zeilen, an denen eine Party endet (Skysoft: "You have been removed", "The party was disbanded ...")

    @Test
    void beingRemovedEndsTheParty() {
        PartyRoster r = with("[VIP] Second joined the party.", "You have been removed from the party.");
        assertFalse(r.inParty());
        assertTrue(r.isKnown());
        PartyRoster kicked = with("[VIP] Second joined the party.", "You have been kicked from the party by [MVP+] Throwpo ");
        assertFalse(kicked.inParty());
    }

    @Test
    void everyDisbandingEndsTheParty() {
        PartyRoster r = with("[VIP] Second joined the party.", "The party was disbanded because you were the only one in it.");
        assertFalse(r.inParty());
        assertTrue(r.isKnown());
    }

    // ---- die Antwort auf /party list erkennen

    @Test
    void theLinesOfTheListAnswerAreRecognised() {
        assertTrue(PartyRoster.isPartyListLine("Party Members (3)"));
        assertTrue(PartyRoster.isPartyListLine("Party Leader: [MVP+] Throwpo ●"));
        assertTrue(PartyRoster.isPartyListLine("Party Moderators: [VIP] Second ●"));
        assertTrue(PartyRoster.isPartyListLine("Party Members: [VIP] Third ● [VIP] Fourth ●"));
        assertFalse(PartyRoster.isPartyListLine("Party > [MVP+] Throwpo: Party Members: not a list"));
        assertFalse(PartyRoster.isPartyListLine("You are not currently in a party."));
        assertFalse(PartyRoster.isPartyListLine(null));
    }

    @Test
    void theNotInAPartyAnswersAreRecognised() {
        assertTrue(PartyRoster.isNotInPartyLine("You are not currently in a party."));
        assertTrue(PartyRoster.isNotInPartyLine("  You are not in a party right now.  "));
        assertFalse(PartyRoster.isNotInPartyLine("You left the party."));
        assertFalse(PartyRoster.isNotInPartyLine(null));
    }
}
