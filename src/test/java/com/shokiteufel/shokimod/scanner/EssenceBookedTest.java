package com.shokiteufel.shokimod.scanner;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Essence that a reward chest booked at the click is not counted again when the tab list or the action bar reports it */
class EssenceBookedTest {

    @BeforeEach
    void clear() {
        EssenceState.reset();
    }

    @Test
    void onlyTheBonusOnTopCountsAfterAChest() {
        EssenceState.booked("ESSENCE_CRIMSON", 2000, 1_000L);
        assertEquals(Map.of("ESSENCE_CRIMSON", 269), EssenceState.withoutBooked(Map.of("ESSENCE_CRIMSON", 2269), 3_000L));
        // The booking is used up: the next gain counts in full
        assertEquals(Map.of("ESSENCE_CRIMSON", 50), EssenceState.withoutBooked(Map.of("ESSENCE_CRIMSON", 50), 4_000L));
    }

    @Test
    void aGainInSeveralStepsUsesTheBookingUp() {
        EssenceState.booked("ESSENCE_WITHER", 100, 0L);
        assertEquals(Map.of(), EssenceState.withoutBooked(Map.of("ESSENCE_WITHER", 60), 10L));
        assertEquals(Map.of("ESSENCE_WITHER", 20), EssenceState.withoutBooked(Map.of("ESSENCE_WITHER", 60), 20L));
    }

    @Test
    void otherTypesAndLateGainsCountInFull() {
        EssenceState.booked("ESSENCE_CRIMSON", 2000, 0L);
        assertEquals(Map.of("ESSENCE_UNDEAD", 30), EssenceState.withoutBooked(Map.of("ESSENCE_UNDEAD", 30), 100L));
        long late = EssenceState.BOOKED_MILLIS + 1;
        assertEquals(Map.of("ESSENCE_CRIMSON", 500), EssenceState.withoutBooked(Map.of("ESSENCE_CRIMSON", 500), late));
    }

    @Test
    void theTabListReportsOnlyWhatGoesBeyondTheChest() {
        EssenceState.processTabList(List.of("Essence", " Crimson: 9,353"));
        EssenceState.booked("ESSENCE_CRIMSON", 2000);
        assertEquals(Map.of("ESSENCE_CRIMSON", 269), EssenceState.processTabList(List.of("Essence", " Crimson: 11,622")));
    }

    @Test
    void aShortenedGainInTheActionBarCountsWithWhatGoesBeyondTheChest() {
        EssenceState.reset();
        EssenceState.booked("ESSENCE_CRIMSON", 2000);
        assertEquals(Map.of("ESSENCE_CRIMSON", 700), EssenceState.processActionBar("1,000/1,000 HP   +2.7k Crimson Essence   500/500 Mana"));
        EssenceState.reset();
        assertEquals(Map.of("ESSENCE_UNDEAD", 1234), EssenceState.processActionBar("+1,234 Undead Essence"));
    }
}
