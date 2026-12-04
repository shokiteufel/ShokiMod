package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fishing > Frozen Blaze > Hide Tribe Member: die Zeilen des NPC und, seit 2.10.8, "The Agarimoo's fumes are damaging you!" (Wunsch des Users mit Bild: "die Nachricht auch mit hiden, einfach bei
 * dem Punkt von Tribe Member Chat Msg Hide mit rein").
 */
class FrozenBlazeTribeMemberTest {

    @Test
    void theLinesOfTheNpcAreStillHidden() {
        assertTrue(FrozenBlaze.isTribeMemberLine("[NPC] Tribe Member: Welcome, traveller."));
        assertTrue(FrozenBlaze.isTribeMemberLine("  [npc] tribe member: lower case works too"));
    }

    @Test
    void theAgarimooLineOfTheScreenshotIsHidden() {
        assertTrue(FrozenBlaze.isTribeMemberLine("The Agarimoo's fumes are damaging you!"));
        assertTrue(FrozenBlaze.isTribeMemberLine("  The Agarimoo's fumes are damaging you!  "));
    }

    @Test
    void aCounterOfAChatModAndAnotherApostropheDoNotMatter() {
        assertTrue(FrozenBlaze.isTribeMemberLine("The Agarimoo's fumes are damaging you! (134)"));
        assertTrue(FrozenBlaze.isTribeMemberLine("The Agarimoo\u2019s fumes are damaging you!"));
    }

    @Test
    void otherLinesStay() {
        assertFalse(FrozenBlaze.isTribeMemberLine("You caught an Agarimoo! (8)"));
        assertFalse(FrozenBlaze.isTribeMemberLine("The Agarimoo's fumes are damaging you"), "ohne das Ausrufezeichen ist es eine andere Zeile");
        assertFalse(FrozenBlaze.isTribeMemberLine("[VIP] Bob: The Agarimoo's fumes are damaging you!"), "ein Spieler, der den Satz im Chat anfuehrt");
        assertFalse(FrozenBlaze.isTribeMemberLine("The Fire Imp's fumes are damaging you!"), "nur der Agarimoo");
        assertFalse(FrozenBlaze.isTribeMemberLine("Someone: [NPC] Tribe Member: hi"), "nur am Zeilenanfang");
        assertFalse(FrozenBlaze.isTribeMemberLine(""));
        assertFalse(FrozenBlaze.isTribeMemberLine(null));
    }

    @Test
    void withoutTheSetNothingIsHidden() {
        // Das Set ist im Test nie an: der billige Schalter vorweg haelt die Zeile
        assertFalse(FrozenBlaze.hidesTribeMember("The Agarimoo's fumes are damaging you!"));
    }
}
