package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.SkillXpTracker.Gain;
import com.shokiteufel.shokimod.handler.SkillXpTracker.Row;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The skill XP counter with the action bar from Schiggy's recording (09.11.2026). */
class SkillXpTrackerTest {

    /** The bar as Hypixel sends it while fishing - without colour codes, with the symbols for health, mana and defence */
    private static final String FISHING_1 = "6,423/6,423     +3,909.8 Fishing (1,846,019,595/0)     482/1,019 600     89/152     ";
    private static final String FISHING_2 = "6,423/6,423     +3,909.8 Fishing (1,846,023,505/0)     331/1,616 600     105/152     ";
    private static final long SECOND = 1000L;

    @BeforeEach
    void frisch() {
        ModConfig.INSTANCE = new ModConfig();
        SkillXpTracker.reset();
    }

    @Test
    void theRecordedFishingBarIsParsed() {
        Gain gain = SkillXpTracker.parse(FISHING_1);
        assertNotNull(gain);
        assertEquals("Fishing", gain.skill());
        assertEquals(3909.8, gain.xp(), 0.0001);
        assertEquals("1,846,019,595/0", gain.key());
    }

    @Test
    void aPauseByHandCountsNeitherExperienceNorTime() {
        SkillXpTracker.onActionBar("+10 Mining (1,010/4,100)", 1_000L);
        SkillXpTracker.onActionBar("+10 Mining (1,020/4,100)", 11_000L);
        SkillXpTracker.togglePause(13_000L);
        SkillXpTracker.onActionBar("+10 Mining (1,030/4,100)", 14_000L);
        Row row = SkillXpTracker.rows(20_000L).get(0);
        assertEquals(20.0, row.xp(), 0.0001);
        assertEquals(12_000L, row.activeMs());
        SkillXpTracker.togglePause(21_000L);
        SkillXpTracker.onActionBar("+10 Mining (1,030/4,100)", 21_500L);
        assertEquals(20.0, SkillXpTracker.rows(21_500L).get(0).xp(), 0.0001, "the bar from the pause is still shown");
        SkillXpTracker.onActionBar("+10 Mining (1,040/4,100)", 22_000L);
        row = SkillXpTracker.rows(25_000L).get(0);
        assertEquals(30.0, row.xp(), 0.0001);
        assertEquals(15_000L, row.activeMs());
    }

    @Test
    void barsWithoutAGainAreIgnored() {
        assertNull(SkillXpTracker.parse("6,395/4,622     273     623/623 600     117/117     "));
        assertNull(SkillXpTracker.parse("+1,394 Bits from Cookie Buff!"));
        assertNull(SkillXpTracker.parse("6,152/5,777     +1 Dragon Essence     17,114/17,914"));
        assertNull(SkillXpTracker.parse(""));
        assertNull(SkillXpTracker.parse(null));
    }

    @Test
    void aSkillThatIsNotMaxedShowsItsLevelProgress() {
        Gain gain = SkillXpTracker.parse("+10.5 Mining (3,410/4,100)");
        assertNotNull(gain);
        assertEquals("Mining", gain.skill());
        assertEquals(10.5, gain.xp(), 0.0001);
    }

    @Test
    void theSameBarSentAgainCountsOnce() {
        for (int i = 0; i < 20; i++) SkillXpTracker.onActionBar(FISHING_1, 1_000_000L + i * 500L);
        assertEquals(3909.8, SkillXpTracker.rows(1_010_000L).get(0).xp(), 0.0001);
    }

    @Test
    void aNewStandIsANewGain() {
        SkillXpTracker.onActionBar(FISHING_1, 1_000_000L);
        SkillXpTracker.onActionBar(FISHING_2, 1_004_000L);
        assertEquals(7819.6, SkillXpTracker.rows(1_004_000L).get(0).xp(), 0.0001);
    }

    @Test
    void aDoubleHookShowsOnlyOneGainButTheStandRoseByBothSoBothCount() {
        // As at 13:28 on 09.11.: the bar shows +5,175.2, but the total has risen by 10,350 - two catches in the same instant
        SkillXpTracker.onActionBar("+5,175.2 Fishing (1,846,344,064/0)", 1_000_000L);
        SkillXpTracker.onActionBar("+5,175.2 Fishing (1,846,354,414/0)", 1_004_000L);
        assertEquals(5175.2 + 10_350.0, SkillXpTracker.rows(1_004_000L).get(0).xp(), 0.01);
    }

    @Test
    void theStandIsNotUsedAfterALongBreakOrWhenTheJumpIsAbsurd() {
        SkillXpTracker.onActionBar("+100 Mining (1,000,000/0)", 1_000_000L);
        // 20 s later: outside the window, only the shown gain counts
        SkillXpTracker.onActionBar("+100 Mining (1,005,000/0)", 1_020_000L);
        assertEquals(200.0, SkillXpTracker.rows(1_020_000L).get(0).xp(), 0.01);
        // within the window, but 50 times as much as shown (different profile, foreign source): not either
        SkillXpTracker.onActionBar("+100 Mining (1,010,000/0)", 1_024_000L);
        assertEquals(300.0, SkillXpTracker.rows(1_024_000L).get(0).xp(), 0.01);
    }

    @Test
    void aSmallRoundingDifferenceOfTheStandIsNoMissedGain() {
        SkillXpTracker.onActionBar("+3,909.8 Fishing (1,846,019,595/0)", 1_000_000L);
        SkillXpTracker.onActionBar("+3,909.8 Fishing (1,846,023,505/0)", 1_004_000L);
        assertEquals(7819.6, SkillXpTracker.rows(1_004_000L).get(0).xp(), 0.01, "total +3,910 against 3,909.8 shown is rounding");
    }

