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
 * Forge > Alert gap (30.11.2026, Wunsch des Users: "der Alert soll nur 1x alle 20 Sekunden auftauchen koennen, damit man nicht 7x in Folge den Alert bekommt, wenn alles gerade
 * nacheinander fertig wird"): der Abstand zwischen zwei Meldungen, und dass das, was in der Wartezeit faellig wird, nicht verloren geht, sondern gemeinsam kommt.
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

    /** Sieben Plaetze, jeder zwei Sekunden nach dem davor fertig, der erste nach einer Minute */
    private static void sevenSlotsOneAfterTheOther() {
        List<Entry> entries = new ArrayList<>();
        for (int n = 1; n <= 7; n++) entries.add(new Entry(n, Kind.RUNNING, "Refined Diamond", 60 * SEC + (n - 1) * 2 * SEC, ""));
        ForgeTracker.processWindow(entries, true, T0);
    }

    private record Alert(long at, List<Meldung> list) {
    }

    /** Fragt im Takt des Spiels (alle halbe Sekunde) und sammelt, was gemeldet wird */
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

    // ------------------------------------------------------------------ der Abstand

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
        assertTrue(ForgeAlert.gapOver(T0, 0L, 20_000L), "noch nie gemeldet");
        assertTrue(ForgeAlert.gapOver(T0, T0 - 1, 0L), "ohne Abstand");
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

    // ------------------------------------------------------------------ sieben Plaetze nacheinander

    @Test
    void sevenSlotsFinishingOneAfterTheOtherGiveTwoAlertsNotSeven() {
        sevenSlotsOneAfterTheOther();
        List<Alert> alerts = run(T0, T0 + 120 * SEC);
        assertEquals(2, alerts.size(), "mit 20 Sekunden Abstand: der erste, und die uebrigen gemeinsam");
        assertEquals(T0 + 60 * SEC, alerts.get(0).at(), "der erste, sobald der erste Platz fertig ist");
        assertEquals(1, alerts.get(0).list().size());
        assertEquals(T0 + 80 * SEC, alerts.get(1).at(), "die uebrigen, sobald der Abstand vorbei ist");
        assertEquals(6, alerts.get(1).list().size());
    }

    @Test
    void nothingIsLostWhileTheGapHoldsBack() {
        sevenSlotsOneAfterTheOther();
        List<Alert> alerts = run(T0, T0 + 120 * SEC);
        assertEquals(7, messages(alerts), "alle sieben Plaetze werden gemeldet, nur gemeinsam");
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
        // Drei Plaetze, je 30 Sekunden nach dem davor: jeder liegt ausserhalb des Abstands, also kommt jeder einzeln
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
        assertEquals(T0 + 120 * SEC, alerts.get(1).at(), "60 Sekunden nach dem ersten");
        assertEquals(6, alerts.get(1).list().size());
    }

    @Test
    void theEarlyWarningsAreGroupedByTheGapToo() {
        ModConfig.INSTANCE.mining.forge.alertEarly = true;
        ModConfig.INSTANCE.mining.forge.alertBeforeSeconds = 30;
        sevenSlotsOneAfterTheOther();
        List<Alert> alerts = run(T0, T0 + 140 * SEC);
        // Die Vorwarnungen kommen 30 Sekunden vor jedem Ende; mit 20 Sekunden Abstand kommen nicht mehr als eine Meldung je 20 Sekunden
        for (int i = 1; i < alerts.size(); i++) {
            assertTrue(alerts.get(i).at() - alerts.get(i - 1).at() >= 20 * SEC, "Abstand zwischen Meldung " + (i - 1) + " und " + i);
        }
        assertTrue(alerts.size() < 7 * 2, "weniger als eine Meldung je Vorwarnung und je Ende");
    }

    @Test
    void aCheckThatFindsNothingDoesNotStartTheGap() {
        // Nichts faellig: dueNow gibt nichts zurueck und setzt keinen Abstand - der erste Platz meldet sich im ersten Takt nach seinem Ende
        assertTrue(ForgeAlert.dueNow(T0).isEmpty());
        sevenSlotsOneAfterTheOther();
        List<Alert> alerts = run(T0 + 1, T0 + 61 * SEC);
        assertEquals(T0 + 60 * SEC + 1, alerts.get(0).at(), "der erste kommt im ersten Takt nach dem Ende, ohne zu warten");
    }
}
