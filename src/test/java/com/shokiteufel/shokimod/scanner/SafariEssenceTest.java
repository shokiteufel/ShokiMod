package com.shokiteufel.shokimod.scanner;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SafariEssenceTest {

    @BeforeEach
    void fresh() {
        EssenceState.reset();
    }

    @Test
    void theSummaryCountsOnce() {
        EssenceState.safariSummary("  SAFARI REWARD SUMMARY", 1_000L);
        EssenceState.safariSummary("    +142 Shards", 1_001L);
        assertEquals(Map.of("ESSENCE_SAFARI", 1681), EssenceState.safariSummary("    +1,681 Safari Essence", 1_002L));
        assertEquals(Map.of(), EssenceState.safariSummary("    +1,681 Safari Essence", 1_003L));
    }

    @Test
    void aLineWithoutTheHeadingDoesNotCount() {
        assertEquals(Map.of(), EssenceState.safariSummary("+681 Safari Essence", 100_000L));
    }

    @Test
    void theSingleCatchesInTheActionBarDoNotCount() {
        assertEquals(Map.of(), EssenceState.processActionBar("+6 Safari Essence"));
        assertEquals(Map.of("ESSENCE_CRIMSON", 3), EssenceState.processActionBar("+3 Crimson Essence"));
    }
}
