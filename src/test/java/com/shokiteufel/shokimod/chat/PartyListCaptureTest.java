package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The window in which the reply to the silent /party list is hidden: exactly the reply, no more */
class PartyListCaptureTest {

    private static final String SEPARATOR = "-----------------------------------------------------";
    private static final long WINDOW = 3_000L;

    private static PartyListCapture started() {
        PartyListCapture c = new PartyListCapture();
        c.start(1_000L, WINDOW);
        return c;
    }

    @Test
    void theWholeListAnswerIsHiddenAndTheWindowCloses() {
        PartyListCapture c = started();
        assertTrue(c.hides(SEPARATOR, 1_100L));
        assertTrue(c.hides("Party Members (2)", 1_100L));
        assertTrue(c.hides(" ", 1_100L), "the blank lines in between");
        assertTrue(c.hides("Party Leader: [MVP+] Throwpo ●", 1_100L));
        assertTrue(c.hides("", 1_100L));
        assertTrue(c.hides("Party Members: [VIP] Second ●", 1_100L));
        assertTrue(c.hides(SEPARATOR, 1_100L), "the second separator line closes");
        assertFalse(c.isActive(), "after that the window is closed");
        assertFalse(c.hides(SEPARATOR, 1_200L), "a further separator line no longer belongs to it");
    }

    @Test
    void theAnswerForNoPartyIsHiddenToo() {
        PartyListCapture c = started();
        assertTrue(c.hides(SEPARATOR, 1_100L));
        assertTrue(c.hides("You are not currently in a party.", 1_100L));
        assertTrue(c.hides(SEPARATOR, 1_100L));
        assertFalse(c.isActive());
    }

    @Test
    void otherChatInBetweenStaysVisible() {
        PartyListCapture c = started();
        assertTrue(c.hides(SEPARATOR, 1_100L));
        assertFalse(c.hides("[MVP+] Someone: hello", 1_100L), "other chat in between stays");
        assertTrue(c.hides("Party Members (1)", 1_100L));
        assertTrue(c.hides(SEPARATOR, 1_100L));
    }

    @Test
    void nothingIsHiddenBeforeTheFirstSeparator() {
        PartyListCapture c = started();
        assertFalse(c.hides("Party Members (2)", 1_100L), "without a separator line before it, it is not the reply");
        assertFalse(c.hides("[MVP+] Someone: hello", 1_100L));
        assertTrue(c.isActive(), "the window keeps waiting");
    }

    @Test
    void theWindowEndsOnItsOwnWhenNoAnswerComes() {
        PartyListCapture c = started();
        assertFalse(c.hides(SEPARATOR, 1_000L + WINDOW + 1), "after the deadline nothing is hidden any more");
        assertFalse(c.isActive());
        assertFalse(c.hides(SEPARATOR, 1_100L), "and it stays closed");
    }

    @Test
    void theLastMomentOfTheWindowStillCounts() {
        PartyListCapture c = started();
        assertTrue(c.hides(SEPARATOR, 1_000L + WINDOW));
    }

    @Test
    void withoutStartNothingIsHidden() {
        PartyListCapture c = new PartyListCapture();
        assertFalse(c.isActive());
        assertFalse(c.hides(SEPARATOR, 1_100L));
        assertFalse(c.hides("Party Members (2)", 1_100L));
    }

    @Test
    void stopClosesTheWindow() {
        PartyListCapture c = started();
        c.stop();
        assertFalse(c.isActive());
        assertFalse(c.hides(SEPARATOR, 1_100L));
    }

    @Test
    void startingAgainBeginsFromTheTop() {
        PartyListCapture c = started();
        assertTrue(c.hides(SEPARATOR, 1_100L));
        c.start(5_000L, WINDOW);
        assertFalse(c.hides("Party Members (2)", 5_100L), "the count of separator lines starts over");
        assertTrue(c.hides(SEPARATOR, 5_100L));
    }

    @Test
    void aNullLineIsNotAProblem() {
        PartyListCapture c = started();
        assertTrue(c.hides(SEPARATOR, 1_100L));
        assertTrue(c.hides(null, 1_100L), "an empty line between the separator lines belongs to it");
    }

    @Test
    void shortRunsOfDashesAreNoSeparators() {
        PartyListCapture c = started();
        assertFalse(c.hides("-----", 1_100L));
        assertFalse(c.hides("- - -", 1_100L));
        assertTrue(PartyListCapture.isSeparator(SEPARATOR));
        assertTrue(PartyListCapture.isSeparator("▬▬▬▬▬▬▬▬▬▬▬▬"));
        assertFalse(PartyListCapture.isSeparator("-------- x --------"));
    }
}
