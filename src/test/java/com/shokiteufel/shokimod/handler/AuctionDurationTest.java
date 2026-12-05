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
 * Auction duration (2.9.18, Wunsch des Users: "ein Button, mit dem man Items fuer 14 Tage ins AH stellt"): Fenstertitel, die Tage, die Suche nach den Plaetzen und der Tooltip. Das
 * Zeichnen und der Klick brauchen das Spiel und sind hier nicht pruefbar.
 */
class AuctionDurationTest {

    /** Ein Fenster mit 36 Plaetzen: die Uhr auf {@code clockAt}, die Nummern in {@code occupied} belegt, der Rest leer */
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

    // ------------------------------------------------------------------ Titel und Tage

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
        assertEquals(3, AuctionDuration.clampDays(2), "2 Days gibt es schon als Knopf");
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

    // ------------------------------------------------------------------ Plaetze

    @Test
    void theButtonSitsBetweenTwoDaysAndTheClockAsInTheScreenshot() {
        // Bild des Users: fuenf Bloecke auf 10 bis 14 (bis "2 Days"), die Uhr auf 16, 15 ist leer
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
        // Uhr in der ersten Spalte: links waere schon die Reihe davor - also rechts
        assertArrayEquals(new int[] {9, 10}, AuctionDuration.layout(window(9)));
        // Uhr in der letzten Spalte: rechts waere die naechste Reihe - also links
        assertArrayEquals(new int[] {17, 16}, AuctionDuration.layout(window(17)));
        assertArrayEquals(new int[] {17, -1}, AuctionDuration.layout(window(17, 16)), "links belegt, rechts ist die naechste Reihe");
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

    // ------------------------------------------------------------------ Fuellscheiben (2.11.10)

    /** Ein Fenster wie bei Hypixel: jeder freie Platz eine Glasscheibe ohne Namen, die Uhr auf {@code clockAt}, die Nummern in {@code blocks} mit Bloecken belegt */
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
        // Das Bild des Users vom 5.12.: Alle freien Plaetze tragen eine Scheibe - frueher "kein freier Platz", also kein Knopf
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
        assertFalse(AuctionDuration.isFiller("black_stained_glass", " "), "ein Block, keine Scheibe");
        assertFalse(AuctionDuration.isFiller("barrier", " "));
        assertFalse(AuctionDuration.isFiller("", " "), "ein leerer Platz ist keine Scheibe (er ist ohnehin frei)");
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

    // ------------------------------------------------------------------ Schild und Tooltip

    @Test
    void aPendingSignIsValidForAShortTimeOnly() {
        assertTrue(AuctionDuration.pendingValid(10_000L, 9_000L));
        assertTrue(AuctionDuration.pendingValid(10_000L, 10_000L));
        assertFalse(AuctionDuration.pendingValid(10_000L, 10_001L), "zu spaet: ein anderes Schild");
        assertFalse(AuctionDuration.pendingValid(0L, 5L), "nichts vorgemerkt");
    }

    @Test
    void theTooltipNamesTheDaysAndTheClickAndSaysYouConfirmYourself() {
        List<String> lines = AuctionDuration.tooltipLines(14);
        assertEquals("§a14 Days", lines.get(0));
        assertTrue(lines.get(1).contains("longest"), lines.get(1));
        assertTrue(lines.stream().anyMatch(l -> l.contains("§e14d")), lines.toString());
        assertTrue(lines.stream().anyMatch(l -> l.contains("press Enter")), lines.toString());
        assertEquals("§eClick to pick!", lines.get(lines.size() - 1), "wie bei den Knoepfen des Servers");
    }

    @Test
    void aShorterChoiceIsNotCalledTheLongest() {
        List<String> lines = AuctionDuration.tooltipLines(7);
        assertEquals("§a7 Days", lines.get(0));
        assertFalse(lines.get(1).contains("longest"), lines.get(1));
        assertTrue(lines.stream().anyMatch(l -> l.contains("§e7d")));
    }
}
