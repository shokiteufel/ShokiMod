package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.ForgeTracker.Meldeart;
import com.shokiteufel.shokimod.handler.ForgeTracker.Meldung;
import com.shokiteufel.shokimod.handler.ForgeTracker.Row;
import com.shokiteufel.shokimod.handler.ForgeWindowParser.Entry;
import com.shokiteufel.shokimod.handler.ForgeWindowParser.Kind;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The forge memory with the exact time from the window "The Forge" (28.11.2026): the end is fixed to the second, the tab list (rounded up)
 * changes it only when it no longer fits (farming, new item), and an empty slot in the window means: collected.
 */
class ForgeWindowTrackerTest {

    private static final long MIN = 60_000L;
    private static final long T0 = 1_000_000_000_000L;
    /** 2h 20m 24s - the time from the recording of 09.11., when the tab showed "2h" */
    private static final long R = 2 * 60 * MIN + 20 * MIN + 24_000L;

    private int gespeichert;

    @BeforeEach
    void frischeConfig() {
        ModConfig.INSTANCE = new ModConfig();
        gespeichert = 0;
        ForgeTracker.speichern = () -> gespeichert++;
        ForgeTracker.forget();
        ForgeTracker.windowClosed();
        gespeichert = 0;
    }

    private static Entry running(int n, String item, long ms) {
        return new Entry(n, Kind.RUNNING, item, ms, "");
    }

    private static Entry ready(int n, String item) {
        return new Entry(n, Kind.READY, item, 0L, "");
    }

    private static Entry none(int n) {
        return new Entry(n, Kind.NONE, "", 0L, "");
    }

    private static void fenster(long now, Entry... entries) {
        ForgeTracker.processWindow(List.of(entries), true, now);
    }

    private static void tab(long now, String... zeilen) {
        List<String> lines = new java.util.ArrayList<>();
        lines.add("Forges:");
        lines.addAll(List.of(zeilen));
        ForgeTracker.processSlots(ForgeTab.parse(lines), now);
    }

    private static ModConfig.ForgeSlot slot(int number) {
        return ModConfig.INSTANCE.mining.forge.slotData.get(number - 1);
    }

    @Test
    void theWindowSetsTheEndToTheSecond() {
        fenster(T0, running(1, "Refined Diamond", R));
        assertEquals(R, ForgeTracker.rows(T0).get(0).remainingMs());
        assertEquals(R - MIN, ForgeTracker.rows(T0 + MIN).get(0).remainingMs(), "counting down in real time, without pace and without guessing");
        assertTrue(slot(1).exact);
    }

    @Test
    void theTabNoLongerMovesAnEndTheWindowHasSet() {
        fenster(T0, running(1, "Refined Diamond", R));
        // One minute later the tab shows "2h" (from 2 hours on it rounds down): previously this became the middle of the range, 2h 30m
        tab(T0 + MIN, "1) Refined Diamond: 2h");
        assertEquals(R - MIN, ForgeTracker.rows(T0 + MIN).get(0).remainingMs());
        assertEquals(1, ForgeTracker.rows(T0 + MIN).size());
    }

    @Test
    void aShorterTimeInTheTabBecauseOfGhostFarmingIsTakenOver() {
        // Requested by the user (25.12.): with the widget active the box follows the tab
        fenster(T0, running(1, "Refined Diamond", R));
        tab(T0 + MIN, "1) Refined Diamond: 1h 30m");
        assertEquals(90 * MIN, ForgeTracker.rows(T0 + MIN).get(0).remainingMs());
        assertFalse(slot(1).exact);
    }

    @Test
    void theRoundedTabTimeAroundTheExactEndKeepsIt() {
        fenster(T0, running(1, "Refined Diamond", 30 * MIN + 24_000L));
        // 29m 24s left, the tab rounds up to the minute
        tab(T0 + MIN, "1) Refined Diamond: 30m");
        assertEquals(29 * MIN + 24_000L, ForgeTracker.rows(T0 + MIN).get(0).remainingMs());
        assertTrue(slot(1).exact);
    }

