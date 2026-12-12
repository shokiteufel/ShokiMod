package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Since 2.5.17: the time of the whole quest runs like in SkyHanni from the acceptance ("SLAYER QUEST STARTED!") to the line "SLAYER QUEST COMPLETE!", not to the death of the boss;
 * and a quest that takes longer than two minutes is "not ranked" and does not go into the session's average.
 *
 * <p>The occasion was a picture from the user: SkyHanni reported "Slayer quest took 9s to complete", the ShokiMod "Quest Kill time: 8,12Sec" - the same quest, two marks (completion message
 * versus death, about one second apart).
 */
class SlayerQuestCompleteTest {

    private static final long S = 1_000_000_000L;
    private static final String KEY = "Revenant Horror V";

    private SlayerKillClock clock;

    @BeforeEach
    void aufbauen() {
        clock = new SlayerKillClock();
    }

    // ---- the clock ----

    @Test
    void theScreenshotCaseQuestToCompleteIsAboutOneSecondLongerThanQuestToDeath() {
        // Quest accepted at 0, boss in the sidebar at 7.09 s, death ("Your Slayer Kill") at 8.12 s, completion message at 9.10 s
        clock.questStarted(0L);
        clock.bossGone(S);
        clock.bossSeen(KEY, 7_090_000_000L);
        assertNull(clock.killMark(8_120_000_000L), "the line alone does not end anything yet");
        SlayerKillClock.Kill kill = clock.finished(9_100_000_000L);
        assertNotNull(kill);
        assertEquals(1_030_000_000L, kill.bossNanos(), "the boss time does not change: sidebar until death");
        assertEquals(8_120_000_000L, kill.questNanos(), "until death: only for the log now");
        SlayerKillClock.QuestDone done = clock.questCompleted(9_100_000_000L);
        assertNotNull(done);
        assertEquals(KEY, done.key());
        assertEquals(9_100_000_000L, done.nanos(), "until the completion message, as in SkyHanni");
    }

    @Test
    void withoutTheKillLineBossAndQuestEndAtTheSameMessage() {
        clock.questStarted(0L);
        clock.bossGone(S);
        clock.bossSeen(KEY, 100 * S);
        SlayerKillClock.Kill kill = clock.finished(115 * S);
        assertEquals(15 * S, kill.bossNanos());
        SlayerKillClock.QuestDone done = clock.questCompleted(115 * S);
        assertEquals(115 * S, done.nanos());
        assertEquals(kill.questNanos(), done.nanos(), "without a death line of its own there is only one mark");
    }

    @Test
    void aCocoonedBossMakesTheQuestTimeIncludeTheWait() {
        clock.questStarted(0L);
        clock.bossGone(S);
        clock.bossSeen(KEY, 100 * S);
        clock.deathMessage(120 * S, false); // YOU COCOONED YOUR SLAYER BOSS - the boss is still alive
        clock.killMark(126 * S); // Your Slayer Kill: the death
        SlayerKillClock.QuestDone done = clock.questCompleted(128 * S);
        assertEquals(128 * S, done.nanos(), "until the completion message: as long as it takes (here 2 s after death)");
    }

    @Test
    void theQuestIsTickedOffAfterTheCompleteMessage() {
        clock.questStarted(0L);
        clock.bossGone(S);
        clock.bossSeen(KEY, 10 * S);
        clock.finished(20 * S);
        assertNotNull(clock.questCompleted(20 * S));
        assertNull(clock.questCompleted(21 * S), "a second call counts nothing");
    }

    @Test
    void withoutAStartThereIsNoQuestTime() {
        // The feature was switched on in the middle of the quest: no start known
        clock.bossGone(S);
        clock.bossSeen(KEY, 10 * S);
        clock.finished(20 * S);
        assertNull(clock.questCompleted(20 * S));
    }

    @Test
    void aFailedQuestHasNoQuestTime() {
        clock.questStarted(0L);
        clock.bossGone(S);
        clock.bossSeen(KEY, 10 * S);
        clock.failed();
        assertNull(clock.questCompleted(20 * S));
    }

