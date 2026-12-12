package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Profit Tracker's clock in the Dungeon and in Kuudra (request of the user, 6.12.: "when it is detected that you are in the Dungeon or in Kuudra, the tracker should run so that
 * Money/h with the chests comes out right"): how to tell that you are there, and when the clock runs then. The tick itself needs the game; here are the pure parts.
 */
class ProfitInstanceClockTest {

    private static final long NOW = 1_000_000L;
    private static final long PAUSE_AFTER = 120_000L;

    // ------------------------------------------------------------------ detection via the sidebar

    @Test
    void theCatacombsLineOfTheSidebarIsADungeon() {
        assertTrue(InstanceClock.insideBy(List.of("§eSKYBLOCK", "§712/05/26 §8m12A", " §7⏣ §cThe Catacombs §8(F7)", "§fPurse: §61,000")));
        assertTrue(InstanceClock.insideBy(List.of(" ⏣ The Catacombs (F5)")), "without colour codes");
        assertTrue(InstanceClock.insideBy(List.of(" ⏣ The Catacombs (M7)")), "Master Mode");
        assertTrue(InstanceClock.insideBy(List.of(" ⏣ The Catacombs (E)")), "the entrance");
    }

    @Test
    void theKuudraLineOfTheSidebarIsKuudra() {
        assertTrue(InstanceClock.insideBy(List.of(" §7⏣ §cKuudra's Hollow §8(T5)")));
        assertTrue(InstanceClock.insideBy(List.of(" ⏣ Kuudra's Hollow (T1)")));
        assertTrue(InstanceClock.insideBy(List.of(" ⏣ Kuudra’s Hollow (T2)")), "with the typographic apostrophe");
        assertTrue(InstanceClock.insideBy(List.of(" ⏣ KUUDRA'S HOLLOW (T3)")), "upper or lower case makes no difference");
    }

    @Test
    void otherPlacesAreNeitherOfThem() {
        assertFalse(InstanceClock.insideBy(List.of(" §7⏣ §cDungeon Hub")), "the lobby in front of the dungeon");
        assertFalse(InstanceClock.insideBy(List.of(" §7⏣ §cDragontail")), "Crimson Isle, where the entrance to Kuudra is");
        assertFalse(InstanceClock.insideBy(List.of(" ⏣ Garden", "Purse: 5")));
        assertFalse(InstanceClock.insideBy(List.of("Boss: Kuudra")), "Kuudra alone is not Kuudra's Hollow");
        assertFalse(InstanceClock.insideBy(List.of("")));
    }

    @Test
    void nothingToReadIsNotInside() {
        assertFalse(InstanceClock.insideBy(null));
        assertFalse(InstanceClock.insideBy(List.of()));
        List<String> withNull = new ArrayList<>();
        withNull.add(null);
        assertFalse(InstanceClock.insideBy(withNull));
        withNull.add(" ⏣ The Catacombs (F7)");
        assertTrue(InstanceClock.insideBy(withNull), "an empty line before it spoils nothing");
    }

    // ------------------------------------------------------------------ run clock

    @Test
    void insideTheClockRunsWithoutAnyFindForAsLongAsYouStay() {
        // The last find is ten minutes back, the window is in the background: outside the clock would stand still, in the Dungeon it runs
        long lastActivity = NOW - 600_000L;
        assertFalse(ProfitTracker.clockActive(true, lastActivity, NOW, PAUSE_AFTER, false, false, false));
        assertTrue(ProfitTracker.clockActive(true, lastActivity, NOW, PAUSE_AFTER, false, true, false), "Dungeon or Kuudra: keep running");
        assertTrue(ProfitTracker.clockActive(true, lastActivity, NOW, PAUSE_AFTER, false, true, true));
    }

    @Test
    void outsideTheClockWorksAsBefore() {
        assertTrue(ProfitTracker.clockActive(true, NOW - 10_000L, NOW, PAUSE_AFTER, false, false, true), "shortly after the find, window in front");
        assertTrue(ProfitTracker.clockActive(true, NOW - PAUSE_AFTER, NOW, PAUSE_AFTER, false, false, true), "exactly at the limit");
        assertFalse(ProfitTracker.clockActive(true, NOW - PAUSE_AFTER - 1L, NOW, PAUSE_AFTER, false, false, true), "pause after inactivity");
        assertFalse(ProfitTracker.clockActive(true, NOW - 10_000L, NOW, PAUSE_AFTER, false, false, false), "window in the background");
        assertTrue(ProfitTracker.clockActive(true, NOW - 900_000L, NOW, PAUSE_AFTER, true, false, false), "Pause after 0: no end");
    }

    @Test
    void withoutAClockOrWithoutABeginningNothingRuns() {
        assertFalse(ProfitTracker.clockActive(false, NOW - 1_000L, NOW, PAUSE_AFTER, true, true, true), "neither time nor profit/h shown: no clock, not even in the Dungeon");
        assertFalse(ProfitTracker.clockActive(true, 0L, NOW, PAUSE_AFTER, true, false, true), "no find and no door yet");
        assertFalse(ProfitTracker.clockActive(true, 0L, NOW, PAUSE_AFTER, false, true, true), "the tick sets the start, the rule alone does not");
    }

    // ------------------------------------------------------------------ day clock

    @Test
    void theClockOfTheDayRunsInsideToo() {
        assertTrue(ProfitTracker.dayClockActive(true, 0L, NOW, false), "in the Dungeon even without a find and with the window in the background");
        assertTrue(ProfitTracker.dayClockActive(false, NOW - 10_000L, NOW, true), "as before: up to thirty seconds after the find");
        assertFalse(ProfitTracker.dayClockActive(false, NOW - 31_000L, NOW, true));
        assertFalse(ProfitTracker.dayClockActive(false, NOW - 10_000L, NOW, false), "window in the background");
        assertFalse(ProfitTracker.dayClockActive(false, 0L, NOW, true), "no find yet");
    }
}
