package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Misc > Transfer cooldown (nach SkyHanni, Wunsch des Users, 7.12.: "einen Warp fix"): /is, /warp Ziel, /hub und /warpforge gleich nach einem Serverwechsel warten drei Sekunden und gehen dann
 * hinaus. Alles rein, mit der Zeit als Zahl - ohne Spiel.
 */
class TransferCooldownTest {

    @BeforeEach
    void setUp() {
        TransferCooldown.resetForTests();
    }

    @AfterEach
    void tearDown() {
        TransferCooldown.resetForTests();
    }

    @Test
    void theFourCommandsBecomeTheirWarpForm() {
        assertEquals("is", TransferCooldown.actionFor("is"));
        assertEquals("warp hub", TransferCooldown.actionFor("hub"));
        assertEquals("warp forge", TransferCooldown.actionFor("warpforge"));
        assertEquals("warp garden", TransferCooldown.actionFor("warp garden"));
    }

    @Test
    void caseAndSlashAndBlanksDoNotMatter() {
        assertEquals("is", TransferCooldown.actionFor("/IS"));
        assertEquals("warp hub", TransferCooldown.actionFor(" /Hub "));
        assertEquals("warp Garden", TransferCooldown.actionFor("WARP  Garden"), "das Ziel bleibt, wie getippt");
    }

    @Test
    void isTakesNoArgumentsAlong() {
        assertEquals("is", TransferCooldown.actionFor("is something else"));
    }

    @Test
    void aPlainWarpOnlyOpensTheMenuAndIsNotHeld() {
        assertNull(TransferCooldown.actionFor("warp"));
        assertNull(TransferCooldown.actionFor("warp   "));
    }

    @Test
    void otherCommandsAreNeverTheirs() {
        assertNull(TransferCooldown.actionFor("pc hello"));
        assertNull(TransferCooldown.actionFor("party warp"));
        assertNull(TransferCooldown.actionFor("hubby"));
        assertNull(TransferCooldown.actionFor("island"));
        assertNull(TransferCooldown.actionFor("warps"));
        assertNull(TransferCooldown.actionFor(""));
        assertNull(TransferCooldown.actionFor(null));
    }

    @Test
    void aCommandRightAfterTheJoinWaitsForTheRestOfTheThreeSeconds() {
        TransferCooldown.worldJoined(10_000);
        TransferCooldown.Hold hold = TransferCooldown.hold("hub", 11_000, true);
        assertEquals("warp hub", hold.command());
        assertEquals(2, hold.seconds(), "zwei Sekunden bleiben");
        assertEquals("warp hub", TransferCooldown.pendingForTests());
    }

    @Test
    void theLastOfSeveralCommandsWins() {
        TransferCooldown.worldJoined(10_000);
        TransferCooldown.hold("hub", 10_500, true);
        TransferCooldown.hold("is", 10_900, true);
        assertEquals("is", TransferCooldown.pendingForTests());
    }

    @Test
    void notInSkyBlockNothingIsHeld() {
        TransferCooldown.worldJoined(10_000);
        assertNull(TransferCooldown.hold("hub", 10_500, false));
        assertNull(TransferCooldown.pendingForTests());
    }

    @Test
    void afterTheCooldownCommandsGoOutAsUsual() {
        TransferCooldown.worldJoined(10_000);
        assertNull(TransferCooldown.hold("hub", 10_000 + TransferCooldown.COOLDOWN_MILLIS, true), "genau nach drei Sekunden ist es vorbei");
        assertNull(TransferCooldown.hold("hub", 99_000, true));
        assertNull(TransferCooldown.pendingForTests());
    }

    @Test
    void withoutAKnownJoinNothingIsHeld() {
        assertNull(TransferCooldown.hold("hub", 500, true), "noch nie eine Welt betreten: keine Sperrzeit");
    }

    @Test
    void aCommandThatIsNotOneOfTheFourPassesAndKeepsTheWaitingOne() {
        TransferCooldown.worldJoined(10_000);
        TransferCooldown.hold("is", 10_100, true);
        assertNull(TransferCooldown.hold("pc hello", 10_200, true));
        assertEquals("is", TransferCooldown.pendingForTests());
    }

    @Test
    void theRemainingSecondsAreRoundedUpAndNeverBelowOne() {
        TransferCooldown.worldJoined(10_000);
        assertEquals(3, TransferCooldown.hold("is", 10_000, true).seconds());
        assertEquals(3, TransferCooldown.hold("is", 10_001, true).seconds(), "2,999 s bleiben: aufgerundet drei");
        assertEquals(1, TransferCooldown.hold("is", 12_900, true).seconds());
        assertEquals(1, TransferCooldown.hold("is", 12_999, true).seconds());
    }

    @Test
    void theWaitingCommandGoesOutExactlyWhenTheCooldownIsOver() {
        TransferCooldown.worldJoined(10_000);
        TransferCooldown.hold("hub", 10_500, true);
        assertNull(TransferCooldown.due(12_999));
        assertEquals("warp hub", TransferCooldown.due(13_000));
        assertNull(TransferCooldown.pendingForTests());
        assertNull(TransferCooldown.due(14_000), "nur einmal");
    }

    @Test
    void aNewWorldDropsTheWaitingCommand() {
        TransferCooldown.worldJoined(10_000);
        TransferCooldown.hold("hub", 10_500, true);
        TransferCooldown.worldJoined(11_000);
        assertNull(TransferCooldown.pendingForTests(), "er gehoerte zur alten Welt");
        assertNull(TransferCooldown.due(20_000));
    }

    @Test
    void nothingIsDueWithoutAWaitingCommand() {
        TransferCooldown.worldJoined(10_000);
        assertNull(TransferCooldown.due(20_000));
    }

    @Test
    void theNotesNameTheCommand() {
        assertEquals("Transfer cooldown: /warp hub follows in 2 seconds.", TransferCooldown.holdNote("warp hub", 2));
        assertEquals("Transfer cooldown: /is follows in 1 second.", TransferCooldown.holdNote("is", 1));
        assertEquals("Transfer cooldown is over. Sending /warp hub.", TransferCooldown.sentNote("warp hub"));
    }
}
