package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Calendar real time (user request, 1.12.2026, picture "533rd Spooky Festival - Starts in: 1d 14h 58m 9s"): below the line it should say when the event starts in real time. The rule
 * comes from Skyblocker ({@code DateCalculatorTooltip}).
 */
class CalendarDatesTest {

    // ------------------------------------------------------------------ reading the line

    @Test
    void theLineFromTheScreenshotGivesItsSeconds() {
        assertEquals(1 * 86_400L + 14 * 3_600L + 58 * 60L + 9, CalendarDates.secondsUntil("Starts in: 1d 14h 58m 9s"));
        assertEquals(140_289L, CalendarDates.secondsUntil("Starts in: 1d 14h 58m 9s"));
    }

    @Test
    void everyUnitMayBeMissing() {
        assertEquals(1 * 3_600L + 58 * 60L + 40, CalendarDates.secondsUntil("Starts in: 1h 58m 40s"));
        assertEquals(58 * 60L + 40, CalendarDates.secondsUntil("Starts in: 58m 40s"));
        assertEquals(40L, CalendarDates.secondsUntil("Starts in: 40s"));
        assertEquals(2 * 3_600L, CalendarDates.secondsUntil("Starts in: 2h"));
        assertEquals(3 * 86_400L, CalendarDates.secondsUntil("Starts in: 3d"));
        assertEquals(2 * 86_400L + 5 * 60L, CalendarDates.secondsUntil("Starts in: 2d 5m"), "units in the middle may be missing");
    }

    @Test
    void colourCodesAndSpacesDoNotMatter() {
        assertEquals(3_600L, CalendarDates.secondsUntil("§eStarts in: §61h"));
        assertEquals(3_600L, CalendarDates.secondsUntil("  Starts in:   1h  "));
        assertEquals(3_600L, CalendarDates.secondsUntil("Starts in:1h"));
    }

    @Test
    void textBehindTheTimeDoesNotStop() {
        assertEquals(3_900L, CalendarDates.secondsUntil("Starts in: 1h 5m (soon)"));
    }

    @Test
    void otherLinesAreNotReadAsATime() {
        assertEquals(-1, CalendarDates.secondsUntil("Event lasts for 1h!"));
        assertEquals(-1, CalendarDates.secondsUntil("Starts in:"));
        assertEquals(-1, CalendarDates.secondsUntil("Starts in: soon"));
        assertEquals(-1, CalendarDates.secondsUntil("Mayor starts in: 1h"), "the line has to start with it");
        assertEquals(-1, CalendarDates.secondsUntil("The event starts in: 1h"));
        assertEquals(-1, CalendarDates.secondsUntil("Autumn is in full swing and the air is"));
        assertEquals(-1, CalendarDates.secondsUntil(""));
        assertEquals(-1, CalendarDates.secondsUntil(null));
    }

    @Test
    void aNumberTooBigToBeATimeIsNoTime() {
        assertEquals(-1, CalendarDates.secondsUntil("Starts in: 99999999999999999999d"));
    }

    // ------------------------------------------------------------------ the point in time

    @Test
    void theStartIsRoundedToTheNearestMinute() {
        long minute = Instant.parse("2026-12-01T10:00:00Z").toEpochMilli();
        assertEquals(minute, CalendarDates.startMillis(minute, 0));
        assertEquals(minute, CalendarDates.startMillis(minute, 29), "29 seconds: to the minute before");
        assertEquals(minute + 60_000L, CalendarDates.startMillis(minute, 30), "30 seconds: to the minute after");
        assertEquals(minute + 60_000L, CalendarDates.startMillis(minute, 89));
        assertEquals(minute + 120_000L, CalendarDates.startMillis(minute, 90));
    }

    @Test
    void theStartIsAlwaysAFullMinuteNearTheExactTime() {
        long base = 1_788_000_123_456L;
        for (long seconds = 0; seconds < 400_000; seconds += 997) {
            long start = CalendarDates.startMillis(base, seconds);
            long exact = base + seconds * 1000L;
            assertEquals(0, start % 60_000L, "whole minute");
            assertTrue(Math.abs(start - exact) <= 30_000L, "at most half a minute off: " + seconds);
        }
    }

    @Test
    void theScreenshotEventStartsWhereTheArithmeticSaysIt() {
        long base = Instant.parse("2026-12-01T10:00:00Z").toEpochMilli();
        long start = CalendarDates.startMillis(base, CalendarDates.secondsUntil("Starts in: 1d 14h 58m 9s"));
        // 10:00:00 + 1 day 14:58:09 = 3.12. 00:58:09, plus 30 seconds, truncated to the minute
        assertEquals(Instant.parse("2026-12-03T00:58:00Z").toEpochMilli(), start);
    }

    // ------------------------------------------------------------------ as text

    @Test
    void theDateIsWrittenLikeInSkyblocker() {
        long t = Instant.parse("2026-12-02T07:55:00Z").toEpochMilli();
        assertEquals("Wed Dec 2 2026 07:55", CalendarDates.format(t, true, ZoneOffset.UTC));
        assertEquals("Wed Dec 2 2026 7:55 AM", CalendarDates.format(t, false, ZoneOffset.UTC));
    }