    @Test
    void aLevelUpThatResetsTheStandStillCounts() {
        SkillXpTracker.onActionBar("+50 Mining (4,090/4,100)", 1_000_000L);
        SkillXpTracker.onActionBar("+50 Mining (40/4,500)", 1_003_000L);
        assertEquals(100.0, SkillXpTracker.rows(1_003_000L).get(0).xp(), 0.0001);
    }

    @Test
    void theClockCountsTheGapsBetweenGainsAndTheCurrentPieceUpToThePause() {
        SkillXpTracker.onActionBar(FISHING_1, 1_000_000L);
        // a single gain: only the current piece counts
        assertEquals(10 * SECOND, SkillXpTracker.rows(1_000_000L + 10 * SECOND).get(0).activeMs());

        SkillXpTracker.onActionBar(FISHING_2, 1_000_000L + 10 * SECOND);
        // the gap of 10 s is active time; after that the new piece runs
        assertEquals(10 * SECOND, SkillXpTracker.rows(1_000_000L + 10 * SECOND).get(0).activeMs());
        assertEquals(15 * SECOND, SkillXpTracker.rows(1_000_000L + 15 * SECOND).get(0).activeMs());
    }

    @Test
    void aLongBreakCountsOnlyThePauseNotTheWholeBreak() {
        ModConfig.INSTANCE.skillXp.idleSeconds = 60;
        SkillXpTracker.onActionBar(FISHING_1, 1_000_000L);
        SkillXpTracker.onActionBar(FISHING_2, 1_000_000L + 3_600_000L);
        assertEquals(60 * SECOND, SkillXpTracker.rows(1_000_000L + 3_600_000L).get(0).activeMs(), "one hour AFK counts at most the pause");
        // and the running time stops after the pause
        assertEquals(120 * SECOND, SkillXpTracker.rows(1_000_000L + 3_600_000L + 600 * SECOND).get(0).activeMs());
    }

    @Test
    void theRateAppearsAfterFiveSecondsOfActiveTime() {
        SkillXpTracker.onActionBar(FISHING_1, 1_000_000L);
        assertEquals(0.0, SkillXpTracker.rows(1_000_000L + 2 * SECOND).get(0).perHour(), "too little counted");
        Row row = SkillXpTracker.rows(1_000_000L + 10 * SECOND).get(0);
        assertEquals(3909.8 * 360.0, row.perHour(), 0.5, "3909.8 XP in 10 s are 360 times as much per hour");
    }

    @Test
    void theIdleSecondsAreClamped() {
        ModConfig.INSTANCE.skillXp.idleSeconds = 1;
        assertEquals(10 * SECOND, SkillXpTracker.gapMillis());
        ModConfig.INSTANCE.skillXp.idleSeconds = 99_999;
        assertEquals(600 * SECOND, SkillXpTracker.gapMillis());
    }

    @Test
    void resetClearsEverything() {
        SkillXpTracker.onActionBar(FISHING_1, 1_000_000L);
        assertTrue(SkillXpTracker.hasRows());
        SkillXpTracker.reset();
        assertFalse(SkillXpTracker.hasRows());
        assertTrue(SkillXpTracker.rows(1_000_000L).isEmpty());
    }

    @Test
    void theRecordedSessionGivesTheSameTotalsAsAnIndependentCount() throws IOException {
        // 302 bars from 22 minutes: Farming, Hunting, Combat (Dungeon) and Fishing (Crimson Isle). Expectation calculated beforehand with an own script,
        // with a 60 second pause (the default has been 30 since 0.2.1)
        ModConfig.INSTANCE.skillXp.idleSeconds = 60;
        // The time of the last NEW gain per skill (a repeated bar afterwards does not reset the clock)
        Map<String, Long> lastGain = new HashMap<>();
        Map<String, String> lastKey = new HashMap<>();
        long lastT = 0L;
        try (InputStream in = SkillXpTrackerTest.class.getResourceAsStream("/skillxp/schiggy-20261109-aktionsleiste.tsv");
             BufferedReader leser = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String zeile; (zeile = leser.readLine()) != null; ) {
                if (zeile.startsWith("#") || zeile.isBlank()) continue;
                String[] f = zeile.split("\t", 2);
                long t = 1_000_000L + Long.parseLong(f[0]);
                SkillXpTracker.onActionBar(f[1], t);
                Gain gain = SkillXpTracker.parse(f[1]);
                if (!gain.key().equals(lastKey.put(gain.skill(), gain.key()))) lastGain.put(gain.skill(), t);
                lastT = t;
            }
        }
        List<Row> rows = SkillXpTracker.rows(lastT);
        assertEquals(List.of("Fishing", "Farming", "Combat", "Hunting"), rows.stream().map(Row::skill).toList(), "the most experience first");
        Map<String, Row> je = new HashMap<>();
        rows.forEach(r -> je.put(r.skill(), r));
        // Calculated with the difference of the totals (gains that the bar did not show count too); shown +X only would be 271,760 / 72,191 / 36,817.5 / 29,039.5
        assertEquals(323_203.2, je.get("Fishing").xp(), 0.01);
        assertEquals(107_020.0, je.get("Farming").xp(), 0.01);
        assertEquals(36_817.5, je.get("Hunting").xp(), 0.01);
        assertEquals(66_755.7, je.get("Combat").xp(), 0.01);

        // Fishing: 69 gains in 287.7 s of active time - measured at the time of its last gain
        Row fishing = SkillXpTracker.rows(lastGain.get("Fishing")).stream().filter(r -> r.skill().equals("Fishing")).findFirst().orElseThrow();
        assertEquals(287_680L, fishing.activeMs());
        assertEquals(323_203.2 * 3_600_000.0 / 287_680.0, fishing.perHour(), 1.0);
    }
}
