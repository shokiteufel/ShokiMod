package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Wer die Verbindung verloren hat, steht im Party-Kasten grau mit rotem "(offline)" (wie bei Skysofts Party Display) */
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
    void theTextOfAnOfflineMemberIsGrayWithARedMark() {
        assertEquals("§7Alex §c(offline)", PartyPanelLines.text(new Entry("Alex", false, false, true)));
        assertEquals("§7Steve §7(Leader) §c(offline)", PartyPanelLines.text(new Entry("Steve", true, false, true)));
    }

    @Test
    void theOldThreeArgumentEntryIsOnline() {
        assertFalse(new Entry("Alex", false, false).offline());
        assertEquals("§fAlex", PartyPanelLines.text(new Entry("Alex", false, false)));
    }
}
