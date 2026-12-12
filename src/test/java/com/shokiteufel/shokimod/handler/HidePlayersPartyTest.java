package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Odin > Hide Players > Only party members (requested by the user, 6.12.: "with Hide Player only hide the players from your own party") */
class HidePlayersPartyTest {

    @Test
    void withoutTheOptionEveryoneMayBeHidden() {
        assertTrue(HidePlayers.inScope(false, false), "as before: also those not in the party");
        assertTrue(HidePlayers.inScope(false, true));
    }

    @Test
    void frozenBlazeHidesEveryoneWithoutTheOptionAsBefore() {
        assertEquals(Boolean.FALSE, HidePlayers.frozenBlazeVerdict(false, false, false), "as before: everyone gone, even without Odin's switch");
        assertEquals(Boolean.FALSE, HidePlayers.frozenBlazeVerdict(false, true, false));
        assertEquals(Boolean.FALSE, HidePlayers.frozenBlazeVerdict(false, false, true), "Odin's rules (distance) do not apply in the set");
    }

    @Test
    void frozenBlazeWithOnlyPartyMembersHidesThePartyOnly() {
        assertEquals(Boolean.FALSE, HidePlayers.frozenBlazeVerdict(true, true, false));
        assertEquals(Boolean.FALSE, HidePlayers.frozenBlazeVerdict(true, true, true), "whoever is in the party is gone - no matter how far");
        assertEquals(Boolean.TRUE, HidePlayers.frozenBlazeVerdict(true, false, false), "whoever is not in the party stays visible");
    }

    @Test
    void frozenBlazeLeavesTheOthersToOdinsHidePlayersIfThatIsOn() {
        assertNull(HidePlayers.frozenBlazeVerdict(true, false, true), "Odin decides by distance, Only in Dungeons and Hide all");
    }

    @Test
    void withTheOptionOnlyThePartyMayBeHidden() {
        assertTrue(HidePlayers.inScope(true, true));
        assertFalse(HidePlayers.inScope(true, false), "whoever is not in the party stays visible");
    }
}
