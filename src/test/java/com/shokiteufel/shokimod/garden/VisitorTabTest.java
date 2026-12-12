package com.shokiteufel.shokimod.garden;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The visitor names in the "Visitors: (n)" widget of the tab list.
 */
class VisitorTabTest {

    @Test
    void theNamesFollowTheHeader() {
        VisitorTab.Result r = VisitorTab.read(List.of("Area: Garden", "Visitors: (3)", " Emissary Carlton", " Lazy Miner", " Madame Eleanor Q. Goldsworth III",
                "Next Visitor: 3m 27s", "Composter:"));
        assertTrue(r.found());
        assertEquals(3, r.count());
        assertEquals(List.of("Emissary Carlton", "Lazy Miner", "Madame Eleanor Q. Goldsworth III"), r.names());
        assertTrue(r.complete());
    }

    @Test
    void aFullQueueEndsAtTheNextVisitorLine() {
        VisitorTab.Result r = VisitorTab.read(List.of("Visitors: (2)", " Jacob", " Anita", "Next Visitor: Queue Full!"));
        assertEquals(List.of("Jacob", "Anita"), r.names());
        assertTrue(r.complete());
    }

    @Test
    void aListInTheMakingIsNotComplete() {
        // The header line says three, two names are there, then the next line with a colon already begins
        VisitorTab.Result r = VisitorTab.read(List.of("Visitors: (3)", " Jacob", " Anita", "Next Visitor: 3m"));
        assertTrue(r.found());
        assertEquals(List.of("Jacob", "Anita"), r.names());
        assertFalse(r.complete());
    }

    @Test
    void noVisitorsIsACompleteEmptyList() {
        VisitorTab.Result r = VisitorTab.read(List.of("Visitors: (0)", "Next Visitor: 1m 2s"));
        assertTrue(r.found());
        assertTrue(r.names().isEmpty());
        assertTrue(r.complete());
    }

    @Test
    void withoutTheWidgetNothingIsKnown() {
        VisitorTab.Result r = VisitorTab.read(List.of("Area: Garden", "Pests: (1)", "Plots: 4"));
        assertFalse(r.found());
        assertFalse(r.complete());
        assertFalse(VisitorTab.read(null).found());
        assertFalse(VisitorTab.read(List.of()).found());
    }

    @Test
    void blankAndOddLinesDoNotCountAsNames() {
        // A blank line and a non-breaking space at the edge: it is read as with the other widgets via TabText
        VisitorTab.Result r = VisitorTab.read(List.of(" Visitors: (2) ", "", " Jacob", "   ", " Anita"));
        assertTrue(r.found());
        assertEquals(List.of("Jacob", "Anita"), r.names());
        assertTrue(r.complete());
    }

    @Test
    void aPlayerLineEndsTheListEvenIfTheHeaderSaysMore() {
        // The case from the game (2.6.14): the header line says seven, below it is one visitor, then come filler lines (empty, the scanner takes their raw
        // profile names out) and a player - and all of that was read as "new visitors"
        VisitorTab.Result r = VisitorTab.read(List.of("Visitors: (7)", " Sam", "", "", "", "", " [592] SchiggyMobil", " Farmhand"));
        assertTrue(r.found());
        assertEquals(7, r.count());
        assertEquals(List.of("Sam"), r.names());
        assertFalse(r.complete(), "a name is missing: nothing may count as gone");
        assertEquals("[592] SchiggyMobil", r.stop());
    }

    @Test
    void theHeaderOfTheNextWidgetEndsTheList() {
        VisitorTab.Result r = VisitorTab.read(List.of("Visitors: (3)", " Jacob", " Players (12)", " Anita"));
        assertEquals(List.of("Jacob"), r.names());
        assertEquals("Players (12)", r.stop());
    }

    @Test
    void aLevelInBracketsWithThousandsSeparatorIsAPlayer() {
        VisitorTab.Result r = VisitorTab.read(List.of("Visitors: (2)", " [1,024] Someone"));
        assertTrue(r.names().isEmpty());
        assertEquals("[1,024] Someone", r.stop());
    }

    @Test
    void aCompleteListHasNoStopLine() {
        assertEquals(null, VisitorTab.read(List.of("Visitors: (2)", " Jacob", " Anita", "Next Visitor: 3m")).stop());
        // The queue was not full: here the read ends at the line with a colon
        assertEquals("Next Visitor: 3m", VisitorTab.read(List.of("Visitors: (3)", " Jacob", " Anita", "Next Visitor: 3m")).stop());
    }

    @Test
    void realVisitorNamesAreStillNames() {
        // Names with a period, a number in Roman notation and a hyphen must not drop out
        for (String name : List.of("Madame Eleanor Q. Goldsworth III", "Emissary Carlton", "Lazy Miner", "Dr. Paws", "Jotraeline Greatforge", "Mr. Nikiforov")) {
            assertTrue(VisitorTab.looksLikeName(name), name);
        }
        assertFalse(VisitorTab.looksLikeName("Next Visitor: 3m"));
        assertFalse(VisitorTab.looksLikeName("[592] SchiggyMobil"));
        assertFalse(VisitorTab.looksLikeName("Players (12)"));
    }

    @Test
    void theFirstWidgetWins() {
        VisitorTab.Result r = VisitorTab.read(List.of("Visitors: (1)", " Jacob", "Visitors: (1)", " Anita"));
        assertEquals(List.of("Jacob"), r.names());
    }
}
