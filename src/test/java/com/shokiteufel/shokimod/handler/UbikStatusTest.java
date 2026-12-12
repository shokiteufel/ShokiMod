package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.UbikReminder.Phase;

import org.junit.jupiter.api.Test;

import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ubik's Cube: what the mod knows (phase), the time indication and the lines of {@code /shoki ubik} */
class UbikStatusTest {

    private static final long NOW = 1_800_000_000_000L;
    private static final long MIN = 60_000L;
    private static final long HOUR = 60 * MIN;

    @Test
    void nothingRememberedIsUnknown() {
        assertEquals(Phase.UNKNOWN, UbikReminder.phaseOf(0L, NOW));
        assertEquals(Phase.UNKNOWN, UbikReminder.phaseOf(-5L, NOW));
    }

    @Test
    void aFutureTimeIsWaitingAndAPastOrExactTimeIsReady() {
        assertEquals(Phase.WAITING, UbikReminder.phaseOf(NOW + 1L, NOW), "one millisecond too early");
        assertEquals(Phase.READY, UbikReminder.phaseOf(NOW, NOW), "exactly on time");
        assertEquals(Phase.READY, UbikReminder.phaseOf(NOW - 10 * HOUR, NOW), "stays ready until the window is opened again");
    }

    @Test
    void spanWritesHoursMinutesAndSeconds() {
        assertEquals("1h 23m 45s", UbikReminder.span(HOUR + 23 * MIN + 45_000L));
        assertEquals("2h 0m 0s", UbikReminder.span(2 * HOUR));
        assertEquals("12m 5s", UbikReminder.span(12 * MIN + 5_000L));
        assertEquals("40s", UbikReminder.span(40_000L));
    }

    @Test
    void spanRoundsUpSoARunningWaitNeverShowsZero() {
        assertEquals("1s", UbikReminder.span(1L), "one millisecond is not over yet");
        assertEquals("1m 0s", UbikReminder.span(59_001L));
        assertEquals("0s", UbikReminder.span(0L));
        assertEquals("0s", UbikReminder.span(-500L), "never negative");
    }

    @Test
    void anOpenTimeStaysPendingUntilItIsHandledOnce() {
        assertFalse(UbikReminder.pending(false, NOW + 1L, NOW), "not over yet");
        assertTrue(UbikReminder.pending(false, NOW, NOW), "over and not yet dealt with");
        assertFalse(UbikReminder.pending(true, NOW - HOUR, NOW), "already reported: only once");
        assertFalse(UbikReminder.pending(false, 0L, NOW), "nothing remembered");
    }

    @Test
    void statusWhenNothingIsKnownSaysHowToTeachIt() {
        List<String> lines = UbikReminder.statusLines(NOW, true, true, false, false, 0L, false, 0L, 0L, ZoneOffset.UTC);
        assertEquals("reminder=true, panel=false", lines.get(0));
        assertTrue(lines.get(1).contains("in SkyBlock=true") && lines.get(1).contains("read=true"));
        assertTrue(lines.get(2).contains("nothing known yet") && lines.get(2).contains("Split or Steal"));
        assertTrue(lines.get(3).contains("nothing yet"), "neither window nor line in this session");
    }

    @Test
    void statusWhileWaitingShowsTimeLeftAndTheClockTime() {
        long readyAt = NOW + HOUR + 23 * MIN + 45_000L;
        List<String> lines = UbikReminder.statusLines(NOW, true, false, true, false, readyAt, false, NOW - 2 * MIN, 0L, ZoneOffset.UTC);
        assertEquals("reminder=false, panel=true (always)", lines.get(0));
        assertTrue(lines.get(2).startsWith("wait: 1h 23m 45s left, ready at "), lines.get(2));
        // 1_800_000_000_000 ms are 2027-01-15 08:00:00 UTC; plus 1 h 23 min 45 s
        assertTrue(lines.get(2).endsWith("09:23:45"), lines.get(2));
        assertEquals("seen this session: Split or Steal window opened 2m 0s ago (the wait started then)", lines.get(3));
        assertEquals(4, lines.size(), "the line about the SPLIT line is dropped if it did not come");
    }

    @Test
    void statusWhenReadyShowsSinceAndAnnounced() {
        List<String> lines = UbikReminder.statusLines(NOW, false, true, true, true, NOW - 12 * MIN, true, 0L, NOW - 20 * MIN, ZoneOffset.UTC);
        assertEquals("reminder=true, panel=true (only when ready)", lines.get(0));
        assertTrue(lines.get(1).contains("in SkyBlock=false"));
        assertEquals("wait: over - ready since 12m 0s, announced=true", lines.get(2));
        assertEquals("seen this session: SPLIT! wait line read 20m 0s ago (the wait was corrected)", lines.get(3));
    }

    @Test
    void statusWithBothSwitchesOffSaysWhereToTurnThemOn() {
        List<String> lines = UbikReminder.statusLines(NOW, true, false, false, false, 0L, false, 0L, 0L, ZoneOffset.UTC);
        assertTrue(lines.get(1).contains("read=false") && lines.get(1).contains("Alerts > Reminder > Ubik's Cube"), lines.get(1));
    }
}
