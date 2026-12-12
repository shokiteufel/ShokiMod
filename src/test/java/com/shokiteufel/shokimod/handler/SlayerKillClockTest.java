package com.shokiteufel.shokimod.handler;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The clock of a slayer fight: start, death, quest, and the cases in which it must not count anything. */
class SlayerKillClockTest {

    private static final long S = 1_000_000_000L;
    private static final String KEY = "Tarantula Broodfather V";

    private SlayerKillClock clock;

    @BeforeEach
    void aufbauen() {
        clock = new SlayerKillClock();
    }

    /** A quest as in the game: accepted, the sidebar shows the progress (the line is missing), then the boss appears */
    private void questUndBoss(long questAt, long bossAt) {
        clock.questStarted(questAt);
        clock.bossGone(questAt + S);
        clock.bossSeen(KEY, bossAt);
    }

    @Test
    void bossTimeRunsFromTheSidebarLineToTheCompleteMessageAndQuestTimeFromTheAcceptance() {
        questUndBoss(0L, 100 * S);
        clock.bossSeen(KEY, 105 * S);
        assertTrue(clock.running());
        SlayerKillClock.Kill kill = clock.finished(115 * S);
        assertNotNull(kill);
        assertEquals(KEY, kill.key());
        assertEquals(15 * S, kill.bossNanos());
        assertEquals(115 * S, kill.questNanos());
        assertFalse(clock.running());
    }

    /**
     * The end is the message, not the sidebar: with its grid (every five ticks) the times were at ,00 ,25 ,99, and a change of the
     * sidebar before the death would have shortened the fight. Skyblocker also takes the arrival of the message.
     */
    @Test
    void theEndIsTheTimeTheMessageArrivedNotTheMomentTheSidebarLostTheLine() {
        questUndBoss(0L, 100 * S);
        clock.bossGone(114 * S);
        SlayerKillClock.Kill kill = clock.finished(115_730_000_000L);
        assertEquals(15_730_000_000L, kill.bossNanos(), "to the millisecond, not to the grid of the sidebar");
        assertEquals(115_730_000_000L, kill.questNanos());
    }

    /** Recording 20./21.11., all 69 fights: "Your Slayer Kill gave you ..." comes at the moment of death, the completion message 1 to 2 s later */
    @Test
    void theSlayerKillLineIsTheEndWhenThereIsOne() {
        questUndBoss(0L, 100 * S);
        assertNull(clock.killMark(114 * S), "the line alone does not end anything yet: the completion message follows");
        SlayerKillClock.Kill kill = clock.finished(115_500_000_000L);
        assertEquals(14 * S, kill.bossNanos(), "the death, not the completion message 1.5 s later");
        assertEquals(114 * S, kill.questNanos());
        assertTrue(kill.byKillLine());
    }

    /** 15 of 20 "COCOONED" fights: the message comes at the same time as the line, the completion message 6 s later */
    @Test
    void cocoonedAtTheMomentOfDeathCountsOnceWithTheKillLineTime() {
        questUndBoss(0L, 100 * S);
        assertNull(clock.deathMessage(120 * S, false), "COCOONED waits for the line");
        SlayerKillClock.Kill kill = clock.killMark(120_100_000_000L);
        assertEquals(20_100_000_000L, kill.bossNanos());
        assertTrue(kill.byKillLine());
        assertNull(clock.finished(126 * S), "the completion message 6 s later: already counted");
    }

    @Test
    void theKillLineMayComeBeforeTheCocoonMessageToo() {
        questUndBoss(0L, 100 * S);
        assertNull(clock.killMark(120 * S));
        SlayerKillClock.Kill kill = clock.deathMessage(120_200_000_000L, false);
        assertEquals(20 * S, kill.bossNanos(), "the line is the death, not the message 0.2 s later");
    }

    /** 5 of 20 "COCOONED" fights: the boss was only cocooned and died 8 to 9 s later - "COCOONED" as the end would be too short */
    @Test
    void aCocoonedBossThatDiesLaterCountsFromTheKillLine() {
        questUndBoss(0L, 100 * S);
        assertNull(clock.deathMessage(110 * S, false));
        SlayerKillClock.Kill kill = clock.killMark(118_500_000_000L);
        assertEquals(18_500_000_000L, kill.bossNanos(), "not 10 s (COCOONED), but the death 8.5 s later");
    }

    @Test
    void withoutTheKillLineTheFirstDeathMessageCounts() {
        questUndBoss(0L, 100 * S);
        assertNull(clock.deathMessage(110 * S, false), "COCOONED alone waits for the completion message");
        SlayerKillClock.Kill kill = clock.finished(116 * S);
        assertEquals(10 * S, kill.bossNanos(), "as with Skyblocker: the first death message");
        assertFalse(kill.byKillLine());
    }

    @Test
    void aWaitingDeathIsCountedAfterTheTimeoutIfNothingElseComes() {
        questUndBoss(0L, 100 * S);
        clock.deathMessage(110 * S, false);
        assertNull(clock.timeout(124 * S), "14 s: not yet");
        SlayerKillClock.Kill kill = clock.timeout(126 * S);
        assertEquals(10 * S, kill.bossNanos());
        assertFalse(clock.running());
    }

    @Test
    void aKillLineWithoutAnyMessageAfterwardsIsCountedAfterTheTimeoutToo() {
        questUndBoss(0L, 100 * S);
        clock.killMark(114 * S);
        assertNull(clock.timeout(120 * S));
        assertEquals(14 * S, clock.timeout(130 * S).bossNanos());
    }

    @Test
    void aKillLineOutsideAFightIsIgnored() {
        assertNull(clock.killMark(5 * S));
        clock.bossSeen(KEY, 10 * S); // first reading: no known start
        assertNull(clock.killMark(20 * S));
        assertNull(clock.finished(30 * S));
    }

