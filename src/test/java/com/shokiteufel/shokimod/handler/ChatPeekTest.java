package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat (part 3) > Peek Chat: when the chat is shown open. */
class ChatPeekTest {

    @Test
    void withThe263SwitchOffAChosenKeyShowsNothing() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.chatTab.peekChat = 90;
            ModConfig.INSTANCE.update263.enabled = false;
            assertFalse(ChatPeek.peek(), "off: the key does nothing (and the game is not even asked)");
            assertEquals(90, ModConfig.INSTANCE.chatTab.peekChat, "the chosen key stays saved");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void aKeyBelowThirtyTwoIsNoKey() {
        assertFalse(ChatPeek.isKey(-1));
        assertFalse(ChatPeek.isKey(0));
        assertFalse(ChatPeek.isKey(31));
        assertTrue(ChatPeek.isKey(32));
        assertTrue(ChatPeek.isKey(90));
    }

    @Test
    void theChatShowsWhileTheKeyIsHeld() {
        assertTrue(ChatPeek.peeking(90, true, true, () -> true));
        assertFalse(ChatPeek.peeking(90, true, true, () -> false), "key not held");
    }

    @Test
    void nothingHappensWithoutAKeyAWorldOrAFittingWindow() {
        assertFalse(ChatPeek.peeking(-1, true, true, () -> true), "no key chosen");
        assertFalse(ChatPeek.peeking(90, false, true, () -> true), "no player in the world");
        assertFalse(ChatPeek.peeking(90, true, false, () -> true), "a window you can type in");
    }

    @Test
    void theKeyboardIsAskedOnlyWhenEverythingElseSaysYes() {
        AtomicInteger asked = new AtomicInteger();
        assertFalse(ChatPeek.peeking(-1, true, true, () -> {
            asked.incrementAndGet();
            return true;
        }));
        assertFalse(ChatPeek.peeking(90, false, true, () -> {
            asked.incrementAndGet();
            return true;
        }));
        assertFalse(ChatPeek.peeking(90, true, false, () -> {
            asked.incrementAndGet();
            return true;
        }));
        assertEquals(0, asked.get());
        assertTrue(ChatPeek.peeking(90, true, true, () -> {
            asked.incrementAndGet();
            return true;
        }));
        assertEquals(1, asked.get());
    }
}
