package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Since 2.5.12: the "Chat: ..." box is also right when Hypixel's line looks a bit different (period at the end, double or non-breaking whitespace,
 * different upper and lower case), and it follows one's own command "/chat party" even before the confirmation. Reason: "the box shows Chat: All the whole time".
 */
class ChatChannelTrackerRobustTest {

    private static final long T0 = 1_000_000L;

    @Test
    void aFullStopAtTheEndIsForgiven() {
        ChatChannelTracker t = new ChatChannelTracker();
        assertTrue(t.onLine("You are now in the PARTY channel.", T0));
        assertEquals(ChatChannel.PARTY, t.channel());
    }

    @Test
    void doubledAndProtectedSpacesCountAsOne() {
        ChatChannelTracker t = new ChatChannelTracker();
        assertTrue(t.onLine("You are now in the GUILD  channel", T0));
        assertEquals(ChatChannel.GUILD, t.channel());
        assertTrue(t.onLine("  You are now in the OFFICER channel  ", T0));
        assertEquals(ChatChannel.OFFICER, t.channel());
    }

    @Test
    void upperAndLowerCaseDoNotMatter() {
        ChatChannelTracker t = new ChatChannelTracker();
        assertTrue(t.onLine("you ARE now IN the party channel", T0));
        assertEquals(ChatChannel.PARTY, t.channel());
    }

    @Test
    void aPlayerStillCannotFakeIt() {
        ChatChannelTracker t = new ChatChannelTracker();
        assertFalse(t.onLine("[MVP+] Foo: You are now in the PARTY channel.", T0));
        assertFalse(t.onLine("Foo > You are now in the GUILD channel", T0));
        assertNull(t.channel());
    }

    @Test
    void anUnknownChatStaysUnknown() {
        ChatChannelTracker t = new ChatChannelTracker();
        t.onLine("You are now in the PARTY channel", T0);
        assertFalse(t.onLine("You are now in the PARTY channel channel", T0));
        assertEquals(ChatChannel.PARTY, t.channel());
    }

    @Test
    void theChatCommandChoosesTheChatBeforeHypixelAnswers() {
        ChatChannelTracker t = new ChatChannelTracker();
        assertTrue(t.onOwnCommand("chat party"));
        assertEquals(ChatChannel.PARTY, t.channel());
        assertTrue(t.onOwnCommand("chat guild"));
        assertEquals(ChatChannel.GUILD, t.channel());
        assertTrue(t.onOwnCommand("chat officer"));
        assertEquals(ChatChannel.OFFICER, t.channel());
        assertTrue(t.onOwnCommand("chat all"));
        assertEquals(ChatChannel.ALL, t.channel());
    }

    @Test
    void theShortNamesWork() {
        ChatChannelTracker t = new ChatChannelTracker();
        assertTrue(t.onOwnCommand("chat p"));
        assertEquals(ChatChannel.PARTY, t.channel());
        assertTrue(t.onOwnCommand("chat g"));
        assertEquals(ChatChannel.GUILD, t.channel());
        assertTrue(t.onOwnCommand("chat o"));
        assertEquals(ChatChannel.OFFICER, t.channel());
        assertTrue(t.onOwnCommand("chat a"));
        assertEquals(ChatChannel.ALL, t.channel());
    }

    @Test
    void caseSlashAndSpacesAreForgiven() {
        ChatChannelTracker t = new ChatChannelTracker();
        assertTrue(t.onOwnCommand("/CHAT   Party "));
        assertEquals(ChatChannel.PARTY, t.channel());
    }

    @Test
    void otherCommandsAndOddWordsChangeNothing() {
        ChatChannelTracker t = new ChatChannelTracker();
        t.onLine("You are now in the GUILD channel", T0);
        assertFalse(t.onOwnCommand("chat"), "without chat");
        assertFalse(t.onOwnCommand("chat coop"), "Hypixel reports the co-op itself");
        assertFalse(t.onOwnCommand("chat party now"), "too many words");
        assertFalse(t.onOwnCommand("chatx party"));
        assertFalse(t.onOwnCommand("pc hello"), "a single message does not switch anything");
        assertFalse(t.onOwnCommand("msg Foo hi"));
        assertFalse(t.onOwnCommand(""));
        assertFalse(t.onOwnCommand(null));
        assertEquals(ChatChannel.GUILD, t.channel());
    }

    @Test
    void hypixelsAnswerOverridesTheGuess() {
        ChatChannelTracker t = new ChatChannelTracker();
        t.onOwnCommand("chat party");
        assertEquals(ChatChannel.PARTY, t.channel());
        // Without a party the switch does not work: Hypixel sends you back to "All"
        t.onLine("You are not in a party and were moved to the ALL channel.", T0);
        assertEquals(ChatChannel.ALL, t.channel());
        // And the confirmation of the same chat no longer changes anything
        t.onOwnCommand("chat guild");
        t.onLine("You are now in the GUILD channel", T0);
        assertEquals(ChatChannel.GUILD, t.channel());
    }

    @Test
    void aTalkWithOnePlayerEndsWhenTheChatIsChosenAgain() {
        ChatChannelTracker t = new ChatChannelTracker();
        t.onLine("Opened a chat conversation with [MVP+] Foo for the next 5 minutes. Use /chat a to leave", T0);
        assertEquals(ChatChannel.PRIVATE, t.channel());
        assertEquals("Foo", t.privatePlayer());
        assertTrue(t.onOwnCommand("chat a"));
        assertEquals(ChatChannel.ALL, t.channel());
        assertNull(t.privatePlayer(), "the conversation is over");
        assertEquals(0L, t.privateEnd());
    }
}