    @Test
    void aNewPieceInTheTabIsNoLongerTheOneFromTheWindow() {
        fenster(T0, running(1, "Refined Diamond", 10 * MIN));
        // A new item that did not go through the window: the tab says eight hours
        tab(T0 + MIN, "1) Refined Diamond: 8h");
        assertTrue(ForgeTracker.rows(T0 + MIN).get(0).remainingMs() > 7 * 60 * MIN, "the estimate from the tab applies again");
        assertFalse(slot(1).exact);
    }

    @Test
    void anotherItemInTheTabIsNotTheOneFromTheWindow() {
        fenster(T0, running(1, "Refined Diamond", R));
        tab(T0 + MIN, "1) Refined Mithril: 1h");
        assertEquals("Refined Mithril", ForgeTracker.rows(T0 + MIN).get(0).item());
        assertFalse(slot(1).exact);
    }

    @Test
    void theNameFromTheTabStaysWhenTheWindowWritesItDifferently() {
        tab(T0, "1) Refined Diamond: 2h");
        fenster(T0 + MIN, running(1, "Refined Diamond x2", R));
        assertEquals("Refined Diamond", ForgeTracker.rows(T0 + MIN).get(0).item(), "the same item: no change, no new message");
    }

    @Test
    void readingTheSameWindowAgainDoesNotLetTheEndDrift() {
        fenster(T0, running(1, "Refined Diamond", R));
        int nachErstem = gespeichert;
        // The description was not rewritten: the same remaining time ten seconds later. If one now calculated + R, the end would be ten seconds too late
        fenster(T0 + 10_000L, running(1, "Refined Diamond", R));
        assertEquals(R - 10_000L, ForgeTracker.rows(T0 + 10_000L).get(0).remainingMs());
        assertEquals(nachErstem, gespeichert, "nothing changed: nothing written to disk");
    }

    @Test
    void aWindowThatCountsDownKeepsTheEndSteady() {
        fenster(T0, running(1, "Refined Diamond", R));
        int nachErstem = gespeichert;
        // The description is rewritten continuously: one second later, one second less - the same end
        fenster(T0 + 1_000L, running(1, "Refined Diamond", R - 1_000L));
        assertEquals(R - 1_000L, ForgeTracker.rows(T0 + 1_000L).get(0).remainingMs());
        assertEquals(nachErstem, gespeichert);
    }

    @Test
    void aFreshOpeningTakesTheNewTimeEvenIfItIsMuchShorter() {
        fenster(T0, running(1, "Refined Diamond", R));
        ForgeTracker.windowClosed();
        // In between the time was shortened (for example by farming): the window is the truth
        fenster(T0 + 5 * MIN, running(1, "Refined Diamond", R - 30 * MIN));
        assertEquals(R - 30 * MIN, ForgeTracker.rows(T0 + 5 * MIN).get(0).remainingMs());
    }

    @Test
    void aReadyPieceInTheWindowIsReadyAndNeedsNoAlert() {
        fenster(T0, running(1, "Refined Diamond", 5 * MIN));
        ForgeTracker.windowClosed();
        fenster(T0 + 6 * MIN, ready(1, "Refined Diamond"));
        Row row = ForgeTracker.rows(T0 + 6 * MIN).get(0);
        assertTrue(row.ready());
        // Whoever stands in front of the item sees it
        assertTrue(ForgeTracker.faellige(T0 + 6 * MIN).isEmpty());
    }

    @Test
    void anEmptySlotInTheWindowMeansCollected() {
        fenster(T0, running(1, "Refined Diamond", R));
        ForgeTracker.windowClosed();
        fenster(T0 + MIN, none(1));
        assertTrue(ForgeTracker.rows(T0 + MIN).get(0).empty(), "collected: the box no longer shows a running item");
        assertFalse(slot(1).exact);
        assertTrue(ForgeTracker.faellige(T0 + R + MIN).isEmpty(), "and it no longer reports either");
    }

