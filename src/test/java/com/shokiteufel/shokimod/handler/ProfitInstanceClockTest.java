package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Die Uhr des Profit Trackers im Dungeon und in Kuudra (Wunsch des Users, 6.12.: "wenn erkannt wird das man im Dungeon oder in Kuudra soll der Tracker laufen damit es mit dem
 * Money/h mit den Kisten richtig passt"): woran man erkennt, dass man dort steht, und wann die Uhr dann laeuft. Der Tick selbst braucht das Spiel; hier stehen die reinen Teile.
 */
class ProfitInstanceClockTest {

    private static final long NOW = 1_000_000L;
    private static final long PAUSE_AFTER = 120_000L;

    // ------------------------------------------------------------------ Erkennung an der Seitenleiste

    @Test
    void theCatacombsLineOfTheSidebarIsADungeon() {
        assertTrue(InstanceClock.insideBy(List.of("§eSKYBLOCK", "§712/05/26 §8m12A", " §7⏣ §cThe Catacombs §8(F7)", "§fPurse: §61,000")));
        assertTrue(InstanceClock.insideBy(List.of(" ⏣ The Catacombs (F5)")), "ohne Farbcodes");
        assertTrue(InstanceClock.insideBy(List.of(" ⏣ The Catacombs (M7)")), "Master Mode");
        assertTrue(InstanceClock.insideBy(List.of(" ⏣ The Catacombs (E)")), "der Eingang");
    }

    @Test
    void theKuudraLineOfTheSidebarIsKuudra() {
        assertTrue(InstanceClock.insideBy(List.of(" §7⏣ §cKuudra's Hollow §8(T5)")));
        assertTrue(InstanceClock.insideBy(List.of(" ⏣ Kuudra's Hollow (T1)")));
        assertTrue(InstanceClock.insideBy(List.of(" ⏣ Kuudra’s Hollow (T2)")), "mit dem typographischen Hochkomma");
        assertTrue(InstanceClock.insideBy(List.of(" ⏣ KUUDRA'S HOLLOW (T3)")), "gleich wie gross geschrieben");
    }

    @Test
    void otherPlacesAreNeitherOfThem() {
        assertFalse(InstanceClock.insideBy(List.of(" §7⏣ §cDungeon Hub")), "die Lobby vor dem Dungeon");
        assertFalse(InstanceClock.insideBy(List.of(" §7⏣ §cDragontail")), "Crimson Isle, wo der Eingang nach Kuudra liegt");
        assertFalse(InstanceClock.insideBy(List.of(" ⏣ Garden", "Purse: 5")));
        assertFalse(InstanceClock.insideBy(List.of("Boss: Kuudra")), "Kuudra allein ist nicht Kuudra's Hollow");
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
        assertTrue(InstanceClock.insideBy(withNull), "eine leere Zeile davor verdirbt nichts");
    }

    // ------------------------------------------------------------------ Uhr des Laufs

    @Test
    void insideTheClockRunsWithoutAnyFindForAsLongAsYouStay() {
        // Der letzte Fund liegt zehn Minuten zurueck, das Fenster liegt hinten: ausserhalb stuende die Uhr, im Dungeon laeuft sie
        long lastActivity = NOW - 600_000L;
        assertFalse(ProfitTracker.clockActive(true, lastActivity, NOW, PAUSE_AFTER, false, false, false));
        assertTrue(ProfitTracker.clockActive(true, lastActivity, NOW, PAUSE_AFTER, false, true, false), "Dungeon oder Kuudra: durchlaufen");
        assertTrue(ProfitTracker.clockActive(true, lastActivity, NOW, PAUSE_AFTER, false, true, true));
    }

    @Test
    void outsideTheClockWorksAsBefore() {
        assertTrue(ProfitTracker.clockActive(true, NOW - 10_000L, NOW, PAUSE_AFTER, false, false, true), "kurz nach dem Fund, Fenster vorn");
        assertTrue(ProfitTracker.clockActive(true, NOW - PAUSE_AFTER, NOW, PAUSE_AFTER, false, false, true), "genau an der Grenze");
        assertFalse(ProfitTracker.clockActive(true, NOW - PAUSE_AFTER - 1L, NOW, PAUSE_AFTER, false, false, true), "Pause nach Untaetigkeit");
        assertFalse(ProfitTracker.clockActive(true, NOW - 10_000L, NOW, PAUSE_AFTER, false, false, false), "Fenster im Hintergrund");
        assertTrue(ProfitTracker.clockActive(true, NOW - 900_000L, NOW, PAUSE_AFTER, true, false, false), "Pause after 0: ohne Ende");
    }

    @Test
    void withoutAClockOrWithoutABeginningNothingRuns() {
        assertFalse(ProfitTracker.clockActive(false, NOW - 1_000L, NOW, PAUSE_AFTER, true, true, true), "weder Zeit noch Profit/h angezeigt: keine Uhr, auch im Dungeon nicht");
        assertFalse(ProfitTracker.clockActive(true, 0L, NOW, PAUSE_AFTER, true, false, true), "noch kein Fund und keine Tuer");
        assertFalse(ProfitTracker.clockActive(true, 0L, NOW, PAUSE_AFTER, false, true, true), "der Tick setzt den Beginn, die Regel allein nicht");
    }

    // ------------------------------------------------------------------ Uhr des Tages

    @Test
    void theClockOfTheDayRunsInsideToo() {
        assertTrue(ProfitTracker.dayClockActive(true, 0L, NOW, false), "im Dungeon auch ohne Fund und mit Fenster im Hintergrund");
        assertTrue(ProfitTracker.dayClockActive(false, NOW - 10_000L, NOW, true), "wie bisher: bis dreissig Sekunden nach dem Fund");
        assertFalse(ProfitTracker.dayClockActive(false, NOW - 31_000L, NOW, true));
        assertFalse(ProfitTracker.dayClockActive(false, NOW - 10_000L, NOW, false), "Fenster im Hintergrund");
        assertFalse(ProfitTracker.dayClockActive(false, 0L, NOW, true), "noch kein Fund");
    }
}
