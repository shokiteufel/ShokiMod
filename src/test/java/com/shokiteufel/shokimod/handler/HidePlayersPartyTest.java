package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Odin > Hide Players > Only party members (Wunsch des Users, 6.12.: "bei Hide Player nur die Spieler aus der eigenen Gruppe ausblenden") */
class HidePlayersPartyTest {

    @Test
    void withoutTheOptionEveryoneMayBeHidden() {
        assertTrue(HidePlayers.inScope(false, false), "wie bisher: auch wer nicht in der Party ist");
        assertTrue(HidePlayers.inScope(false, true));
    }

    @Test
    void withTheOptionOnlyThePartyMayBeHidden() {
        assertTrue(HidePlayers.inScope(true, true));
        assertFalse(HidePlayers.inScope(true, false), "wer nicht in der Party ist, bleibt sichtbar");
    }
}
