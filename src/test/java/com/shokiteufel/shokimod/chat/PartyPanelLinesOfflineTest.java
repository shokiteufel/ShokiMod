package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Wer die Verbindung verloren hat, steht im Party-Kasten in Rot (Wunsch des Users, 7.12.: "offline Rot", ohne Zusatz hinter dem Namen) */
class PartyPanelLinesOfflineTest {

    @Test
    void anOfflineMemberIsMarked() {
        List<Entry> entries = PartyPanelLines.entries(List.of("Alex", "Steve"), "Steve", "Me", Set.of("alex"));
        assertEquals(List.of("Steve", "Me", "Alex"), entries.stream().map(Entry::name).toList());
        assertFalse(entries.get(0).offline());
        assertFalse(entries.get(1).offline());
        assertTrue(entries.get(2).offline());
    }

    @Test
    void theSpellingOfTheNameDoesNotMatterForTheMark() {
        List<Entry> entries = PartyPanelLines.entries(List.of("AlEx"), null, "Me", Set.of("alex"));
        assertTrue(entries.get(1).offline());
    }

    @Test
    void youAreNeverOffline() {
        List<Entry> entries = PartyPanelLines.entries(List.of("Alex"), null, "Me", Set.of("me"));
        assertFalse(entries.get(0).offline());
    }

    @Test
    void withoutTheSetNobodyIsMarked() {
        for (Entry entry : PartyPanelLines.entries(List.of("Alex"), "Alex", "Me")) assertFalse(entry.offline());
        for (Entry entry : PartyPanelLines.entries(List.of("Alex"), "Alex", "Me", null)) assertFalse(entry.offline());
    }

    @Test
    void theTextOfAnOfflineMemberIsRed() {
        assertEquals("§cAlex", PartyPanelLines.text(new Entry("Alex", false, false, true)));
    }

    @Test
    void anOfflineLeaderIsRedNotOrange() {
        assertEquals("§cSteve", PartyPanelLines.text(new Entry("Steve", true, false, true)), "die Abwesenheit ist die Meldung, die man sehen muss");
    }

    @Test
    void theSampleShowsAllThreeColours() {
        List<Entry> sample = PartyPanelLines.sample();
        assertEquals(3, sample.size());
        assertTrue(sample.get(0).leader());
        assertTrue(sample.stream().anyMatch(Entry::offline), "im HUD-Editor ist auch Rot zu sehen");
        assertTrue(sample.stream().anyMatch(Entry::self));
    }

    @Test
    void theOldThreeArgumentEntryIsOnline() {
        assertFalse(new Entry("Alex", false, false).offline());
        assertEquals("§fAlex", PartyPanelLines.text(new Entry("Alex", false, false)));
    }
}