    @Test
    void aNewQuestStartsItsOwnTime() {
        clock.questStarted(0L);
        clock.bossGone(S);
        clock.bossSeen(KEY, 10 * S);
        clock.finished(20 * S);
        // The completion message never came (for example cancelled); the next quest starts anew
        clock.questStarted(100 * S);
        clock.bossGone(101 * S);
        clock.bossSeen(KEY, 110 * S);
        clock.finished(120 * S);
        SlayerKillClock.QuestDone done = clock.questCompleted(120 * S);
        assertEquals(20 * S, done.nanos(), "from 100 s to 120 s, not from the old quest");
    }

    @Test
    void aLobbyChangeKeepsTheQuestRunning() {
        clock.questStarted(0L);
        clock.bossGone(S);
        clock.bossSeen(KEY, 10 * S);
        clock.lobbyChanged();
        SlayerKillClock.QuestDone done = clock.questCompleted(50 * S);
        assertNotNull(done, "the quest was accepted before the change");
        assertEquals(50 * S, done.nanos());
        assertEquals("Slayer boss", done.key(), "no fight counted: a generic name");
    }

    @Test
    void theNameIsTheBossOfThatQuest() {
        clock.questStarted(0L);
        clock.bossGone(S);
        clock.bossSeen("Tarantula Broodfather V", 10 * S);
        clock.finished(20 * S);
        assertEquals("Tarantula Broodfather V", clock.questCompleted(21 * S).key());
        // The next quest does not know the name of the previous one
        clock.questStarted(30 * S);
        assertEquals("Slayer boss", clock.questCompleted(40 * S).key());
    }

    @Test
    void aCompleteMessageBeforeTheStartCountsNothing() {
        clock.questStarted(50 * S);
        assertNull(clock.questCompleted(50 * S));
    }

    // ---- two minutes ----

    @Test
    void aQuestOfAtMostTwoMinutesCountsForTheSession() {
        assertTrue(SlayerKillStats.countsForSession(0L));
        assertTrue(SlayerKillStats.countsForSession(9_100L));
        assertTrue(SlayerKillStats.countsForSession(120_000L), "exactly two minutes still count");
        assertFalse(SlayerKillStats.countsForSession(120_001L), "longer than two minutes: not ranked");
        assertFalse(SlayerKillStats.countsForSession(10 * 60_000L));
    }

    @Test
    void aLongQuestIsNotCountedAndLeavesTheAverageAlone() {
        SlayerKillStats.Session session = new SlayerKillStats.Session();
        assertTrue(session.addQuest(30_000L));
        assertTrue(session.addQuest(40_000L));
        assertFalse(session.addQuest(130_000L), "not ranked");
        assertFalse(session.addQuest(125_000L), "not ranked");
        assertEquals(2, session.count());
        assertEquals(35_000L, session.average(), "only the ranked ones");
        assertTrue(session.addQuest(120_000L));
        assertEquals(3, session.count());
    }

    @Test
    void aSessionWithOnlyLongQuestsHasNoAverage() {
        SlayerKillStats.Session session = new SlayerKillStats.Session();
        assertFalse(session.addQuest(200_000L));
        assertEquals(-1L, session.average());
    }

    @Test
    void theLineSaysNotCountedAndKeepsTheAverage() {
        assertEquals("Quest Kill time: 2m 13,40Sec  (not counted - over 2 min)  (Avg. Time this Session: 25,47Sec)",
                SlayerKillStats.questLine(133_400L, 25_470L, false, Locale.GERMANY));
        assertEquals("Quest Kill time: 2m 13,40Sec  (not counted - over 2 min)", SlayerKillStats.questLine(133_400L, -1L, false, Locale.GERMANY),
                "without an average none behind it");
        assertEquals("Quest Kill time: 9,10Sec  (Avg. Time this Session: 25,47Sec)", SlayerKillStats.questLine(9_100L, 25_470L, true, Locale.GERMANY));
        assertEquals(SlayerKillStats.questLine(9_100L, 25_470L, true, Locale.GERMANY), SlayerKillStats.questLine(9_100L, 25_470L, Locale.GERMANY),
                "the old notation stays");
    }
}
