package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mining > Nucleus runs > Run time: from loot bundle to loot bundle */
class NucleusRunTimeTest {

    private static final long MIN = 60_000L;

    @Test
    void offFromTheStart() {
        assertFalse(new ModConfig().mining.nucleus.runTime);
    }

    @Test
    void theHeadingOfTheBundleEndsARun() {
        assertTrue(NucleusRunTime.isBundle("  CRYSTAL NUCLEUS LOOT BUNDLE"));
        assertFalse(NucleusRunTime.isBundle("Party > [MVP+] Someone: CRYSTAL NUCLEUS LOOT BUNDLE"));
        assertFalse(NucleusRunTime.isBundle("UMBER CORPSE LOOT!"));
    }

    @Test
    void onlyRunsUpToTenMinutesCount() {
        assertEquals(-1, NucleusRunTime.runMillis(0, 5 * MIN), "the first bundle has nothing to count from");
        assertEquals(4 * MIN, NucleusRunTime.runMillis(MIN, 5 * MIN));
        assertEquals(10 * MIN, NucleusRunTime.runMillis(MIN, 11 * MIN));
        assertEquals(-1, NucleusRunTime.runMillis(MIN, 11 * MIN + 1), "over ten minutes is a break");
        assertEquals(-1, NucleusRunTime.runMillis(MIN, MIN + 2_000), "the same bundle again");
    }

    @Test
    void theLineNamesBestTimeAndRank() {
        List<Long> times = new ArrayList<>();
        assertEquals("Nucleus run: 4m 12.30Sec  (Rank #1 of 1)", NucleusRunTime.line(252_300, NucleusRunTime.record(times, 252_300), Locale.ROOT));
        assertEquals("Nucleus run: 5m 00.00Sec  (Best: 4m 12.30Sec)  (Rank #2 of 2)", NucleusRunTime.line(300_000, NucleusRunTime.record(times, 300_000), Locale.ROOT));
        assertEquals("Nucleus run: 3m 58.10Sec  !!NEW PERSONAL BEST!!  (Rank #1 of 3)", NucleusRunTime.line(238_100, NucleusRunTime.record(times, 238_100), Locale.ROOT));
        assertEquals("Nucleus run: #1 3m 58.10Sec  #2 4m 12.30Sec  #3 5m 00.00Sec", NucleusRunTime.topLine(times, Locale.ROOT));
    }

    @Test
    void onlyTheFastestTwentyFiveStay() {
        List<Long> times = new ArrayList<>();
        for (int i = 0; i < 40; i++) NucleusRunTime.record(times, 300_000 - i * 1_000L);
        assertEquals(25, times.size());
        assertEquals(261_000L, times.get(0));
        assertEquals(285_000L, times.get(24));
        // A slow run does not get in and is last of 25
        SlayerKillStats.Standing slow = NucleusRunTime.record(times, 400_000);
        assertEquals(25, times.size());
        assertEquals(25, slow.total());
        assertFalse(times.contains(400_000L));
        assertEquals("Nucleus run: 6m 40.00Sec  (Best: 4m 21.00Sec)  (not in your top 25)", NucleusRunTime.line(400_000, slow, Locale.ROOT));
    }
}
