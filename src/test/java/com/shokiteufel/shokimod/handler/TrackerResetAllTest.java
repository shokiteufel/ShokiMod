package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code /shoki resettrackers} (29.11.2026): alle Tracker auf null, auch Tag und Total - die Daten wirklich leer, ein gescheiterter Schritt haelt die anderen nicht auf */
class TrackerResetAllTest {

    @BeforeEach
    void frischeConfig() {
        ModConfig.INSTANCE = new ModConfig();
    }

    // ------------------------------------------------------------------ was verschwindet

    @Test
    void theQuestionNamesEveryTrackerAndTheTotal() {
        assertEquals(5, TrackerResetAll.WHAT.size());
        String all = String.join(" | ", TrackerResetAll.WHAT);
        assertTrue(all.contains("Profit tracker: session, day and total"), all);
        assertTrue(all.contains("Sea creature tracker"), all);
        assertTrue(all.contains("Skill XP tracker"), all);
        assertTrue(all.contains("Corpse tracker"), all);
        assertTrue(all.contains("Slayer kill times"), all);
    }

    // ------------------------------------------------------------------ Profit Tracker

    @Test
    void theProfitTrackerLosesSessionDayAndTotalAtOnce() {
        ModConfig.ProfitCategory p = ModConfig.INSTANCE.profit;
        p.counts.put("ENCHANTED_COAL", 10);
        p.uptimeMillis = 5_000L;
        p.startedAt = 111L;
        p.dayCounts.put("ENCHANTED_COAL", 20);
        p.dayCoins.put("ENCHANTED_COAL", 400.0);
        p.dayUptimeMillis = 6_000L;
        p.totalCounts.put("ENCHANTED_COAL", 30);
        p.totalUptimeMillis = 7_000L;
        p.totalStartedAt = 222L;

        ProfitTracker.clearAll();

        assertTrue(p.counts.isEmpty());
        assertEquals(0L, p.uptimeMillis);
        assertEquals(0L, p.startedAt);
        assertTrue(p.dayCounts.isEmpty());
        assertTrue(p.dayCoins.isEmpty());
        assertEquals(0L, p.dayUptimeMillis);
        assertTrue(p.totalCounts.isEmpty(), "auch das Total (Wunsch des Users)");
        assertEquals(0L, p.totalUptimeMillis);
        assertEquals(0L, p.totalStartedAt);
    }

    // ------------------------------------------------------------------ Sea-Creature-Tracker

    @Test
    void theSeaCreatureTrackerLosesTotalAndEveryArea() {
        ModConfig.SeaTrackerCategory t = ModConfig.INSTANCE.fishing.tracker;
        SeaCreatureTracker.Count yeti = new SeaCreatureTracker.Count();
        yeti.total = 4;
        t.counts.put("Yeti", yeti);
        Map<String, SeaCreatureTracker.Count> hub = new LinkedHashMap<>();
        hub.put("Yeti", yeti);
        t.areaCounts.put("Hub", hub);
        t.areaCounts.put("Jerry's Workshop", new LinkedHashMap<>(hub));

        SeaCreatureTracker.clearAll();

        assertTrue(t.counts.isEmpty(), "das Total");
        assertTrue(t.areaCounts.isEmpty(), "jedes Gebiet, nicht nur das, in dem man steht");
    }

    // ------------------------------------------------------------------ jeder Schritt fuer sich

    @Test
    void everyStepRunsOnceInOrderWhenAllSucceed() {
        List<String> ran = new ArrayList<>();
        Map<String, Runnable> steps = new LinkedHashMap<>();
        steps.put("A", () -> ran.add("A"));
        steps.put("B", () -> ran.add("B"));
        steps.put("C", () -> ran.add("C"));
        assertTrue(TrackerResetAll.runAll(steps).isEmpty());
        assertEquals(List.of("A", "B", "C"), ran);
    }

    @Test
    void aFailingStepDoesNotStopTheOthersAndIsReported() {
        List<String> ran = new ArrayList<>();
        Map<String, Runnable> steps = new LinkedHashMap<>();
        steps.put("A", () -> ran.add("A"));
        steps.put("B", () -> {
            throw new IllegalStateException("boom");
        });
        steps.put("C", () -> ran.add("C"));
        List<String> failed = TrackerResetAll.runAll(steps);
        assertEquals(List.of("B"), failed);
        assertEquals(List.of("A", "C"), ran, "das, was nach dem Fehler kommt, laeuft trotzdem");
    }

    @Test
    void severalFailuresAreAllReported() {
        Map<String, Runnable> steps = new LinkedHashMap<>();
        steps.put("A", () -> {
            throw new IllegalStateException("one");
        });
        steps.put("B", () -> {
        });
        steps.put("C", () -> {
            throw new IllegalArgumentException("two");
        });
        assertEquals(List.of("A", "C"), TrackerResetAll.runAll(steps));
    }

    @Test
    void noStepsMeansNothingFailed() {
        assertTrue(TrackerResetAll.runAll(new LinkedHashMap<>()).isEmpty());
    }
}
