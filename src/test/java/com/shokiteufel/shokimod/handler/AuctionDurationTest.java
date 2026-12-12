package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.AuctionDuration.Cell;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Auction duration (2.9.18, the user's request: "a button to put items into the AH for 14 days"): window title, the days, the search for the slots and the tooltip.
 * Drawing and the click need the game and cannot be tested here.
 */
class AuctionDurationTest {

    /** A window with 36 slots: the clock at {@code clockAt}, the numbers in {@code occupied} taken, the rest empty */
    private static List<Cell> window(int clockAt, int... occupied) {
        Set<Integer> full = new HashSet<>();
        for (int i : occupied) full.add(i);
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            boolean clock = i == clockAt;
            boolean used = clock || full.contains(i);
            cells.add(new Cell(i, !used, clock, clock ? "Custom Duration" : used ? "Block" : ""));
        }
        return cells;
    }

    // ------------------------------------------------------------------ title and days

    @Test
    void theTitleIsTheAuctionDurationWindow() {
        assertTrue(AuctionDuration.isDurationTitle("Auction Duration"));
        assertTrue(AuctionDuration.isDurationTitle("§aAuction Duration "));
        assertTrue(AuctionDuration.isDurationTitle("auction duration"));
        assertFalse(AuctionDuration.isDurationTitle("Auction House"));
        assertFalse(AuctionDuration.isDurationTitle("Create BIN Auction"));
        assertFalse(AuctionDuration.isDurationTitle(null));
        assertFalse(AuctionDuration.isDurationTitle(""));
    }

    @Test
    void theDaysStayBetweenThreeAndFourteen() {
        assertEquals(14, AuctionDuration.clampDays(14));
        assertEquals(14, AuctionDuration.clampDays(99));
        assertEquals(3, AuctionDuration.clampDays(2), "2 Days already exists as a button");
        assertEquals(3, AuctionDuration.clampDays(-5));
        assertEquals(7, AuctionDuration.clampDays(7));
    }

    @Test
    void theSignGetsTheDaysWithADAtTheEnd() {
        assertEquals("14d", AuctionDuration.durationText(14));
        assertEquals("7d", AuctionDuration.durationText(7));
        assertEquals("14d", AuctionDuration.durationText(100));
        assertEquals("3d", AuctionDuration.durationText(0));
    }

    // ------------------------------------------------------------------ slots

    @Test
    void theButtonSitsBetweenTwoDaysAndTheClockAsInTheScreenshot() {
        // The user's picture: five blocks on 10 to 14 (up to "2 Days"), the clock on 16, 15 is empty
        assertArrayEquals(new int[] {16, 15}, AuctionDuration.layout(window(16, 10, 11, 12, 13, 14)));
    }

    @Test
    void ifTheLeftSlotIsTakenTheRightOneIsUsed() {
        assertArrayEquals(new int[] {16, 17}, AuctionDuration.layout(window(16, 10, 11, 12, 13, 14, 15)));
    }

    @Test
    void withBothSidesTakenThereIsNoButton() {
        assertArrayEquals(new int[] {16, -1}, AuctionDuration.layout(window(16, 15, 17)));
    }

    @Test
    void theButtonStaysInTheRowOfTheClock() {
        // Clock in the first column: to the left would already be the previous row - so to the right
        assertArrayEquals(new int[] {9, 10}, AuctionDuration.layout(window(9)));
        // Clock in the last column: to the right would be the next row - so to the left
        assertArrayEquals(new int[] {17, 16}, AuctionDuration.layout(window(17)));
        assertArrayEquals(new int[] {17, -1}, AuctionDuration.layout(window(17, 16)), "left is taken, right is the next row");
        assertArrayEquals(new int[] {9, -1}, AuctionDuration.layout(window(9, 10)));
    }

    @Test
    void withoutAClockThereIsNothing() {
        assertArrayEquals(new int[] {-1, -1}, AuctionDuration.layout(window(-1, 10, 11, 12)));
        assertArrayEquals(new int[] {-1, -1}, AuctionDuration.layout(List.of()));
    }

    @Test
    void anEmptyWindowThatHasNotFilledYetGivesNothing() {
        List<Cell> empty = new ArrayList<>();
        for (int i = 0; i < 36; i++) empty.add(new Cell(i, true, false, ""));
        assertArrayEquals(new int[] {-1, -1}, AuctionDuration.layout(empty));
    }

    @Test
    void theNameCustomIsTheFallbackWhenTheIconIsNotAClock() {
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            boolean named = i == 16;
            cells.add(new Cell(i, !named, false, named ? "§aCustom Duration" : ""));
        }
        assertArrayEquals(new int[] {16, 15}, AuctionDuration.layout(cells));
    }

    @Test
    void aClockBeatsTheNameAndTheFirstClockWins() {
        List<Cell> cells = new ArrayList<>(window(16, 10));
        cells.set(20, new Cell(20, false, true, "Another clock"));
        assertEquals(16, AuctionDuration.layout(cells)[0]);
    }

    // ------------------------------------------------------------------ filler panes (2.11.10)

    /** A window as on Hypixel: every free slot a glass pane without a name, the clock at {@code clockAt}, the numbers in {@code blocks} filled with blocks */
    private static List<Cell> hypixelWindow(int clockAt, int... blocks) {
        Set<Integer> block = new HashSet<>();
        for (int i : blocks) block.add(i);
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            if (i == clockAt) cells.add(new Cell(i, false, true, "Custom Duration", "clock"));
            else if (block.contains(i)) cells.add(new Cell(i, false, false, "2 Days", "red_terracotta"));
            else cells.add(new Cell(i, false, false, " ", "black_stained_glass_pane"));
        }
        return cells;
    }

    @Test
    void theButtonSitsOnAFillerPaneBesideTheClock() {
        // The user's picture of 5.12.: all free slots carry a pane - earlier "no free slot", so no button
        assertArrayEquals(new int[] {16, 15}, AuctionDuration.layout(hypixelWindow(16, 10, 11, 12, 13, 14)));
    }

    @Test
    void theRightSideIsUsedWhenTheLeftOneHoldsRealThings() {
        assertArrayEquals(new int[] {16, 17}, AuctionDuration.layout(hypixelWindow(16, 10, 11, 12, 13, 14, 15)));
    }

    @Test
    void aPaneWithANameOrOtherThingsWithoutOneAreNotFree() {
        List<Cell> cells = new ArrayList<>(hypixelWindow(16, 10, 11, 12, 13, 14));
        cells.set(15, new Cell(15, false, false, "Go Back", "black_stained_glass_pane"));
        cells.set(17, new Cell(17, false, false, " ", "barrier"));
        assertArrayEquals(new int[] {16, -1}, AuctionDuration.layout(cells));
    }

    @Test
    void theFillerTestLooksAtTheItemAndTheName() {
        assertTrue(AuctionDuration.isFiller("black_stained_glass_pane", " "));
        assertTrue(AuctionDuration.isFiller("black_stained_glass_pane", ""));
        assertTrue(AuctionDuration.isFiller("gray_stained_glass_pane", "§7"));
        assertTrue(AuctionDuration.isFiller("glass_pane", "§r §r"));
        assertTrue(AuctionDuration.isFiller("black_stained_glass_pane", null));
        assertFalse(AuctionDuration.isFiller("black_stained_glass_pane", "Close"));
        assertFalse(AuctionDuration.isFiller("black_stained_glass", " "), "a block, not a pane");
        assertFalse(AuctionDuration.isFiller("barrier", " "));
        assertFalse(AuctionDuration.isFiller("", " "), "an empty slot is not a pane (it is free anyway)");
        assertFalse(AuctionDuration.isFiller(null, " "));
    }

    @Test
    void aFilledWindowWithoutAClockStillGivesNothing() {
        List<Cell> panes = new ArrayList<>();
        for (int i = 0; i < 36; i++) panes.add(new Cell(i, false, false, " ", "black_stained_glass_pane"));
        assertArrayEquals(new int[] {-1, -1}, AuctionDuration.layout(panes));
    }

    @Test
    void theLogNamesWhatLiesBesideTheClock() {
        assertEquals("empty", AuctionDuration.describe(new Cell(15, true, false, "", "")));
        assertEquals("black_stained_glass_pane ' '", AuctionDuration.describe(new Cell(15, false, false, "§7 ", "black_stained_glass_pane")));
        assertEquals("red_terracotta '2 Days'", AuctionDuration.describe(new Cell(10, false, false, "§c2 Days", "red_terracotta")));
        assertEquals("none", AuctionDuration.describe(null));
    }

    // ------------------------------------------------------------------ sign and tooltip

    @Test
    void aPendingSignIsValidForAShortTimeOnly() {
        assertTrue(AuctionDuration.pendingValid(10_000L, 9_000L));
        assertTrue(AuctionDuration.pendingValid(10_000L, 10_000L));
        assertFalse(AuctionDuration.pendingValid(10_000L, 10_001L), "too late: a different sign");
        assertFalse(AuctionDuration.pendingValid(0L, 5L), "nothing marked");
    }

    @Test
    void theTooltipNamesTheDaysAndTheClickAndSaysYouConfirmYourself() {
        List<String> lines = AuctionDuration.tooltipLines(14);
        assertEquals("§a14 Days", lines.get(0));
        assertTrue(lines.get(1).contains("longest"), lines.get(1));
        assertTrue(lines.stream().anyMatch(l -> l.contains("§e14d")), lines.toString());
        assertTrue(lines.stream().anyMatch(l -> l.contains("press Enter")), lines.toString());
        assertEquals("§eClick to pick!", lines.get(lines.size() - 1), "as with the server's buttons");
    }

    @Test
    void aShorterChoiceIsNotCalledTheLongest() {
        List<String> lines = AuctionDuration.tooltipLines(7);
        assertEquals("§a7 Days", lines.get(0));
        assertFalse(lines.get(1).contains("longest"), lines.get(1));
        assertTrue(lines.stream().anyMatch(l -> l.contains("§e7d")));
    }
}
