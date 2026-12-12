package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.DojoState.Challenge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dojo (requested by the user, 6.12.): how the mod notices that you are standing in Master Tao's arena and which test is running. The lines are those of Skyblocker
 * (DojoManager); everything comes from chat.
 */
class DojoStateTest {

    private static final String START = "[NPC] Master Tao: Ahhh, here we go! Let's get you into the Arena.";

    @BeforeEach
    void leer() {
        DojoState.reset();
    }

    @Test
    void masterTaosLineOpensTheArena() {
        assertFalse(DojoState.inArena());
        DojoState.onChatMessage(START);
        assertTrue(DojoState.inArena());
        assertEquals(Challenge.NONE, DojoState.challenge(), "the test has not been named yet");
    }

    @Test
    void theStartLineMayCarryTrailingSpacesButNotOtherWords() {
        assertTrue(DojoState.isStart(START + "  "));
        assertFalse(DojoState.isStart("[NPC] Master Tao: Ahhh, here we go!"));
        assertFalse(DojoState.isStart(null));
    }

    @Test
    void theTestIsNamedByTheLineAfterTheStart() {
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("                    Test of Discipline OBJECTIVES");
        assertEquals(Challenge.DISCIPLINE, DojoState.challenge());
        assertTrue(DojoState.inArena());
    }

    @Test
    void allSevenTestsAreKnown() {
        String[] names = {"Force", "Stamina", "Mastery", "Discipline", "Swiftness", "Control", "Tenacity"};
        Challenge[] expected = {Challenge.FORCE, Challenge.STAMINA, Challenge.MASTERY, Challenge.DISCIPLINE, Challenge.SWIFTNESS, Challenge.CONTROL, Challenge.TENACITY};
        for (int i = 0; i < names.length; i++) {
            assertEquals(expected[i], DojoState.challengeIn("  Test of " + names[i] + " OBJECTIVES"), names[i]);
        }
    }

    @Test
    void anUnknownTestWordIsNoneAndAnotherLineIsNoTestLine() {
        assertEquals(Challenge.NONE, DojoState.challengeIn("  Test of Patience OBJECTIVES"));
        assertNull(DojoState.challengeIn("Test of Force"), "without OBJECTIVES");
        assertNull(DojoState.challengeIn("You passed the Test of Force OBJECTIVES"), "not the line itself");
        assertNull(DojoState.challengeIn(null));
    }

    @Test
    void aTestLineBeforeTheArenaIsIgnored() {
        DojoState.onChatMessage("  Test of Force OBJECTIVES");
        assertEquals(Challenge.NONE, DojoState.challenge());
        assertFalse(DojoState.inArena());
    }

    @Test
    void theNamedTestStaysUntilItEnds() {
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Force OBJECTIVES");
        DojoState.onChatMessage("  Test of Mastery OBJECTIVES");
        assertEquals(Challenge.FORCE, DojoState.challenge(), "a second line in the middle of the test changes nothing");
    }

    @Test
    void anUnknownTestWordDoesNotBlockTheNextLine() {
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Patience OBJECTIVES");
        assertEquals(Challenge.NONE, DojoState.challenge());
        DojoState.onChatMessage("  Test of Swiftness OBJECTIVES");
        assertEquals(Challenge.SWIFTNESS, DojoState.challenge());
    }

    @Test
    void completedOrFailedEndsEverything() {
        for (String end : new String[]{"      CHALLENGE COMPLETED", "  CHALLENGE FAILED  "}) {
            DojoState.onChatMessage(START);
            DojoState.onChatMessage("  Test of Discipline OBJECTIVES");
            assertTrue(DojoState.isFinished(end), end);
            DojoState.onChatMessage(end);
            assertFalse(DojoState.inArena(), end);
            assertEquals(Challenge.NONE, DojoState.challenge(), end);
        }
    }

    @Test
    void otherLinesChangeNothing() {
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Discipline OBJECTIVES");
        DojoState.onChatMessage("You hit the wrong zombie!");
        DojoState.onChatMessage(null);
        assertEquals(Challenge.DISCIPLINE, DojoState.challenge());
        assertTrue(DojoState.inArena());
        assertFalse(DojoState.isFinished("CHALLENGE COMPLETED but not alone"));
    }

    @Test
    void aNewStartLineBeginsAFreshTest() {
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Force OBJECTIVES");
        DojoState.onChatMessage(START);
        assertEquals(Challenge.NONE, DojoState.challenge());
        DojoState.onChatMessage("  Test of Control OBJECTIVES");
        assertEquals(Challenge.CONTROL, DojoState.challenge());
    }

    @Test
    void theGenerationChangesWithEveryBeginAndEndOfArenaAndTest() {
        int g0 = DojoState.generation();
        DojoState.onChatMessage(START);
        int g1 = DojoState.generation();
        assertTrue(g1 != g0, "the arena begins");
        DojoState.onChatMessage("  Test of Force OBJECTIVES");
        int g2 = DojoState.generation();
        assertTrue(g2 != g1, "the test is named");
        DojoState.onChatMessage("  CHALLENGE COMPLETED");
        assertTrue(DojoState.generation() != g2, "the test ends");
    }

    @Test
    void anIdleResetDoesNotChangeTheGeneration() {
        // Without helpers, reset runs on every chat line: that must not drive the number up
        int before = DojoState.generation();
        DojoState.reset();
        DojoState.reset();
        assertEquals(before, DojoState.generation());
    }

    @Test
    void resetForgetsTheArena() {
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Tenacity OBJECTIVES");
        DojoState.reset();
        assertFalse(DojoState.inArena());
        assertEquals(Challenge.NONE, DojoState.challenge());
    }
}