    @Test
    void theNextQuestAfterACocoonedKillGetsItsOwnQuestTime() {
        questUndBoss(0L, 100 * S);
        clock.deathMessage(120 * S, false); // COCOONED
        clock.killMark(120 * S); // the death
        clock.finished(126 * S); // COMPLETE
        clock.questStarted(127 * S); // the next quest
        clock.bossGone(128 * S);
        clock.bossSeen(KEY, 200 * S);
        SlayerKillClock.Kill kill = clock.finished(215 * S);
        assertEquals(15 * S, kill.bossNanos());
        assertEquals(88 * S, kill.questNanos(), "from the acceptance (127 s) to the death (215 s)");
    }

    @Test
    void aShortGapInTheSidebarEndsNothing() {
        questUndBoss(0L, 100 * S);
        clock.bossGone(110 * S);
        clock.bossSeen(KEY, 111 * S);
        SlayerKillClock.Kill kill = clock.finished(115 * S);
        assertEquals(15 * S, kill.bossNanos(), "the gap does not count, the message decides");
    }

    @Test
    void theChatMessageCanStartTheFightAndTheSidebarNamesItWithItsTier() {
        clock.questStarted(0L);
        clock.chatSpawn("Packmaster Soul", 100 * S);
        assertTrue(clock.running(), "the chat starts it even without the sidebar");
        clock.bossSeen("Sven Packmaster V", 101 * S);
        SlayerKillClock.Kill kill = clock.finished(120 * S);
        assertEquals(20 * S, kill.bossNanos(), "the start is that of the chat");
        assertEquals("Sven Packmaster V", kill.key(), "the sidebar names the tier along with it");
    }

    @Test
    void theChatNameServesWhenTheSidebarNeverNamesTheBoss() {
        clock.chatSpawn("Packmaster Soul", 100 * S);
        assertEquals("Packmaster Soul", clock.finished(110 * S).key());
    }

    @Test
    void theSidebarStartStaysWhenTheChatMessageComesLater() {
        questUndBoss(0L, 100 * S);
        clock.chatSpawn("Tarantula Broodfather", 100_200_000_000L);
        SlayerKillClock.Kill kill = clock.finished(110 * S);
        assertEquals(10 * S, kill.bossNanos());
        assertEquals(KEY, kill.key(), "the sidebar's name (with tier) stays");
    }

    @Test
    void withoutAQuestStartThereIsNoQuestTime() {
        clock.chatSpawn("Atoned Horror", 100 * S);
        SlayerKillClock.Kill kill = clock.finished(110 * S);
        assertEquals(10 * S, kill.bossNanos());
        assertEquals(-1L, kill.questNanos());
    }

    @Test
    void turningTheFeatureOnInTheMiddleOfAFightStartsNothing() {
        // The line is already there on the first reading: the start would be wrong
        clock.bossSeen(KEY, 100 * S);
        assertFalse(clock.running());
        assertNull(clock.finished(110 * S), "no known start: no time");
    }

    @Test
    void theLineThatStaysAfterTheDeathStartsNoPhantomFight() {
        questUndBoss(0L, 100 * S);
        assertNotNull(clock.finished(110 * S));
        // The sidebar still shows the line for a moment
        clock.bossSeen(KEY, 111 * S);
        assertFalse(clock.running(), "the line first has to have been missing once");
        clock.bossGone(113 * S);
        clock.bossSeen(KEY, 500 * S);
        assertTrue(clock.running(), "the next boss starts anew");
        assertEquals(10 * S, clock.finished(510 * S).bossNanos());
    }

    @Test
    void aFailedQuestCountsNothing() {
        questUndBoss(0L, 100 * S);
        clock.failed();
        assertFalse(clock.running());
        assertNull(clock.finished(110 * S));
    }

    @Test
    void aLineThatStaysMissingWithoutAMessageIsGivenUp() {
        questUndBoss(0L, 100 * S);
        clock.bossGone(110 * S);
        clock.timeout(124 * S);
        assertTrue(clock.running(), "14 s: not yet");
        clock.timeout(126 * S);
        assertFalse(clock.running(), "over 15 s without a message: no death, discarded");
    }

    @Test
    void aNewQuestEndsAFightThatNeverGotItsMessage() {
        questUndBoss(0L, 100 * S);
        clock.questStarted(200 * S);
        assertFalse(clock.running());
    }

    @Test
    void aNewLobbyDropsTheFightButTheQuestKeepsRunning() {
        questUndBoss(0L, 100 * S);
        clock.lobbyChanged();
        assertFalse(clock.running());
        clock.bossGone(111 * S);
        clock.bossSeen(KEY, 120 * S);
        SlayerKillClock.Kill kill = clock.finished(130 * S);
        assertEquals(10 * S, kill.bossNanos());
        assertEquals(130 * S, kill.questNanos(), "the quest was accepted before the change");
    }

    @Test
    void theNameOfTheBossIsTheLineAboveTheSlayTheBossLine() {
        List<String> lines = List.of("SKYBLOCK", "Early Summer 16th", "Slayer Quest", "Tarantula Broodfather V", "Slay the boss!", "www.hypixel.net");
        assertEquals("Tarantula Broodfather V", SlayerKillClock.keyAbove(lines, 4));
        assertNull(SlayerKillClock.keyAbove(List.of("Slayer Quest", "Slay the boss!"), 1), "the header line is not a name");
        assertNull(SlayerKillClock.keyAbove(List.of("Slay the boss!"), 0));
        assertNull(SlayerKillClock.keyAbove(List.of("", "Slay the boss!"), 1), "an empty line is not a name");
        assertNull(SlayerKillClock.keyAbove(null, 3));
    }
}
