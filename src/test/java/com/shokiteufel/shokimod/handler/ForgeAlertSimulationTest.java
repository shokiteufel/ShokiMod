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
 * Der Forge-Alarm ueber einen ganzen Ablauf (29.11.2026, Meldung des Users: "der Alert Forge klappt nicht, aber die Zeit scheint richtig zu funktionieren"): Ein Stueck wird
 * eingelegt, die Zeit laeuft in kleinen Schritten, die Tab-Liste zeigt sie so, wie Hypixel es tut (Minuten, unter einer Minute Sekunden, am Ende "Ready!"), und {@code faellige}
 * wird im Takt des Spiels gefragt - genau wie {@code ForgeAlert}. Gezaehlt wird, wie oft was gemeldet wird: einmal "gleich fertig", einmal "fertig".
 */
class ForgeAlertSimulationTest {

    private static final long SEC = 1_000L;
    private static final long MIN = 60_000L;
    private static final long T0 = 1_000_000_000_000L;
    /** Alle zehn Ticks, wie ForgeAlert */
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

    /** So zeigt der Tab die Restzeit: Minuten aufgerundet, unter einer Minute Sekunden aufgerundet, am Ende "Ready!" */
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

    /** Zaehlt die Meldungen ueber den Ablauf: {gleich, fertig} */
    private static int[] run(long from, long to, long finishAt, boolean tabShows) {
        int soon = 0;
        int ready = 0;
        for (long now = from; now <= to; now += STEP) {
            if (tabShows) {
                // Der Tab liefert seine Zeile, wenn sich die Anzeige aendert; sonst das Lebenszeichen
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
        assertEquals(1, n[0], "einmal gleich fertig");
        assertEquals(1, n[1], "einmal fertig");
    }

    @Test
    void windowThenLeavingTheMinesWarnsOnceAndSaysReadyOnce() {
        long finishAt = T0 + 5 * MIN;
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 5 * MIN)), true, T0);
        int[] n = run(T0 + STEP, finishAt + 30 * SEC, finishAt, false);
        assertEquals(1, n[0], "einmal gleich fertig");
        assertEquals(1, n[1], "einmal fertig");
    }

    @Test
    void tabOnlyInTheMinesWarnsOnceAndSaysReadyOnce() {
        long finishAt = T0 + 5 * MIN;
        tab(T0, tabText(5 * MIN));
        int[] n = run(T0 + STEP, finishAt + 30 * SEC, finishAt, true);
        assertEquals(1, n[0], "einmal gleich fertig");
        assertEquals(1, n[1], "einmal fertig");
    }

    @Test
    void tabOnlyThenLeavingTheMinesWarnsOnceAndSaysReadyOnce() {
        long finishAt = T0 + 5 * MIN;
        tab(T0, tabText(5 * MIN));
        // Eine Minute im Tab, dann weg aus den Minen: nur noch die gemerkte Zeit
        int[] first = run(T0 + STEP, T0 + MIN, finishAt, true);
        int[] second = run(T0 + MIN + STEP, finishAt + 30 * SEC, finishAt, false);
        assertEquals(1, first[0] + second[0], "einmal gleich fertig");
        assertEquals(1, first[1] + second[1], "einmal fertig");
    }

    @Test
    void aSecondPieceInTheSameSlotAfterCollectingAlertsAgain() {
        long finishAt = T0 + 3 * MIN;
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 3 * MIN)), true, T0);
        int[] first = run(T0 + STEP, finishAt + 20 * SEC, finishAt, true);
        assertEquals(1, first[0]);
        assertEquals(1, first[1]);

        // Abgeholt (das Fenster zeigt den Platz leer) und dasselbe wieder eingelegt
        long t1 = finishAt + 40 * SEC;
        ForgeTracker.processWindow(List.of(new Entry(1, Kind.NONE, "", 0L, "")), true, t1);
        ForgeTracker.windowClosed();
        long second = t1 + 3 * MIN;
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 3 * MIN)), true, t1 + SEC);
        int[] again = run(t1 + SEC + STEP, second + 30 * SEC, second + SEC, true);
        assertEquals(1, again[0], "das zweite Stueck warnt wieder");
        assertEquals(1, again[1], "und meldet wieder fertig");
    }

    @Test
    void aSecondPieceOfTheSameItemInsertedWithoutTheModSeeingTheSlotEmptyAlertsAgain() {
        long finishAt = T0 + 3 * MIN;
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 3 * MIN)), true, T0);
        int[] first = run(T0 + STEP, finishAt + 20 * SEC, finishAt, true);
        assertEquals(1, first[1]);

        // Das Fenster wird erst wieder geoeffnet, wenn das naechste Stueck schon laeuft: Der Platz war nie "leer" zu sehen
        long t1 = finishAt + 5 * MIN;
        // Das Fenster war zu und geht wieder auf (windowClosed): Ohne das hielte die Mod zwei gleiche Restzeiten nacheinander fuer dieselbe Beschreibung
        ForgeTracker.windowClosed();
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 3 * MIN)), true, t1);
        int[] again = run(t1 + STEP, t1 + 3 * MIN + 30 * SEC, t1 + 3 * MIN, false);
        assertEquals(1, again[0], "das neue Stueck warnt");
        assertEquals(1, again[1], "und meldet fertig");
    }

    @Test
    void aReadyPieceSeenFirstInTheTabAfterWalkingIntoTheMinesIsNotAnnouncedAgain() {
        long finishAt = T0 + 3 * MIN;
        ForgeTracker.processWindow(List.of(running(1, "Refined Diamond", 3 * MIN)), true, T0);
        // Weg aus den Minen, das Stueck wird fertig, die Meldung kommt ueber die gemerkte Zeit
        int[] away = run(T0 + STEP, finishAt + 20 * SEC, finishAt, false);
        assertEquals(1, away[1]);
        // Zurueck in den Minen: Der Tab zeigt "Ready!" - das ist schon gemeldet
        int[] back = run(finishAt + MIN, finishAt + MIN + 20 * SEC, finishAt, true);
        assertEquals(0, back[0] + back[1]);
    }
}
