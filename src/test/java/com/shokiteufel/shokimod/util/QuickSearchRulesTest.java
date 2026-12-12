package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.QuickSearchRules.Spot;
import com.shokiteufel.shokimod.util.SearchOverlayRules.Place;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Quick search: cleaning names, the list with at most six slots, the command, the letter and the position of the buttons */
class QuickSearchRulesTest {

    // ------------------------------------------------------------------ Names

    @Test
    void aNameLosesColourCodesControlCharactersAndExtraSpace() {
        assertEquals("Enchanted Bone", QuickSearchRules.cleanName("  §aEnchanted\t  Bone\n "));
        assertEquals("", QuickSearchRules.cleanName(null));
        assertEquals("", QuickSearchRules.cleanName("   §a "));
    }

    @Test
    void aNameIsCutAtTheLimitWithoutATrailingSpace() {
        String name = "a".repeat(QuickSearchRules.MAX_NAME - 1) + " bbbb";
        String clean = QuickSearchRules.cleanName(name);
        assertEquals("a".repeat(QuickSearchRules.MAX_NAME - 1), clean, "the space at the end of the limit is dropped");
        assertEquals(QuickSearchRules.MAX_NAME, QuickSearchRules.cleanName("x".repeat(100)).length());
    }

    @Test
    void aLineBreakCannotBuildASecondCommand() {
        assertEquals("bz glow /op me", QuickSearchRules.commandFor(Place.BAZAAR, "glow\n/op me"));
    }

    // ------------------------------------------------------------------ List

    @Test
    void normalizeCleansDropsEmptyAndDuplicatesAndCutsAtSix() {
        List<String> in = new ArrayList<>(List.of("a", "A", "", "b", "  ", "c", "d", "e", "f", "g"));
        assertEquals(List.of("a", "b", "c", "d", "e", "f"), QuickSearchRules.normalize(in), "the first spelling applies, there are no more than six");
    }

    @Test
    void normalizeGivesANewListAndIsNullSafe() {
        List<String> in = new ArrayList<>(List.of("a"));
        List<String> out = QuickSearchRules.normalize(in);
        assertNotSame(in, out);
        out.add("b");
        assertEquals(List.of("a"), in, "the input stays");
        assertTrue(QuickSearchRules.normalize(null).isEmpty());
    }

    @Test
    void addAppendsAtTheEnd() {
        assertEquals(List.of("Enchanted Bone", "Glowstone"), QuickSearchRules.add(List.of("Enchanted Bone"), "  Glowstone "));
        assertEquals(List.of("Glowstone"), QuickSearchRules.add(null, "Glowstone"));
    }

    @Test
    void addIgnoresAnEmptyNameADuplicateAndAFullList() {
        assertEquals(List.of("a"), QuickSearchRules.add(List.of("a"), "  "));
        assertEquals(List.of("a"), QuickSearchRules.add(List.of("a"), "A"), "case does not matter");
        List<String> full = List.of("a", "b", "c", "d", "e", "f");
        assertEquals(full, QuickSearchRules.add(full, "g"), "six is the limit");
    }

    @Test
    void replaceChangesTheNameAtThatPlace() {
        assertEquals(List.of("a", "x", "c"), QuickSearchRules.replace(List.of("a", "b", "c"), 1, " x "));
        assertEquals(List.of("glowstone"), QuickSearchRules.replace(List.of("Glowstone"), 0, "glowstone"), "the same position may change the spelling");
    }

    @Test
    void replaceWithAnEmptyNameRemovesTheButton() {
        assertEquals(List.of("a", "c"), QuickSearchRules.replace(List.of("a", "b", "c"), 1, ""));
    }

    @Test
    void replaceKeepsTheListWhenAnotherButtonHasTheNameOrThePlaceIsOutside() {
        List<String> list = List.of("a", "b", "c");
        assertEquals(list, QuickSearchRules.replace(list, 0, "C"));
        assertEquals(list, QuickSearchRules.replace(list, 3, "x"));
        assertEquals(list, QuickSearchRules.replace(list, -1, "x"));
    }

    @Test
    void removeClosesTheGap() {
        assertEquals(List.of("a", "c"), QuickSearchRules.remove(List.of("a", "b", "c"), 1));
        assertEquals(List.of("a", "b", "c"), QuickSearchRules.remove(List.of("a", "b", "c"), 3));
        assertEquals(List.of("a", "b", "c"), QuickSearchRules.remove(List.of("a", "b", "c"), -1));
    }

    @Test
    void theFilledButtonsAreFollowedByOnePlusWhileThereIsRoom() {
        assertEquals(1, QuickSearchRules.shown(0));
        assertEquals(4, QuickSearchRules.shown(3));
        assertEquals(6, QuickSearchRules.shown(5));
        assertEquals(6, QuickSearchRules.shown(6), "full: no more plus");
        assertEquals(6, QuickSearchRules.shown(9));
        assertEquals(1, QuickSearchRules.shown(-2));
    }

