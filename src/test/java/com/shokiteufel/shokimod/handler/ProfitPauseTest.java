package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** [Pause] in the heading of the Profit Tracker: the session stands still, day and total go on */
class ProfitPauseTest {

    @BeforeEach
    void fresh() {
        ModConfig.INSTANCE = new ModConfig();
        ProfitTracker.clearAll();
        ModConfig.INSTANCE.profit.enabled = true;
        ModConfig.INSTANCE.profit.timerEnabled = true;
        ModConfig.INSTANCE.profit.showTime = true;
        for (Map<String, Integer> counts : java.util.List.of(ProfitTracker.cfg().counts, ProfitTracker.cfg().dayCounts, ProfitTracker.cfg().totalCounts)) counts.put("COAL", 100);
    }

    @AfterEach
    void clean() {
        ProfitTracker.clearAll();
    }

    @Test
    void theSessionLeavesOutWhatHappensDuringThePause() {
        ProfitTracker.togglePause();
        assertTrue(ProfitTracker.pausedByHand());
        ProfitTracker.deduct(Map.of("COAL", 40));
        assertEquals(100, ProfitTracker.cfg().counts.get("COAL"));
        assertEquals(60, ProfitTracker.cfg().dayCounts.get("COAL"));
        assertEquals(60, ProfitTracker.cfg().totalCounts.get("COAL"));
        ProfitTracker.togglePause();
        assertFalse(ProfitTracker.pausedByHand());
        ProfitTracker.deduct(Map.of("COAL", 10));
        assertEquals(90, ProfitTracker.cfg().counts.get("COAL"));
    }

    @Test
    void withoutAClockThereIsNoPause() {
        ProfitTracker.togglePause();
        ModConfig.INSTANCE.profit.timerEnabled = false;
        assertFalse(ProfitTracker.pausedByHand(), "there is no button to end it then");
        assertFalse(ProfitTracker.isPaused());
    }

    @Test
    void aResetEndsThePause() {
        ProfitTracker.togglePause();
        ProfitTracker.clearAll();
        assertFalse(ProfitTracker.pausedByHand());
    }
}
