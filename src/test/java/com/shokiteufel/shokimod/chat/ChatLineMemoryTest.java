package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat Tabs: the memory for rewritten lines - what is remembered, for how long, and that it gets emptied */
class ChatLineMemoryTest {

    @BeforeEach
    @AfterEach
    void clean() {
        ChatLineMemory.clear();
    }

    @Test
    void aRememberedLineIsFoundByItsText() {
        ChatLineMemory.remember("[1] [MVP+] JerryDye ♲: Lowballing", ChatLineKind.PUBLIC);
        assertEquals(ChatLineKind.PUBLIC, ChatLineMemory.recall("[1] [MVP+] JerryDye ♲: Lowballing"));
        assertNull(ChatLineMemory.recall("[1] [MVP+] JerryDye ♲: Lowballing 2"), "a different text is a different line");
    }

    @Test
    void blanksAtTheEndsDoNotMatter() {
        ChatLineMemory.remember("  Party > Bob ♲: hi \n", ChatLineKind.PARTY_CHAT);
        assertEquals(ChatLineKind.PARTY_CHAT, ChatLineMemory.recall("Party > Bob ♲: hi"));
        assertEquals(ChatLineKind.PARTY_CHAT, ChatLineMemory.recall(" Party > Bob ♲: hi  "));
    }

    @Test
    void otherNothingAndBlankAreNotRemembered() {
        ChatLineMemory.remember("Some line", ChatLineKind.OTHER);
        ChatLineMemory.remember("Some line", null);
        ChatLineMemory.remember(null, ChatLineKind.PUBLIC);
        ChatLineMemory.remember("   ", ChatLineKind.PUBLIC);
        assertEquals(0, ChatLineMemory.size());
        assertNull(ChatLineMemory.recall(null));
        assertNull(ChatLineMemory.recall("Some line"));
    }

    @Test
    void theSameLineAgainTakesTheNewKind() {
        ChatLineMemory.remember("Bob ♲: hi", ChatLineKind.PUBLIC);
        ChatLineMemory.remember("Bob ♲: hi", ChatLineKind.COOP_CHAT);
        assertEquals(ChatLineKind.COOP_CHAT, ChatLineMemory.recall("Bob ♲: hi"));
        assertEquals(1, ChatLineMemory.size());
    }

    @Test
    void itHoldsAtMostItsCapacityAndTheOldestLinesFallOut() {
        for (int i = 0; i < ChatLineMemory.CAPACITY + 50; i++) ChatLineMemory.remember("line " + i, ChatLineKind.PUBLIC);
        assertEquals(ChatLineMemory.CAPACITY, ChatLineMemory.size());
        assertNull(ChatLineMemory.recall("line 0"));
        assertNull(ChatLineMemory.recall("line 49"));
        assertEquals(ChatLineKind.PUBLIC, ChatLineMemory.recall("line 50"));
        assertEquals(ChatLineKind.PUBLIC, ChatLineMemory.recall("line " + (ChatLineMemory.CAPACITY + 49)));
    }

    @Test
    void theCapacityIsMoreThanTheLongestHistory() {
        // with the tabs the history holds at most 1000 lines (Chat Tabs > History lines); otherwise an old line would lose its tab
        assertTrue(ChatLineMemory.CAPACITY >= 1000);
    }

    @Test
    void clearForgetsEverything() {
        ChatLineMemory.remember("Bob ♲: hi", ChatLineKind.PUBLIC);
        ChatLineMemory.clear();
        assertEquals(0, ChatLineMemory.size());
        assertNull(ChatLineMemory.recall("Bob ♲: hi"));
    }
}
