package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Party from Hypixel: Hypixels Auskunft ersetzt die Liste der Party, der Chat liest danach weiter mit */
class PartyRosterApiTest {

    @Test
    void theAnswerReplacesTheMembersAndTheLeaderAndMakesThePartyKnown() {
        PartyRoster r = new PartyRoster();
        r.onLine("Zed joined the party.", "Me");
        r.applyApi(List.of("Alex", "Bob"), "Alex");
        assertEquals(List.of("Alex", "Bob"), r.members());
        assertEquals("Alex", r.leader());
        assertTrue(r.isKnown());
        assertTrue(r.inParty());
        assertTrue(r.contains("alex"));
        assertFalse(r.contains("Zed"), "wer nicht mehr in Hypixels Liste steht, ist weg");
    }

    @Test
    void anAnswerWithoutAPartyEndsItAndThatIsKnown() {
        PartyRoster r = new PartyRoster();
        r.onLine("Alex joined the party.", "Me");
        r.applyApiEnd();
        assertTrue(r.members().isEmpty());
        assertNull(r.leader());
        assertTrue(r.isKnown(), "Hypixel hat gesagt: keine Party - dann braucht es kein /party list");
        assertFalse(r.inParty());
    }

    @Test
    void namesThatAreNoNamesAndDoublesAreLeftOut() {
        PartyRoster r = new PartyRoster();
        r.applyApi(java.util.Arrays.asList("Alex", "alex", "not a name", null, "Bob"), null);
        assertEquals(List.of("Alex", "Bob"), r.members());
        assertNull(r.leader());
    }

    @Test
    void theAbsentStayOnlyWhileTheyAreStillInTheList() {
        PartyRoster r = new PartyRoster();
        r.onLine("Alex joined the party.", "Me");
        r.onLine("Bob joined the party.", "Me");
        r.onLine("Alex has disconnected, they have 5 minutes to rejoin before they are removed from the party.", "Me");
        r.onLine("Bob has disconnected, they have 5 minutes to rejoin before they are removed from the party.", "Me");
        assertEquals(2, r.offline().size());
        r.applyApi(List.of("Alex"), null);
        assertEquals(java.util.Set.of("alex"), r.offline(), "Bob ist weg, Alex bleibt abwesend");
    }

    @Test
    void theChatKeepsReadingAfterTheAnswer() {
        PartyRoster r = new PartyRoster();
        r.applyApi(List.of("Alex"), "Alex");
        r.onLine("Bob joined the party.", "Me");
        assertEquals(List.of("Alex", "Bob"), r.members());
        r.onLine("Alex has left the party.", "Me");
        assertEquals(List.of("Bob"), r.members());
    }
}
