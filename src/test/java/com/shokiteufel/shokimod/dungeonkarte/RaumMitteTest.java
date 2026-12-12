package com.shokiteufel.shokimod.dungeonkarte;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Where in a room the checkmark is - NoammAddons' calculation ({@code UniqueRoom.center}, {@code topLeft}). */
class RaumMitteTest {

    /** Slot in the grid: row times 11 plus column */
    private static int p(int zeile, int spalte) {
        return zeile * Raster.KANTE + spalte;
    }

    @Test
    void aSingleRoomIsItsOwnMiddleAndItsOwnCorner() {
        List<Integer> r = List.of(p(2, 4));
        assertArrayEquals(new int[] {4, 2}, RaumMitte.mitte(r));
        assertArrayEquals(new int[] {4, 2}, RaumMitte.linksOben(r));
    }

    @Test
    void twoRoomsNextToEachOtherHaveTheirMiddleBetweenThem() {
        // Cells (0,0) and (0,2) with the connector (0,1) in between: the connector does not count, the center is column 1
        List<Integer> r = List.of(p(0, 0), p(0, 1), p(0, 2));
        assertArrayEquals(new int[] {1, 0}, RaumMitte.mitte(r));
        assertArrayEquals(new int[] {0, 0}, RaumMitte.linksOben(r));
    }

    @Test
    void aTwoByTwoRoomHasItsMiddleInTheMiddle() {
        List<Integer> r = List.of(p(0, 0), p(0, 1), p(0, 2), p(1, 0), p(1, 1), p(1, 2), p(2, 0), p(2, 1), p(2, 2));
        assertArrayEquals(new int[] {1, 1}, RaumMitte.mitte(r));
    }

    @Test
    void anLShapedRoomTakesTheRowOfItsBiggestGroup() {
        // Cells (0,0), (0,2), (2,0): row 0 has two cells, row 2 one -> row 0; column: mean of columns 0 and 2
        List<Integer> r = List.of(p(0, 0), p(0, 1), p(0, 2), p(1, 0), p(2, 0));
        assertArrayEquals(new int[] {1, 0}, RaumMitte.mitte(r));
    }

    @Test
    void theUpperLeftCornerIsTheSmallestColumnThenTheSmallestRow() {
        List<Integer> r = List.of(p(2, 4), p(4, 4), p(4, 6));
        assertArrayEquals(new int[] {4, 2}, RaumMitte.linksOben(r));
        assertArrayEquals(new int[] {4, 2}, RaumMitte.stelle(r, false));
        assertEquals(RaumMitte.mitte(r)[0], RaumMitte.stelle(r, true)[0]);
    }
}
