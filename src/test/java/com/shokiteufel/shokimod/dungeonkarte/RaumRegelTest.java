package com.shokiteufel.shokimod.dungeonkarte;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** "Only in my room": a star mob only counts in the room you are standing in; if the room is unknown, all are shown */
class RaumRegelTest {

    private static final int START = Raster.START;
    private static final int RAUM = Raster.RAUM;

    /** The slot (row * 11 + column) of the room center in room units */
    private static int platz(int zeile, int spalte) {
        return (2 * zeile) * Raster.KANTE + 2 * spalte;
    }

    @Test
    void aMobInTheSameRoomIsShownAndAMobInAnotherRoomIsNot() {
        List<Integer> mein = List.of(platz(1, 1));
        // Center of room (row 1, column 1) and center of room (row 1, column 2)
        assertTrue(RaumRegel.erlaubt(mein, START + RAUM, START + RAUM));
        assertFalse(RaumRegel.erlaubt(mein, START + 2 * RAUM, START + RAUM));
        assertFalse(RaumRegel.erlaubt(mein, START + RAUM, START + 2 * RAUM));
    }

    @Test
    void aBigRoomOfSeveralPlacesCountsAsOneRoom() {
        // A room of two slots side by side (1 x 2): both halves count, the connector in between is in the list too
        List<Integer> gross = List.of(platz(0, 0), platz(0, 0) + 1, platz(0, 1));
        assertTrue(RaumRegel.erlaubt(gross, START, START));
        assertTrue(RaumRegel.erlaubt(gross, START + RAUM, START));
        assertFalse(RaumRegel.erlaubt(gross, START + 2 * RAUM, START));
    }

    @Test
    void whenTheRoomIsUnknownEveryMobIsShown() {
        assertTrue(RaumRegel.erlaubt(null, START, START));
        assertTrue(RaumRegel.erlaubt(null, 5000, 5000), "also far outside the grid (boss room)");
    }

    @Test
    void aMobOutsideTheGridIsNotInAnyKnownRoom() {
        List<Integer> mein = List.of(platz(0, 0));
        assertFalse(RaumRegel.erlaubt(mein, START - 200, START));
        assertFalse(RaumRegel.erlaubt(mein, START, START + 500));
    }

    @Test
    void theRoomCellIsThirtyTwoBlocksAroundTheCentre() {
        List<Integer> mein = List.of(platz(2, 3));
        double mx = START + 3 * RAUM;
        double mz = START + 2 * RAUM;
        assertTrue(RaumRegel.erlaubt(mein, mx - 15, mz + 15), "corner of the room");
        assertTrue(RaumRegel.erlaubt(mein, mx + 15, mz - 15), "other corner");
        assertFalse(RaumRegel.erlaubt(mein, mx + 17, mz), "already in the neighboring room");
    }
}
