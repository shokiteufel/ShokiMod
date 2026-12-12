package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fishing > Frozen Blaze > Hide Tribe Member: the lines of the NPC and, since 2.10.8, "The Agarimoo's fumes are damaging you!" (requested by the user with a picture: "hide this message too, just
 * include it in the Tribe Member Chat Msg Hide item").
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
        assertFalse(FrozenBlaze.isTribeMemberLine("The Agarimoo's fumes are damaging you"), "without the exclamation mark it is a different line");
        assertFalse(FrozenBlaze.isTribeMemberLine("[VIP] Bob: The Agarimoo's fumes are damaging you!"), "a player quoting the sentence in chat");
        assertFalse(FrozenBlaze.isTribeMemberLine("The Fire Imp's fumes are damaging you!"), "only the Agarimoo");
        assertFalse(FrozenBlaze.isTribeMemberLine("Someone: [NPC] Tribe Member: hi"), "only at the start of the line");
        assertFalse(FrozenBlaze.isTribeMemberLine(""));
        assertFalse(FrozenBlaze.isTribeMemberLine(null));
    }

    @Test
    void withoutTheSetNothingIsHidden() {
        // The set is never on in the test: the cheap switch up front keeps the line
        assertFalse(FrozenBlaze.hidesTribeMember("The Agarimoo's fumes are damaging you!"));
    }
}