    @Test
    void theAfternoonHasPmAndTwoDigitHoursInTwentyFourHours() {
        long t = Instant.parse("2026-12-02T19:05:00Z").toEpochMilli();
        assertEquals("Wed Dec 2 2026 19:05", CalendarDates.format(t, true, ZoneOffset.UTC));
        assertEquals("Wed Dec 2 2026 7:05 PM", CalendarDates.format(t, false, ZoneOffset.UTC));
    }

    @Test
    void theTimeZoneOfTheComputerCounts() {
        long t = Instant.parse("2026-12-02T07:55:00Z").toEpochMilli();
        assertEquals("Wed Dec 2 2026 08:55", CalendarDates.format(t, true, ZoneId.of("Europe/Berlin")), "in winter one hour ahead of UTC");
        assertEquals("Tue Dec 1 2026 23:55", CalendarDates.format(t, true, ZoneId.of("America/Los_Angeles")), "and the day before");
    }

    @Test
    void theMonthAndDayNamesAreEnglishWhateverTheLanguageOfTheComputer() {
        java.util.Locale saved = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY);
            long t = Instant.parse("2026-12-02T07:55:00Z").toEpochMilli();
            assertEquals("Wed Dec 2 2026 07:55", CalendarDates.format(t, true, ZoneOffset.UTC));
        } finally {
            java.util.Locale.setDefault(saved);
        }
    }

    // ------------------------------------------------------------------ the title of the window

    @Test
    void theTitleOfTheCalendarWindowIsRecognised() {
        assertTrue(CalendarDates.isCalendarTitle("Calendar and Events"));
        assertTrue(CalendarDates.isCalendarTitle("§aCalendar and Events"));
        assertTrue(CalendarDates.isCalendarTitle("  Calendar and Events "));
    }

    @Test
    void otherWindowsAreNotTheCalendar() {
        assertFalse(CalendarDates.isCalendarTitle("Autumn, Year 498"), "the month view has no 'Starts in:' lines for this feature");
        assertFalse(CalendarDates.isCalendarTitle("Calendar"));
        assertFalse(CalendarDates.isCalendarTitle("Calendar and Events Archive"));
        assertFalse(CalendarDates.isCalendarTitle(""));
        assertFalse(CalendarDates.isCalendarTitle(null));
    }

    // ------------------------------------------------------------------ the reference point

    @Test
    void theSameLineKeepsItsFirstMoment() {
        CalendarDates.Baselines b = new CalendarDates.Baselines();
        Object window = new Object();
        assertEquals(1_000L, b.baseFor(window, "Spooky#1", "Starts in: 1h", 1_000L));
        assertEquals(1_000L, b.baseFor(window, "Spooky#1", "Starts in: 1h", 9_000L), "the date does not drift just because you stay on it longer");
        assertEquals(1_000L, b.baseFor(window, "Spooky#1", "Starts in: 1h", 99_000L));
    }

    @Test
    void aChangedLineStartsFromItsNewMoment() {
        CalendarDates.Baselines b = new CalendarDates.Baselines();
        Object window = new Object();
        b.baseFor(window, "Spooky#1", "Starts in: 1h", 1_000L);
        assertEquals(5_000L, b.baseFor(window, "Spooky#1", "Starts in: 59m 56s", 5_000L), "Hypixel has refreshed the text");
        assertEquals(5_000L, b.baseFor(window, "Spooky#1", "Starts in: 59m 56s", 8_000L));
    }

    @Test
    void eachEventHasItsOwnMoment() {
        CalendarDates.Baselines b = new CalendarDates.Baselines();
        Object window = new Object();
        b.baseFor(window, "Spooky#1", "Starts in: 1h", 1_000L);
        assertEquals(4_000L, b.baseFor(window, "Zoo#2", "Starts in: 2h", 4_000L));
        assertEquals(1_000L, b.baseFor(window, "Spooky#1", "Starts in: 1h", 6_000L), "the first one stays as it was");
    }

    @Test
    void aNewWindowStartsOver() {
        CalendarDates.Baselines b = new CalendarDates.Baselines();
        b.baseFor(new Object(), "Spooky#1", "Starts in: 1h", 1_000L);
        assertEquals(7_000L, b.baseFor(new Object(), "Spooky#1", "Starts in: 1h", 7_000L), "a different window: the time from back then no longer applies");
    }

    @Test
    void clearForgetsEverything() {
        CalendarDates.Baselines b = new CalendarDates.Baselines();
        Object window = new Object();
        b.baseFor(window, "Spooky#1", "Starts in: 1h", 1_000L);
        b.clear();
        assertEquals(3_000L, b.baseFor(window, "Spooky#1", "Starts in: 1h", 3_000L));
    }

    @Test
    void aWindowThatNeverRepeatsItsKeysDoesNotGrowWithoutEnd() {
        CalendarDates.Baselines b = new CalendarDates.Baselines();
        Object window = new Object();
        long last = 0;
        for (int i = 0; i < CalendarDates.Baselines.MAX_ENTRIES * 5; i++) {
            last = b.baseFor(window, "Event#" + i, "Starts in: 1h", i);
        }
        assertEquals(CalendarDates.Baselines.MAX_ENTRIES * 5 - 1, last);
        assertEquals(CalendarDates.Baselines.MAX_ENTRIES * 5 - 1, b.baseFor(window, "Event#" + (CalendarDates.Baselines.MAX_ENTRIES * 5 - 1), "Starts in: 1h", 999_999L),
                "the last entry is still there");
    }
}