    // ------------------------------------------------------------------ Search

    @Test
    void thePlaceDecidesTheCommand() {
        assertEquals("bz Enchanted Bone", QuickSearchRules.commandFor(Place.BAZAAR, "Enchanted Bone"));
        assertEquals("ahs Hyperion", QuickSearchRules.commandFor(Place.AUCTION, " Hyperion "));
    }

    @Test
    void noNameOrNoPlaceMeansNoCommand() {
        assertNull(QuickSearchRules.commandFor(Place.BAZAAR, "  "));
        assertNull(QuickSearchRules.commandFor(Place.BAZAAR, null));
        assertNull(QuickSearchRules.commandFor(null, "Hyperion"));
    }

    @Test
    void theLetterIsTheFirstLetterOrDigitInCapitals() {
        assertEquals("E", QuickSearchRules.letterOf("enchanted bone"));
        assertEquals("9", QuickSearchRules.letterOf("  §a9 Lives"));
        assertEquals("S", QuickSearchRules.letterOf("- sunset"));
        assertEquals("?", QuickSearchRules.letterOf("---"));
        assertEquals("?", QuickSearchRules.letterOf(""));
        assertEquals("?", QuickSearchRules.letterOf(null));
    }

    // ------------------------------------------------------------------ Position

    @Test
    void noButtonsMeansNoSpots() {
        assertTrue(QuickSearchRules.layout(100, 40, 400, 300, 0).isEmpty());
        assertTrue(QuickSearchRules.layout(100, 40, 400, 300, -1).isEmpty());
    }

    @Test
    void theRowStandsAboveTheWindowFlushWithItsLeftEdge() {
        List<Spot> spots = QuickSearchRules.layout(100, 40, 400, 300, 3);
        int y = 40 - QuickSearchRules.GAP_ABOVE - QuickSearchRules.SIZE;
        assertEquals(List.of(new Spot(100, y), new Spot(120, y), new Spot(140, y)), spots);
    }

    @Test
    void theSpotsOfTheFirstButtonsDoNotMoveWhenOneIsAdded() {
        List<Spot> three = QuickSearchRules.layout(100, 40, 400, 300, 3);
        List<Spot> four = QuickSearchRules.layout(100, 40, 400, 300, 4);
        assertEquals(three, four.subList(0, 3));
    }

    @Test
    void sixButtonsAreOneHundredEighteenPointsWide() {
        List<Spot> spots = QuickSearchRules.layout(50, 40, 400, 300, QuickSearchRules.MAX_BUTTONS);
        assertEquals(6, spots.size());
        assertEquals(118, spots.get(5).x() + QuickSearchRules.SIZE - spots.get(0).x());
    }

    @Test
    void justEnoughRoomAboveStillCountsAsAbove() {
        int room = QuickSearchRules.SIZE + QuickSearchRules.GAP_ABOVE + QuickSearchRules.MARGIN;
        List<Spot> above = QuickSearchRules.layout(100, room, 400, 300, 2);
        assertEquals(100, above.get(0).x());
        assertEquals(above.get(0).y(), above.get(1).y(), "one row");
        assertEquals(QuickSearchRules.MARGIN, above.get(0).y());
    }

    @Test
    void withoutRoomAboveTheyStandInAColumnLeftOfTheWindow() {
        int room = QuickSearchRules.SIZE + QuickSearchRules.GAP_ABOVE + QuickSearchRules.MARGIN;
        List<Spot> side = QuickSearchRules.layout(100, room - 1, 400, 300, 3);
        int x = 100 - QuickSearchRules.GAP_SIDE - QuickSearchRules.SIZE;
        assertEquals(x, side.get(0).x());
        assertEquals(x, side.get(2).x(), "one column");
        assertEquals(room - 1, side.get(0).y(), "with the top edge of the window");
        assertEquals(side.get(0).y() + QuickSearchRules.SIZE + QuickSearchRules.GAP, side.get(1).y());
    }

    @Test
    void theRowStaysOnTheScreen() {
        // The window is at the far right: the row is pushed to the left so that it does not stick out over the edge
        List<Spot> spots = QuickSearchRules.layout(390, 40, 400, 300, 6);
        assertEquals(400 - 118 - QuickSearchRules.MARGIN, spots.get(0).x());
        // A window at the left edge with a column: not smaller than the margin
        List<Spot> side = QuickSearchRules.layout(0, 5, 400, 300, 2);
        assertEquals(QuickSearchRules.MARGIN, side.get(0).x());
        // At the very top: not over the edge
        assertEquals(QuickSearchRules.MARGIN, QuickSearchRules.layout(100, 0, 400, 300, 2).get(0).y());
    }

    @Test
    void theColumnStaysOnAShortScreen() {
        List<Spot> side = QuickSearchRules.layout(100, 10, 400, 60, 6);
        assertNotNull(side);
        assertEquals(QuickSearchRules.MARGIN, side.get(0).y(), "at a height of 60 points the column does not fit lower than the margin");
    }
}
