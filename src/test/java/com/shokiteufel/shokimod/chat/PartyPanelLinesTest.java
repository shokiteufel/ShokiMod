package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The lines of the party box (request from the user, 6.12.): who is in the party, the leader first */
class PartyPanelLinesTest {

    private static List<String> names(List<Entry> entries) {
        return entries.stream().map(Entry::name).toList();
    }

    @Test
    void theLeaderComesFirstThenYouThenTheOthers() {
        List<Entry> entries = PartyPanelLines.entries(List.of("Alex", "Steve", "Notch"), "Steve", "Me");
        assertEquals(List.of("Steve", "Me", "Alex", "Notch"), names(entries));
        assertTrue(entries.get(0).leader());
        assertFalse(entries.get(0).self());
        assertTrue(entries.get(1).self());
        assertFalse(entries.get(1).leader());
    }

    @Test
    void youCanBeTheLeader() {
        List<Entry> entries = PartyPanelLines.entries(List.of("Alex", "Steve"), "Me", "Me");
        assertEquals(List.of("Me", "Alex", "Steve"), names(entries));
        assertTrue(entries.get(0).leader());
        assertTrue(entries.get(0).self(), "the leader is you");
    }

    @Test
    void withoutAKnownLeaderNobodyIsMarked() {
        List<Entry> entries = PartyPanelLines.entries(List.of("Alex", "Steve"), null, "Me");
        assertEquals(List.of("Me", "Alex", "Steve"), names(entries));
        for (Entry entry : entries) assertFalse(entry.leader());
    }

    @Test
    void aLeaderWhoIsNotInTheListIsNotInvented() {
        // The leader left, the list no longer knows him: no place for him
        List<Entry> entries = PartyPanelLines.entries(List.of("Alex"), "Gone", "Me");
        assertEquals(List.of("Me", "Alex"), names(entries));
        for (Entry entry : entries) assertFalse(entry.leader());
    }

    @Test
    void thereIsNoPartyWhenNobodyElseIsInIt() {
        assertTrue(PartyPanelLines.entries(List.of(), "Me", "Me").isEmpty(), "alone you are in no party");
        assertTrue(PartyPanelLines.entries(null, null, "Me").isEmpty());
    }

    @Test
    void anUnknownOwnNameStillListsTheOthers() {
        assertEquals(List.of("Steve", "Alex"), names(PartyPanelLines.entries(List.of("Alex", "Steve"), "Steve", null)));
        assertEquals(List.of("Alex"), names(PartyPanelLines.entries(List.of("Alex"), null, "  ")));
    }

    @Test
    void spellingOfCaseDoesNotDuplicateAnyone() {
        List<Entry> entries = PartyPanelLines.entries(List.of("me", "ALEX", "alex", "", "Steve"), "alex", "Me");
        assertEquals(List.of("ALEX", "Me", "Steve"), names(entries));
        assertTrue(entries.get(0).leader());
        assertTrue(entries.get(1).self(), "your own name is recognised regardless of case and appears only once");
    }

    @Test
    void theTitleCountsEveryoneInTheList() {
        assertEquals("Party (3)", PartyPanelLines.title(3));
    }

    @Test
    void theTextIsOnlyTheNameAndTheLeaderIsOrange() {
        assertEquals("§6Steve", PartyPanelLines.text(new Entry("Steve", true, false)));
        assertEquals("§6Me", PartyPanelLines.text(new Entry("Me", true, true)), "also your own leader: orange, nothing after it");
        assertEquals("§fAlex", PartyPanelLines.text(new Entry("Alex", false, false)));
    }

    @Test
    void youHaveNoColourOfYourOwn() {
        assertEquals("§fMe", PartyPanelLines.text(new Entry("Me", false, true)), "all members the same colour");
    }

    @Test
    void nothingStandsBehindTheName() {
        for (Entry entry : List.of(new Entry("Steve", true, false), new Entry("Me", false, true), new Entry("Alex", false, false), new Entry("Bob", false, false, true),
                new Entry("Lead", true, false, true))) {
            String text = PartyPanelLines.text(entry);
            assertEquals(entry.name(), text.substring(2), "nothing comes after the name");
        }
    }

    @Test
    void aRowOfThePanelIsAPlayerExceptTheTitle() {
        List<Entry> entries = PartyPanelLines.entries(List.of("Alex", "Steve"), "Steve", "Me");
        assertNull(PartyPanelLines.nameAtRow(entries, 0), "row 0 is the heading");
        assertEquals("Steve", PartyPanelLines.nameAtRow(entries, 1));
        assertEquals("Me", PartyPanelLines.nameAtRow(entries, 2));
        assertEquals("Alex", PartyPanelLines.nameAtRow(entries, 3));
        assertNull(PartyPanelLines.nameAtRow(entries, 4), "none after the last row");
        assertNull(PartyPanelLines.nameAtRow(entries, -1), "no hit");
        assertNull(PartyPanelLines.nameAtRow(null, 1));
    }

    @Test
    void theSampleHasALeaderYouAndAFriend() {
        List<Entry> sample = PartyPanelLines.sample();
        assertEquals(3, sample.size());
        assertTrue(sample.get(0).leader());
        assertTrue(sample.stream().anyMatch(Entry::self));
    }

    @Test
    void youLeadOnlyWhenTheLeaderSeatIsYours() {
        assertTrue(PartyPanelLines.youLead(PartyPanelLines.entries(List.of("Alex", "Steve"), "Me", "Me")), "the leader is you");
        assertFalse(PartyPanelLines.youLead(PartyPanelLines.entries(List.of("Alex", "Steve"), "Steve", "Me")), "someone else leads");
        assertFalse(PartyPanelLines.youLead(PartyPanelLines.entries(List.of("Alex", "Steve"), null, "Me")), "no leader known: no transfer");
        assertFalse(PartyPanelLines.youLead(PartyPanelLines.entries(List.of("Alex"), "Me", null)), "your own name is not known: claim nothing");
        assertFalse(PartyPanelLines.youLead(PartyPanelLines.sample()), "the example in the HUD editor: someone else leads");
    }

    @Test
    void nothingToLeadWithoutAParty() {
        assertFalse(PartyPanelLines.youLead(List.of()));
        assertFalse(PartyPanelLines.youLead(null));
    }
}
