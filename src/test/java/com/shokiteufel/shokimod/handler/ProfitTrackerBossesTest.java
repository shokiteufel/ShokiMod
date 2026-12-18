package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Profit Tracker > Show slayer bosses: the count and the bosses per hour */
class ProfitTrackerBossesTest {

    @Test
    void offFromTheStart() {
        assertFalse(new ModConfig().profit.showBosses);
    }

    @Test
    void theLineNamesCountAndRate() {
        assertEquals("23 (11.5/h)", ProfitTracker.bossesText(23, 2 * 3_600_000L, true));
        assertEquals("1,250 (250/h)", ProfitTracker.bossesText(1250, 5 * 3_600_000L, true));
        // Without a clock, or before it has run a second, only the count
        assertEquals("23", ProfitTracker.bossesText(23, 2 * 3_600_000L, false));
        assertEquals("1", ProfitTracker.bossesText(1, 0L, true));
    }
}
