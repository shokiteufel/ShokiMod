package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The names for the party's UUIDs: what is remembered, and when it may be asked again - without Minecraft and without a network */
class PartyNamesTest {

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-0000000000aa");

    @AfterEach
    void tearDown() {
        PartyNames.clear();
    }

    @Test
    void aUuidIsAskedTheFirstTimeAndAgainAfterAMinute() {
        assertTrue(PartyNames.shouldAsk(null, 1_000L), "never asked yet");
        assertFalse(PartyNames.shouldAsk(1_000L, 1_000L + PartyNames.RETRY_MILLIS - 1), "only just asked");
        assertTrue(PartyNames.shouldAsk(1_000L, 1_000L + PartyNames.RETRY_MILLIS), "one minute ago");
        assertEquals(60_000L, PartyNames.RETRY_MILLIS);
    }

    @Test
    void aRememberedNameIsFoundAgain() {
        assertNull(PartyNames.remembered(ID));
        PartyNames.remember(ID, "Alex");
        assertEquals("Alex", PartyNames.remembered(ID));
    }

    @Test
    void aResultThatIsNoNameIsNotRemembered() {
        PartyNames.remember(ID, "");
        PartyNames.remember(ID, null);
        PartyNames.remember(ID, "has a space");
        PartyNames.remember(ID, "waytoolongforaminecraftname");
        assertNull(PartyNames.remembered(ID));
    }

    @Test
    void noUuidMeansNoNameAndNoError() {
        PartyNames.remember(null, "Alex");
        assertNull(PartyNames.remembered(null));
        assertNull(PartyNames.nameOf(null, null, 0L));
    }

    @Test
    void withoutAGameTheNameIsUnknownAndAskingDoesNotFail() {
        // no Minecraft in the test: neither tab list nor profile lookup - null, and the request is only remembered
        assertNull(PartyNames.nameOf(null, ID, 1_000L));
        assertNull(PartyNames.nameOf(null, ID, 2_000L));
    }
}
