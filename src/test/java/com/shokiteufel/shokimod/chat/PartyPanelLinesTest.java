package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Die Zeilen des Party-Kastens (Wunsch des Users, 6.12.): wer in der Party ist, der Leiter zuerst */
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
        assertTrue(entries.get(0).self(), "der Leiter bist du");
    }

    @Test
    void withoutAKnownLeaderNobodyIsMarked() {
        List<Entry> entries = PartyPanelLines.entries(List.of("Alex", "Steve"), null, "Me");
        assertEquals(List.of("Me", "Alex", "Steve"), names(entries));
        for (Entry entry : entries) assertFalse(entry.leader());
    }

    @Test
    void aLeaderWhoIsNotInTheListIsNotInvented() {
        // Der Leiter ging, die Liste kennt ihn nicht mehr: kein Platz fuer ihn
        List<Entry> entries = PartyPanelLines.entries(List.of("Alex"), "Gone", "Me");
        assertEquals(List.of("Me", "Alex"), names(entries));
        for (Entry entry : entries) assertFalse(entry.leader());
    }

    @Test
    void thereIsNoPartyWhenNobodyElseIsInIt() {
        assertTrue(PartyPanelLines.entries(List.of(), "Me", "Me").isEmpty(), "allein ist man in keiner Party");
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
        assertTrue(entries.get(1).self(), "der eigene Name wird ohne Beachtung der Schreibweise erkannt und steht nur einmal da");
    }

    @Test
    void theTitleCountsEveryoneInTheList() {
        assertEquals("Party (3)", PartyPanelLines.title(3));
    }

    @Test
    void theTextIsOnlyTheNameAndTheLeaderIsOrange() {
        assertEquals("§6Steve", PartyPanelLines.text(new Entry("Steve", true, false)));
        assertEquals("§6Me", PartyPanelLines.text(new Entry("Me", true, true)), "auch der eigene Leiter: Orange, nichts dahinter");
        assertEquals("§fAlex", PartyPanelLines.text(new Entry("Alex", false, false)));
    }

    @Test
    void youHaveNoColourOfYourOwn() {
        assertEquals("§fMe", PartyPanelLines.text(new Entry("Me", false, true)), "alle Member gleiche Farbe");
    }

    @Test
    void nothingStandsBehindTheName() {
        for (Entry entry : List.of(new Entry("Steve", true, false), new Entry("Me", false, true), new Entry("Alex", false, false), new Entry("Bob", false, false, true),
                new Entry("Lead", true, false, true))) {
            String text = PartyPanelLines.text(entry);
            assertEquals(entry.name(), text.substring(2), "hinter dem Namen steht nichts");
        }
    }

    @Test
    void aRowOfThePanelIsAPlayerExceptTheTitle() {
        List<Entry> entries = PartyPanelLines.entries(List.of("Alex", "Steve"), "Steve", "Me");
        assertNull(PartyPanelLines.nameAtRow(entries, 0), "Zeile 0 ist die Ueberschrift");
        assertEquals("Steve", PartyPanelLines.nameAtRow(entries, 1));
        assertEquals("Me", PartyPanelLines.nameAtRow(entries, 2));
        assertEquals("Alex", PartyPanelLines.nameAtRow(entries, 3));
        assertNull(PartyPanelLines.nameAtRow(entries, 4), "hinter der letzten Zeile keiner");
        assertNull(PartyPanelLines.nameAtRow(entries, -1), "kein Treffer");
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
        assertTrue(PartyPanelLines.youLead(PartyPanelLines.entries(List.of("Alex", "Steve"), "Me", "Me")), "der Leiter bist du");
        assertFalse(PartyPanelLines.youLead(PartyPanelLines.entries(List.of("Alex", "Steve"), "Steve", "Me")), "ein anderer fuehrt");
        assertFalse(PartyPanelLines.youLead(PartyPanelLines.entries(List.of("Alex", "Steve"), null, "Me")), "kein Leiter bekannt: kein Transfer");
        assertFalse(PartyPanelLines.youLead(PartyPanelLines.entries(List.of("Alex"), "Me", null)), "der eigene Name ist nicht bekannt: nichts behaupten");
        assertFalse(PartyPanelLines.youLead(PartyPanelLines.sample()), "das Beispiel im HUD-Editor: ein anderer fuehrt");
    }

    @Test
    void nothingToLeadWithoutAParty() {
        assertFalse(PartyPanelLines.youLead(List.of()));
        assertFalse(PartyPanelLines.youLead(null));
    }
}
