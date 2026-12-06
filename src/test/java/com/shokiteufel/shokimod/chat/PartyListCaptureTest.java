package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Das Fenster, in dem die Antwort auf den stillen /party list ausgeblendet wird: genau die Antwort, nicht mehr */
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
        assertTrue(c.hides(" ", 1_100L), "die Leerzeilen dazwischen");
        assertTrue(c.hides("Party Leader: [MVP+] Throwpo ●", 1_100L));
        assertTrue(c.hides("", 1_100L));
        assertTrue(c.hides("Party Members: [VIP] Second ●", 1_100L));
        assertTrue(c.hides(SEPARATOR, 1_100L), "die zweite Trennlinie schliesst");
        assertFalse(c.isActive(), "danach ist das Fenster zu");
        assertFalse(c.hides(SEPARATOR, 1_200L), "eine weitere Trennlinie gehoert nicht mehr dazu");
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
        assertFalse(c.hides("[MVP+] Someone: hello", 1_100L), "anderer Chat dazwischen bleibt");
        assertTrue(c.hides("Party Members (1)", 1_100L));
        assertTrue(c.hides(SEPARATOR, 1_100L));
    }

    @Test
    void nothingIsHiddenBeforeTheFirstSeparator() {
        PartyListCapture c = started();
        assertFalse(c.hides("Party Members (2)", 1_100L), "ohne Trennlinie davor ist es nicht die Antwort");
        assertFalse(c.hides("[MVP+] Someone: hello", 1_100L));
        assertTrue(c.isActive(), "das Fenster wartet weiter");
    }

    @Test
    void theWindowEndsOnItsOwnWhenNoAnswerComes() {
        PartyListCapture c = started();
        assertFalse(c.hides(SEPARATOR, 1_000L + WINDOW + 1), "nach der Frist wird nichts mehr ausgeblendet");
        assertFalse(c.isActive());
        assertFalse(c.hides(SEPARATOR, 1_100L), "und es bleibt zu");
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
        assertFalse(c.hides("Party Members (2)", 5_100L), "die Zaehlung der Trennlinien beginnt neu");
        assertTrue(c.hides(SEPARATOR, 5_100L));
    }

    @Test
    void aNullLineIsNotAProblem() {
        PartyListCapture c = started();
        assertTrue(c.hides(SEPARATOR, 1_100L));
        assertTrue(c.hides(null, 1_100L), "eine leere Zeile zwischen den Trennlinien gehoert dazu");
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
