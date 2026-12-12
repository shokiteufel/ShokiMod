package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.StatsTuning.Read;
import com.shokiteufel.shokimod.handler.StatsTuning.Shown;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stats tuning (2.10.16): the patterns of the description are those of SkyHanni ("Stat has: N points") and Skyblocker (plus "Unassigned Points: N!!!"); the wording in the game has not been seen here,
 * the lines in the test are built from the patterns of both mods. Drawing needs the game and cannot be checked here.
 */
class StatsTuningTest {

    @Test
    void theWindowIsTheOneWhoseTitleStartsWithStatsTuning() {
        assertTrue(StatsTuning.isTuningTitle("Stats Tuning"));
        assertTrue(StatsTuning.isTuningTitle("§aStats Tuning "));
        assertTrue(StatsTuning.isTuningTitle("Stats Tuning (2/2)"));
        assertFalse(StatsTuning.isTuningTitle("Accessory Bag Thaumaturgy"));
        assertFalse(StatsTuning.isTuningTitle("Skyblock Menu"));
        assertFalse(StatsTuning.isTuningTitle("Tuning"));
        assertFalse(StatsTuning.isTuningTitle(null));
    }

    @Test
    void theAssignedPointsAreReadFromTheStatLine() {
        Read read = StatsTuning.read(List.of("Health", "", "Stat has: 3 points", "", "Click to add!"));
        assertEquals(3, read.assigned());
        assertEquals(-1, read.free(), "the line with the free points is missing");
    }

    @Test
    void oneSinglePointIsReadToo() {
        assertEquals(1, StatsTuning.read(List.of("Stat has: 1 point")).assigned(), "SkyHanni: points?, Skyblocker: (points|point)");
        assertEquals(0, StatsTuning.read(List.of("Stat has: 0 points")).assigned());
        assertEquals(120, StatsTuning.read(List.of("Stat has: 120 points")).assigned());
    }

    @Test
    void theFreePointsAreReadFromTheUnassignedLine() {
        Read read = StatsTuning.read(List.of("Tune your stats.", "", "Unassigned Points: 5!!!"));
        assertEquals(5, read.free());
        assertEquals(-1, read.assigned());
        assertEquals(12, StatsTuning.read(List.of("Unassigned Points: 12")).free(), "the exclamation marks are not necessary");
    }

    @Test
    void bothLinesOnOneItemAreBothRead() {
        Read read = StatsTuning.read(List.of("Stat has: 4 points", "Unassigned Points: 2!!!"));
        assertEquals(4, read.assigned());
        assertEquals(2, read.free());
    }

    @Test
    void anItemWithoutEitherLineIsNothing() {
        assertEquals(Read.NONE, StatsTuning.read(List.of("Back", "", "Click to go back!")));
        assertEquals(Read.NONE, StatsTuning.read(List.of()));
        assertEquals(Read.NONE, StatsTuning.read(null));
        assertEquals(Read.NONE, StatsTuning.read(Arrays.asList(null, "Stat has: lots")));
        assertEquals(Read.NONE, StatsTuning.read(List.of("This Stat has: 3 points")), "this is how the line starts");
    }

    @Test
    void aNumberTooBigForAnIntCountsAsMissing() {
        assertEquals(Read.NONE, StatsTuning.read(List.of("Stat has: 99999999999 points")));
    }

    @Test
    void theFirstLineOfEachKindWins() {
        Read read = StatsTuning.read(List.of("Stat has: 3 points", "Stat has: 9 points"));
        assertEquals(3, read.assigned());
    }

    @Test
    void textsComeFromTheTableAndGrowBeyondIt() {
        assertEquals("7", StatsTuning.textOf(7, false));
        assertEquals("999", StatsTuning.textOf(999, false));
        assertEquals("1500", StatsTuning.textOf(1500, false));
        assertNull(StatsTuning.textOf(-1, true), "if the number is missing, nothing is shown");
    }

    @Test
    void aZeroStandsOnlyWithShowZero() {
        assertNull(StatsTuning.textOf(0, false));
        assertEquals("0", StatsTuning.textOf(0, true));
    }

    @Test
    void theAssignedPointsAreWhiteAndTheFreeOnesGold() {
        Shown assigned = StatsTuning.shown(new Read(3, -1), true, true, false);
        assertEquals("3", assigned.text());
        assertEquals(StatsTuning.COLOUR_ASSIGNED, assigned.colour());
        Shown free = StatsTuning.shown(new Read(-1, 5), true, true, false);
        assertEquals("5", free.text());
        assertEquals(StatsTuning.COLOUR_FREE, free.colour());
        assertNotEquals(StatsTuning.COLOUR_ASSIGNED, StatsTuning.COLOUR_FREE);
    }

    @Test
    void eachNumberHasItsOwnSwitch() {
        Read both = new Read(3, 5);
        assertEquals("3", StatsTuning.shown(both, true, true, false).text(), "the points in the value take precedence");
        assertEquals("5", StatsTuning.shown(both, false, true, false).text());
        assertEquals("3", StatsTuning.shown(both, true, false, false).text());
        assertNull(StatsTuning.shown(both, false, false, false));
        assertNull(StatsTuning.shown(new Read(3, -1), false, true, false), "without the number in the value and without free points nothing is shown");
    }

    @Test
    void aZeroInTheStatFallsThroughToTheFreePointsOfTheSameItem() {
        assertEquals("2", StatsTuning.shown(new Read(0, 2), true, true, false).text());
        assertNull(StatsTuning.shown(new Read(0, -1), true, true, false), "zero without Show zero: empty");
        assertEquals("0", StatsTuning.shown(new Read(0, -1), true, true, true).text());
    }

    @Test
    void nothingReadShowsNothing() {
        assertNull(StatsTuning.shown(null, true, true, true));
        assertNull(StatsTuning.shown(Read.NONE, true, true, true));
    }
}
