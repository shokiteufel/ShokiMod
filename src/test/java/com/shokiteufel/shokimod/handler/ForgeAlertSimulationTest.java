package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.ForgeTracker.Meldeart;
import com.shokiteufel.shokimod.handler.ForgeTracker.Meldung;
import com.shokiteufel.shokimod.handler.ForgeWindowParser.Entry;
import com.shokiteufel.shokimod.handler.ForgeWindowParser.Kind;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The Forge alarm over a whole run (29.11.2026, the user's report: "the Forge alert doesn't work, but the time seems to work correctly"): an item is
 * put in, time runs in small steps, the tab list shows it the way Hypixel does (minutes, under a minute seconds, at the end "Ready!"), and {@code faellige}
 * is asked at the pace of the game - exactly like {@code ForgeAlert}. What is counted is how often what gets reported: once "almost done", once "done".
 */
class ForgeAlertSimulationTest {

    private static final long SEC = 1_000L;
    private static final long MIN = 60_000L;
    private static final long T0 = 1_000_000_000_000L;
    /** Every ten ticks, like ForgeAlert */
    private static final long STEP = 500L;

    @BeforeEach
    void frischeConfig() {
        ModConfig.INSTANCE = new ModConfig();
        ModConfig.INSTANCE.mining.forge.enabled = true;
        ModConfig.INSTANCE.mining.forge.alert = true;
        ForgeTracker.speichern = () -> {
        };
        ForgeTracker.forget();
        ForgeTracker.windowClosed();
    }

    private static Entry running(int n, String item, long ms) {
        return new Entry(n, Kind.RUNNING, item, ms, "");
    }

    /** This is how the tab shows the remaining time: minutes rounded up, under a minute seconds rounded up, at the end "Ready!" */
    private static String tabText(long rest) {
        if (rest <= 0L) return "Ready!";
        if (rest < MIN) return ((rest + SEC - 1) / SEC) + "s";
        return ((rest + MIN - 1) / MIN) + "m";
    }

    private static void tab(long now, String text) {
        List<String> lines = new ArrayList<>();
        lines.add("Forges:");
        lines.add("1) Refined Diamond: " + text);
        ForgeTracker.processSlots(ForgeTab.parse(lines), now);
    }

    /** Counts the messages over the run: {almost, done} */
    private static int[] run(long from, long to, long finishAt, boolean tabShows) {
        int soon = 0;
        int ready = 0;
        for (long now = from; now <= to; now += STEP) {
            if (tabShows) {
                // The tab delivers its line when the display changes; otherwise the sign of life
                tab(now, tabText(finishAt - now));
                ForgeTracker.lebenszeichen(now);
            }
            for (Meldung m : ForgeTracker.faellige(now)) {
                if (m.art() == Meldeart.GLEICH) soon++;
                else ready++;
            }
        }
        return new int[] {soon, ready};
    }

    @Test
    void windowThenTabInTheMinesWarnsOnceAndSaysReadyOnce() {
        long finishAt = T0 + 5 * MIN;
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 5 * MIN)), true, T0);
        int[] n = run(T0 + STEP, finishAt + 30 * SEC, finishAt, true);
        assertEquals(1, n[0], "once almost done");
        assertEquals(1, n[1], "once done");
    }

    @Test
    void windowThenLeavingTheMinesWarnsOnceAndSaysReadyOnce() {
        long finishAt = T0 + 5 * MIN;
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 5 * MIN)), true, T0);
        int[] n = run(T0 + STEP, finishAt + 30 * SEC, finishAt, false);
        assertEquals(1, n[0], "once almost done");
        assertEquals(1, n[1], "once done");
    }

    @Test
    void tabOnlyInTheMinesWarnsOnceAndSaysReadyOnce() {
        long finishAt = T0 + 5 * MIN;
        tab(T0, tabText(5 * MIN));
        int[] n = run(T0 + STEP, finishAt + 30 * SEC, finishAt, true);
        assertEquals(1, n[0], "once almost done");
        assertEquals(1, n[1], "once done");
    }

    @Test
    void tabOnlyThenLeavingTheMinesWarnsOnceAndSaysReadyOnce() {
        long finishAt = T0 + 5 * MIN;
        tab(T0, tabText(5 * MIN));
        // One minute in the tab, then away from the mines: only the remembered time now
        int[] first = run(T0 + STEP, T0 + MIN, finishAt, true);
        int[] second = run(T0 + MIN + STEP, finishAt + 30 * SEC, finishAt, false);
        assertEquals(1, first[0] + second[0], "once almost done");
        assertEquals(1, first[1] + second[1], "once done");
    }

    @Test
    void aSecondPieceInTheSameSlotAfterCollectingAlertsAgain() {
        long finishAt = T0 + 3 * MIN;
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 3 * MIN)), true, T0);
        int[] first = run(T0 + STEP, finishAt + 20 * SEC, finishAt, true);
        assertEquals(1, first[0]);
        assertEquals(1, first[1]);

        // Collected (the window shows the slot empty) and the same thing put in again
        long t1 = finishAt + 40 * SEC;
        ForgeTracker.processWindow(List.of(new Entry(1, Kind.NONE, "", 0L, "")), true, t1);
        ForgeTracker.windowClosed();
        long second = t1 + 3 * MIN;
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 3 * MIN)), true, t1 + SEC);
        int[] again = run(t1 + SEC + STEP, second + 30 * SEC, second + SEC, true);
        assertEquals(1, again[0], "the second item warns again");
        assertEquals(1, again[1], "and reports done again");
    }

    @Test
    void aSecondPieceOfTheSameItemInsertedWithoutTheModSeeingTheSlotEmptyAlertsAgain() {
        long finishAt = T0 + 3 * MIN;
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 3 * MIN)), true, T0);
        int[] first = run(T0 + STEP, finishAt + 20 * SEC, finishAt, true);
        assertEquals(1, first[1]);

        // The window is only opened again when the next item is already running: the slot was never seen "empty"
        long t1 = finishAt + 5 * MIN;
        // The window was closed and opens again (windowClosed): without this the mod would take two identical remaining times in a row for the same description
        ForgeTracker.windowClosed();
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 3 * MIN)), true, t1);
        int[] again = run(t1 + STEP, t1 + 3 * MIN + 30 * SEC, t1 + 3 * MIN, false);
        assertEquals(1, again[0], "the new item warns");
        assertEquals(1, again[1], "and reports done");
    }

    @Test
    void aReadyPieceSeenFirstInTheTabAfterWalkingIntoTheMinesIsNotAnnouncedAgain() {
        long finishAt = T0 + 3 * MIN;
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 3 * MIN)), true, T0);
        // Away from the mines, the item finishes, the message comes via the remembered time
        int[] away = run(T0 + STEP, finishAt + 20 * SEC, finishAt, false);
        assertEquals(1, away[1]);
        // Back in the mines: the tab shows "Ready!" - that has already been reported
        int[] back = run(finishAt + MIN, finishAt + MIN + 20 * SEC, finishAt, true);
        assertEquals(0, back[0] + back[1]);
    }
}
