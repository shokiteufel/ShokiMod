package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** When the mod queries the party itself (Guild / Party > Party > Read party on join): only if it does not know it, once, in SkyBlock and after a few seconds */
class PartySyncTest {

    @Test
    void itAsksWhenThePartyIsUnknownAndSkyBlockHasStoodLongEnough() {
        assertTrue(PartySync.shouldAsk(false, false, true, PartySync.SETTLE_TICKS));
    }

    @Test
    void itWaitsUntilSkyBlockHasSettled() {
        assertFalse(PartySync.shouldAsk(false, false, true, PartySync.SETTLE_TICKS - 1));
        assertFalse(PartySync.shouldAsk(false, false, true, 0));
    }

    @Test
    void itDoesNotAskWhenThePartyIsKnownAlready() {
        assertFalse(PartySync.shouldAsk(true, false, true, 10_000), "a chat line has already said it");
    }

    @Test
    void itAsksOnlyOncePerConnection() {
        assertFalse(PartySync.shouldAsk(false, true, true, 10_000));
    }

    @Test
    void itDoesNotAskOutsideOfSkyBlock() {
        assertFalse(PartySync.shouldAsk(false, false, false, 10_000), "no command outside SkyBlock");
    }

    @Test
    void theAnswerOfAnotherCommandIsNotHiddenWithoutAWindow() {
        assertFalse(PartySync.hides("Party Members (2)"));
        assertFalse(PartySync.hides(null));
    }
}
