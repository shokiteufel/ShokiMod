package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Your own fishing hook (28.11.2026, "last hook was not detected"): if {@code player.fishing} does not name it, it is searched for in the world. Here the choice among
 * several - the old, not yet removed hook and the new one.
 */
class OwnHookTest {

    @Test
    void theNewestHookWinsWhenTheOldOneIsNotRemovedYet() {
        // In the log: the old 287924 and the new 288094 at the same time
        assertEquals("neu", OwnHook.newest(List.of("alt:287924", "neu:288094"), s -> Integer.parseInt(s.substring(s.indexOf(':') + 1))).substring(0, 3));
        assertEquals(288094, (int) OwnHook.newest(List.of(287924, 288094), Integer::intValue));
        assertEquals(288094, (int) OwnHook.newest(List.of(288094, 287924), Integer::intValue), "the order of the list does not matter");
    }

    @Test
    void oneHookIsTheHook() {
        assertEquals(286883, (int) OwnHook.newest(List.of(286883), Integer::intValue));
    }

    @Test
    void noHookNoResult() {
        assertNull(OwnHook.newest(List.<Integer>of(), Integer::intValue));
    }
}
