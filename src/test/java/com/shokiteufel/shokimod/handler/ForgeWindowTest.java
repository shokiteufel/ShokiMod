package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The log of the forge window (2.4.8): what a line looks like and how often a window may go into the log. */
class ForgeWindowTest {

    @BeforeEach
    void leeresGedaechtnis() {
        ForgeWindow.reset();
    }

    @Test
    void aLineHoldsTheSlotTheItemTheNameAndEveryLoreLine() {
        String line = ForgeWindow.describe(12, "minecraft:diamond", 1, "Refined Diamond",
                List.of("Time Remaining: 3h 12m 5s", "", "Click to collect!"));
        assertEquals("12: minecraft:diamond 'Refined Diamond' | Time Remaining: 3h 12m 5s | Click to collect!", line,
                "empty lines are dropped, the rest stays in the order of the game");
    }

    @Test
    void aStackOfSeveralShowsItsCount() {
        assertEquals("5: minecraft:coal x16 'Coal'", ForgeWindow.describe(5, "minecraft:coal", 16, "Coal", List.of()));
    }

    @Test
    void aWindowIsLoggedAFewTimesAndThenNoMore() {
        for (int i = 0; i < ForgeWindow.MAX_OPENINGS_PER_TITLE; i++) assertTrue(ForgeWindow.mayLog("The Forge"), "Oeffnung " + (i + 1));
        assertFalse(ForgeWindow.mayLog("The Forge"), "after that the log is no longer full of forge windows");
    }

    @Test
    void everyTitleHasItsOwnBudget() {
        for (int i = 0; i < ForgeWindow.MAX_OPENINGS_PER_TITLE; i++) ForgeWindow.mayLog("The Forge");
        assertTrue(ForgeWindow.mayLog("Forge Recipes"), "a different window with Forge in the title still gets its turn");
    }

    @Test
    void runningSlotsCountAtOnceAndEmptyOnesOnlyAfterTheWindowHasFilled() {
        var running = new ForgeWindowParser.Entry(1, ForgeWindowParser.Kind.RUNNING, "Refined Diamond", 60_000L, "");
        var none = new ForgeWindowParser.Entry(2, ForgeWindowParser.Kind.NONE, "", 0L, "");
        var both = List.of(running, none);

        assertEquals(List.of(running), ForgeWindow.usable(both, 1), "the new time is there already in the first tick");
        assertEquals(List.of(running), ForgeWindow.usable(both, ForgeWindow.EMPTY_AFTER_TICKS), "a slot that is still loading deletes nothing");
        assertEquals(both, ForgeWindow.usable(both, ForgeWindow.EMPTY_AFTER_TICKS + 1));
    }

    @Test
    void onlyAFewDifferentTitlesAreKept() {
        for (int i = 0; i < ForgeWindow.MAX_TITLES; i++) assertTrue(ForgeWindow.mayLog("Forge " + i));
        assertFalse(ForgeWindow.mayLog("Forge one more"), "otherwise every window with Forge in the title would become an entry");
    }
}