    @Test
    void anEmptySlotInTheWindowDoesNotInventSlots() {
        // Whether an empty slot is locked, the window does not say here: a slot never seen stays as it is
        fenster(T0, none(3), none(4));
        assertTrue(ForgeTracker.rows(T0).isEmpty());
        assertEquals(0, gespeichert);
    }

    @Test
    void aLockedSlotFromTheTabIsNotWokenUpByTheWindow() {
        tab(T0, "3) LOCKED");
        fenster(T0 + MIN, none(3));
        assertEquals(ForgeTracker.LOCKED, slot(3).state);
    }

    @Test
    void aWindowThatIsNotFilledYetChangesNothing() {
        fenster(T0, running(1, "Refined Diamond", R));
        ForgeTracker.windowClosed();
        // Just opened: the server has not delivered the slots yet, everything looks empty
        ForgeTracker.processWindow(List.of(none(1)), false, T0 + MIN);
        assertEquals(ForgeTracker.BUSY, slot(1).state);
        assertEquals(R - MIN, ForgeTracker.rows(T0 + MIN).get(0).remainingMs());
    }

    @Test
    void theEarlyWarningComesAtTheExactTime() {
        cfg().alertEarly = true;
        cfg().alertBeforeSeconds = 60;
        fenster(T0, running(1, "Refined Diamond", 10 * MIN));
        assertTrue(ForgeTracker.faellige(T0 + 8 * MIN).isEmpty(), "two more minutes");
        assertTrue(ForgeTracker.faellige(T0 + 9 * MIN - 1_000L).isEmpty(), "61 Sekunden");
        List<Meldung> soon = ForgeTracker.faellige(T0 + 9 * MIN);
        assertEquals(1, soon.size(), "exactly 60 seconds before the end");
        assertEquals(Meldeart.GLEICH, soon.get(0).art());
        assertEquals(60_000L, soon.get(0).restMs());
        assertTrue(ForgeTracker.faellige(T0 + 9 * MIN + 1_000L).isEmpty(), "only once");
    }

    @Test
    void aMuchLaterEndFromTheWindowRearmsTheWarning() {
        cfg().alertEarly = true;
        cfg().alertBeforeSeconds = 60;
        fenster(T0, running(1, "Refined Diamond", 10 * MIN));
        assertEquals(1, ForgeTracker.faellige(T0 + 9 * MIN).size());
        ForgeTracker.windowClosed();
        // The same item put in again (the slot had been collected and filled): an end far behind the old one is a new item
        fenster(T0 + 9 * MIN + 30_000L, running(1, "Refined Diamond", 30 * MIN));
        assertTrue(ForgeTracker.faellige(T0 + 9 * MIN + 31_000L).isEmpty());
        assertEquals(1, ForgeTracker.faellige(T0 + 9 * MIN + 30_000L + 29 * MIN).size(), "the warning is armed again");
    }

    @Test
    void theExactEndIsSavedWithTheSlot() {
        fenster(T0, running(2, "Refined Mithril", 3 * 60 * MIN));
        ModConfig.ForgeSlot s = slot(2);
        assertEquals(ForgeTracker.BUSY, s.state);
        assertEquals("Refined Mithril", s.item);
        assertEquals(T0 + 3 * 60 * MIN, s.finishAt);
        assertTrue(s.exact, "saved: after a restart the exact end still applies");
        assertEquals(1, gespeichert);
    }

    @Test
    void forgettingTheTimesClearsTheExactMark() {
        fenster(T0, running(1, "Refined Diamond", R));
        ForgeTracker.forget();
        assertFalse(slot(1).exact);
        assertEquals("", slot(1).state);
    }

    private static ModConfig.ForgeCategory cfg() {
        return ModConfig.INSTANCE.mining.forge;
    }
}
