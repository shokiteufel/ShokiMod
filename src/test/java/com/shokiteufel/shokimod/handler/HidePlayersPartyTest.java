package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Odin > Hide Players > Only party members (Wunsch des Users, 6.12.: "bei Hide Player nur die Spieler aus der eigenen Gruppe ausblenden") */
class HidePlayersPartyTest {

    @Test
    void withoutTheOptionEveryoneMayBeHidden() {
        assertTrue(HidePlayers.inScope(false, false), "wie bisher: auch wer nicht in der Party ist");
        assertTrue(HidePlayers.inScope(false, true));
    }

    @Test
    void frozenBlazeHidesEveryoneWithoutTheOptionAsBefore() {
        assertEquals(Boolean.FALSE, HidePlayers.frozenBlazeVerdict(false, false, false), "wie bisher: jeder weg, auch ohne Odins Schalter");
        assertEquals(Boolean.FALSE, HidePlayers.frozenBlazeVerdict(false, true, false));
        assertEquals(Boolean.FALSE, HidePlayers.frozenBlazeVerdict(false, false, true), "Odins Regeln (Entfernung) gelten im Set nicht");
    }

    @Test
    void frozenBlazeWithOnlyPartyMembersHidesThePartyOnly() {
        assertEquals(Boolean.FALSE, HidePlayers.frozenBlazeVerdict(true, true, false));
        assertEquals(Boolean.FALSE, HidePlayers.frozenBlazeVerdict(true, true, true), "wer in der Party ist, ist weg - ganz gleich wie weit");
        assertEquals(Boolean.TRUE, HidePlayers.frozenBlazeVerdict(true, false, false), "wer nicht in der Party ist, bleibt sichtbar");
    }

    @Test
    void frozenBlazeLeavesTheOthersToOdinsHidePlayersIfThatIsOn() {
        assertNull(HidePlayers.frozenBlazeVerdict(true, false, true), "Odin entscheidet nach Entfernung, Only in Dungeons und Hide all");
    }

    @Test
    void withTheOptionOnlyThePartyMayBeHidden() {
        assertTrue(HidePlayers.inScope(true, true));
        assertFalse(HidePlayers.inScope(true, false), "wer nicht in der Party ist, bleibt sichtbar");
    }
}
