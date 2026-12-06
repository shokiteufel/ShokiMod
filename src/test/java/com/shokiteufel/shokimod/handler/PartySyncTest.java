package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Wann fragt die Mod die Party selbst ab (Guild / Party > Party > Read party on join): nur wenn sie sie nicht kennt, einmal, in SkyBlock und nach ein paar Sekunden */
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
        assertFalse(PartySync.shouldAsk(true, false, true, 10_000), "ein Chatzeile hat es schon gesagt");
    }

    @Test
    void itAsksOnlyOncePerConnection() {
        assertFalse(PartySync.shouldAsk(false, true, true, 10_000));
    }

    @Test
    void itDoesNotAskOutsideOfSkyBlock() {
        assertFalse(PartySync.shouldAsk(false, false, false, 10_000), "ausserhalb von SkyBlock kein Befehl");
    }

    @Test
    void theAnswerOfAnotherCommandIsNotHiddenWithoutAWindow() {
        assertFalse(PartySync.hides("Party Members (2)"));
        assertFalse(PartySync.hides(null));
    }
}
