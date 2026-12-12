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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Forge > Alert gap (30.11.2026, requested by the user: "the alert should only be able to appear once every 20 seconds, so that you don't get the alert 7x in a row when everything
 * is finishing one after another"): the gap between two messages, and that what comes due during the waiting time is not lost but arrives together.
 */
class ForgeAlertGapTest {

    private static final long SEC = 1_000L;
    private static final long T0 = 1_000_000_000_000L;
    private static final long STEP = 500L;

    @BeforeEach
    void freshState() {
        ModConfig.INSTANCE = new ModConfig();
        ModConfig.INSTANCE.mining.forge.enabled = true;
        ModConfig.INSTANCE.mining.forge.alert = true;
        ModConfig.INSTANCE.mining.forge.alertEarly = false;
        ForgeTracker.speichern = () -> {
        };
        ForgeTracker.forget();
        ForgeTracker.windowClosed();
        ForgeAlert.resetGapForTests();
    }

    /** Seven slots, each finishing two seconds after the one before, the first after one minute */
    private static void sevenSlotsOneAfterTheOther() {
        List<Entry> entries = new ArrayList<>();
        for (int n = 1; n <= 7; n++) entries.add(new Entry(n, Kind.RUNNING, "Refined Diamond", 60 * SEC + (n - 1) * 2 * SEC, ""));
        ForgeTracker.processWindow(entries, true, T0);
    }

    private record Alert(long at, List<Meldung> list) {
    }

    /** Asks at the pace of the game (every half second) and collects what gets reported */
    private static List<Alert> run(long from, long to) {
        List<Alert> out = new ArrayList<>();
        for (long now = from; now <= to; now += STEP) {
            List<Meldung> due = ForgeAlert.dueNow(now);
            if (!due.isEmpty()) out.add(new Alert(now, due));
        }
        return out;
    }

    private static int messages(List<Alert> alerts) {
        int n = 0;
        for (Alert a : alerts) n += a.list().size();
        return n;
    }

    // ------------------------------------------------------------------ the gap

    @Test
    void theGapDefaultsToTwentySeconds() {
        assertEquals(20, new ModConfig().mining.forge.alertGapSeconds);
        assertEquals(20_000L, ForgeAlert.gapMillis(new ModConfig().mining.forge));
    }

    @Test
    void theGapStaysBetweenZeroAndTwoMinutes() {
        ModConfig.ForgeCategory c = new ModConfig().mining.forge;
        c.alertGapSeconds = -5;
        assertEquals(0L, ForgeAlert.gapMillis(c));
        c.alertGapSeconds = 0;
        assertEquals(0L, ForgeAlert.gapMillis(c));
        c.alertGapSeconds = 45;
        assertEquals(45_000L, ForgeAlert.gapMillis(c));
        c.alertGapSeconds = 5000;
        assertEquals(120_000L, ForgeAlert.gapMillis(c));
    }

    @Test
    void theGapIsOverWhenNothingWasShownYetOrNoGapIsSet() {
        assertTrue(ForgeAlert.gapOver(T0, 0L, 20_000L), "never reported yet");
        assertTrue(ForgeAlert.gapOver(T0, T0 - 1, 0L), "without a gap");
    }

    @Test
    void theGapIsOverExactlyWhenItHasPassed() {
        assertFalse(ForgeAlert.gapOver(T0 + 19_999L, T0, 20_000L));
        assertTrue(ForgeAlert.gapOver(T0 + 20_000L, T0, 20_000L));
        assertTrue(ForgeAlert.gapOver(T0 + 60_000L, T0, 20_000L));
    }

    @Test
    void aClockSetBackDoesNotMakeYouWaitForeverForTheGap() {
        assertTrue(ForgeAlert.gapOver(T0 - 5_000L, T0, 20_000L));
    }

    // ------------------------------------------------------------------ seven slots one after another

    @Test
    void sevenSlotsFinishingOneAfterTheOtherGiveTwoAlertsNotSeven() {
        sevenSlotsOneAfterTheOther();
        List<Alert> alerts = run(T0, T0 + 120 * SEC);
        assertEquals(2, alerts.size(), "with a 20 second gap: the first one, and the rest together");
        assertEquals(T0 + 60 * SEC, alerts.get(0).at(), "the first one, as soon as the first slot is done");
        assertEquals(1, alerts.get(0).list().size());
        assertEquals(T0 + 80 * SEC, alerts.get(1).at(), "the rest, as soon as the gap is over");
        assertEquals(6, alerts.get(1).list().size());
    }

    @Test
    void nothingIsLostWhileTheGapHoldsBack() {
        sevenSlotsOneAfterTheOther();
        List<Alert> alerts = run(T0, T0 + 120 * SEC);
        assertEquals(7, messages(alerts), "all seven slots are reported, only together");
        for (Alert a : alerts) for (Meldung m : a.list()) assertEquals(Meldeart.FERTIG, m.art());
    }

    @Test
    void theHeldBackSlotsComeAsOneBanner() {
        sevenSlotsOneAfterTheOther();
        List<Alert> alerts = run(T0, T0 + 120 * SEC);
        assertEquals("Forge: 6 slots are ready!", ForgeAlert.text(alerts.get(1).list()));
    }

    @Test
    void withoutAGapEverySlotHasItsOwnAlertAsBefore() {
        ModConfig.INSTANCE.mining.forge.alertGapSeconds = 0;
        sevenSlotsOneAfterTheOther();
        List<Alert> alerts = run(T0, T0 + 120 * SEC);
        assertEquals(7, alerts.size());
        assertEquals(7, messages(alerts));
    }

    @Test
    void theGapStartsAgainAfterEveryAlert() {
        // Three slots, each 30 seconds after the one before: each lies outside the gap, so each arrives individually
        List<Entry> entries = new ArrayList<>();
        for (int n = 1; n <= 3; n++) entries.add(new Entry(n, Kind.RUNNING, "Refined Diamond", 60 * SEC + (n - 1) * 30 * SEC, ""));
        ForgeTracker.processWindow(entries, true, T0);
        List<Alert> alerts = run(T0, T0 + 180 * SEC);
        assertEquals(3, alerts.size());
        assertEquals(T0 + 60 * SEC, alerts.get(0).at());
        assertEquals(T0 + 90 * SEC, alerts.get(1).at());
        assertEquals(T0 + 120 * SEC, alerts.get(2).at());
    }

    @Test
    void aLongerGapHoldsBackLonger() {
        ModConfig.INSTANCE.mining.forge.alertGapSeconds = 60;
        sevenSlotsOneAfterTheOther();
        List<Alert> alerts = run(T0, T0 + 200 * SEC);
        assertEquals(2, alerts.size());
        assertEquals(T0 + 120 * SEC, alerts.get(1).at(), "60 seconds after the first");
        assertEquals(6, alerts.get(1).list().size());
    }

    @Test
    void theEarlyWarningsAreGroupedByTheGapToo() {
        ModConfig.INSTANCE.mining.forge.alertEarly = true;
        ModConfig.INSTANCE.mining.forge.alertBeforeSeconds = 30;
        sevenSlotsOneAfterTheOther();
        List<Alert> alerts = run(T0, T0 + 140 * SEC);
        // The advance warnings come 30 seconds before each end; with a 20 second gap there is no more than one message per 20 seconds
        for (int i = 1; i < alerts.size(); i++) {
            assertTrue(alerts.get(i).at() - alerts.get(i - 1).at() >= 20 * SEC, "gap between message " + (i - 1) + " and " + i);
        }
        assertTrue(alerts.size() < 7 * 2, "fewer than one message per advance warning and per end");
    }

    @Test
    void aCheckThatFindsNothingDoesNotStartTheGap() {
        // Nothing due: dueNow returns nothing and sets no gap - the first slot reports in the first tick after its end
        assertTrue(ForgeAlert.dueNow(T0).isEmpty());
        sevenSlotsOneAfterTheOther();
        List<Alert> alerts = run(T0 + 1, T0 + 61 * SEC);
        assertEquals(T0 + 60 * SEC + 1, alerts.get(0).at(), "the first one arrives in the first tick after the end, without waiting");
    }
}
