package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.PestTimer.Alert;
import com.shokiteufel.shokimod.scanner.PestCooldownTab.Kind;
import com.shokiteufel.shokimod.scanner.PestCooldownTab.Reading;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pest timer (2.9.8, request of the user: "for the Garden also take over the Pest Cooldown Timer with alert from SkyHanni and the Custom Pest Cooldown feature - 70 seconds with
 * Finnegan with the Pest CD perk, 130 without the perk"): the chat lines, the times, the state and the warning. The lines are SkyHanni's REGEX-TEST lines (PestSpawn).
 */
class PestTimerTest {

    private static final long NOW = 1_000_000L;

    @BeforeEach
    void forget() {
        PestTimer.reset();
    }

    // ------------------------------------------------------------------ the chat lines

    @Test
    void oneNewPestIsRecognisedWithAndWithoutTheSymbol() {
        assertEquals(1, PestTimer.spawnCount("GROSS! A  Pest has appeared in Plot - S 4!"), "the symbol is gone after removing the colours");
        assertEquals(1, PestTimer.spawnCount("GROSS! A \uE07F Pest has appeared in Plot - S 4!"), "a symbol from the mod's character set");
        assertEquals(1, PestTimer.spawnCount("GROSS! A ൠ Pest has appeared in The Barn!"));
        assertEquals(1, PestTimer.spawnCount("GROSS! A Pest has appeared in Plot - 12!"));
        assertEquals(1, PestTimer.spawnCount("  GROSS! A \uE018 Pest has appeared in Plot - 3!  "));
    }

    @Test
    void severalNewPestsCountTheirNumber() {
        assertEquals(4, PestTimer.spawnCount("YUCK! 4  Pest have spawned in Plot - 14!"));
        assertEquals(4, PestTimer.spawnCount("YUCK! 4 \uE07F Pest have spawned in The Barn!"));
        assertEquals(2, PestTimer.spawnCount("YUCK! 2 ൠ Pests have spawned in Plot - 7!"));
    }

    @Test
    void whatIsNoSpawnIsNone() {
        assertEquals(0, PestTimer.spawnCount(null));
        assertEquals(0, PestTimer.spawnCount(""));
        assertEquals(0, PestTimer.spawnCount("From [MVP+] ThePleader: GROSS! A  Pest has appeared in Plot - 67!"), "a player who sends the line");
        assertEquals(0, PestTimer.spawnCount("From [MVP+] ThePleader: YUCK! 6  Pest have spawned in Plot - 7!"));
        assertEquals(0, PestTimer.spawnCount("[VIP] Fred: GROSS! A Pest has appeared in Plot - 1!"));
        assertEquals(0, PestTimer.spawnCount("GROSS! While you were offline,  Pest spawned in Plots 12, 9, 5, 11 and 3!"), "that was long ago, no spawn now");
        assertEquals(0, PestTimer.spawnCount("  CLICK HERE to teleport to the plot!"));
        assertEquals(0, PestTimer.spawnCount("You have 3 pests on this plot"));
    }

    // ------------------------------------------------------------------ times

    @Test
    void aDurationIsWrittenLikeInTheGame() {
        assertEquals("0s", PestTimer.duration(0));
        assertEquals("8s", PestTimer.duration(8));
        assertEquals("58s", PestTimer.duration(58));
        assertEquals("1m", PestTimer.duration(60));
        assertEquals("1m 8s", PestTimer.duration(68));
        assertEquals("2m 10s", PestTimer.duration(130));
        assertEquals("1h 0m", PestTimer.duration(3600));
        assertEquals("1h 2m 5s", PestTimer.duration(3725));
        assertEquals("0s", PestTimer.duration(-5), "never negative");
    }

    @Test
    void theCustomCooldownIsOneThirtySecondsWithoutAndSeventyWithThePerk() {
        assertEquals(130_000L, PestTimer.customMillis(true, false, 130, 70));
        assertEquals(70_000L, PestTimer.customMillis(true, true, 130, 70));
        assertEquals(0L, PestTimer.customMillis(false, true, 130, 70), "off: no custom cooldown");
        assertEquals(0L, PestTimer.customMillis(false, false, 130, 70));
        assertEquals(200_000L, PestTimer.customMillis(true, false, 200, 70), "einstellbar");
    }

    // ------------------------------------------------------------------ warning

    @Test
    void thereIsNoAlertWithoutAKnownEnd() {
        assertEquals(Alert.NONE, PestTimer.alertFor(NOW, 0L, false, 5));
        assertEquals(Alert.NONE, PestTimer.alertFor(NOW, -1L, false, 5));
    }

    @Test
    void theAlertComesShortlyBeforeTheEnd() {
        assertEquals(Alert.NONE, PestTimer.alertFor(NOW, NOW + 30_000L, false, 5));
        assertEquals(Alert.NONE, PestTimer.alertFor(NOW, NOW + 5_001L, false, 5));
        assertEquals(Alert.SOON, PestTimer.alertFor(NOW, NOW + 5_000L, false, 5), "exactly the advance warning time");
        assertEquals(Alert.SOON, PestTimer.alertFor(NOW, NOW + 1L, false, 5));
        assertEquals(Alert.SOON, PestTimer.alertFor(NOW, NOW + 20_000L, false, 30));
    }

    @Test
    void whenTheEndIsReachedTheAlertSaysSo() {
        assertEquals(Alert.EXPIRED, PestTimer.alertFor(NOW, NOW, false, 5));
        assertEquals(Alert.EXPIRED, PestTimer.alertFor(NOW + 10_000L, NOW, false, 5), "the advance warning was missed: at the end");
    }

    @Test
    void anAlertThatWasGivenIsNotGivenAgain() {
        assertEquals(Alert.NONE, PestTimer.alertFor(NOW, NOW + 1_000L, true, 5));
        assertEquals(Alert.NONE, PestTimer.alertFor(NOW + 60_000L, NOW, true, 5));
    }

    @Test
    void theAlertTextSaysHowLongOrThatItIsOver() {
        assertEquals("Pest spawn cooldown ends in 5s", PestTimer.alertText(Alert.SOON, 5_000L));
        assertEquals("Pest spawn cooldown ends in 5s", PestTimer.alertText(Alert.SOON, 4_001L), "aufgerundet");
        assertEquals("Pest spawn cooldown ends in 1m 5s", PestTimer.alertText(Alert.SOON, 65_000L));
        assertEquals("Pest spawn cooldown is over - pests can spawn again", PestTimer.alertText(Alert.EXPIRED, -3_000L));
    }

    // ------------------------------------------------------------------ the box

    @Test
    void withoutAPestAndWithoutTheWidgetTheBoxSaysSo() {
        List<String> lines = PestTimer.displayLines(NOW, 0L, 0L, false, false, false, false);
        assertEquals("§cNo pest spawned since joining.", lines.get(0));
        assertEquals("§cPests widget not detected! Enable via /widget!", lines.get(1));
    }

    @Test
    void theBoxShowsHowLongAgoTheLastPestSpawnedAndTheCooldownThatIsLeft() {
        List<String> lines = PestTimer.displayLines(NOW, NOW - 8_000L, NOW + 68_000L, false, false, true, false);
        assertEquals("§eLast pest spawned: §b8s ago", lines.get(0));
        assertEquals("§ePest Cooldown: §b1m 8s", lines.get(1));
    }

    @Test
    void theCountdownIsRoundedUp() {
        assertEquals("§ePest Cooldown: §b2s", PestTimer.displayLines(NOW, 1L, NOW + 1_001L, false, false, true, false).get(1));
        assertEquals("§ePest Cooldown: §b1s", PestTimer.displayLines(NOW, 1L, NOW + 1L, false, false, true, false).get(1));
    }

    @Test
    void readyMaxPestsAndUnknownAreSaid() {
        assertEquals("§ePest Cooldown: §aReady!", PestTimer.displayLines(NOW, 1L, 0L, true, false, true, false).get(1));
        assertEquals("§ePest Cooldown: §cMax Pests!", PestTimer.displayLines(NOW, 1L, 0L, false, true, true, false).get(1));
        assertEquals("§ePest Cooldown: §cUnknown", PestTimer.displayLines(NOW, 1L, 0L, false, false, true, false).get(1));
        assertEquals("§ePest Cooldown: §aReady!", PestTimer.displayLines(NOW, 1L, NOW - 1L, false, false, true, false).get(1), "the end is here");
    }

    @Test
    void aCustomCooldownNeedsNoWidget() {
        List<String> lines = PestTimer.displayLines(NOW, NOW - 10_000L, NOW + 120_000L, false, false, false, true);
        assertEquals("§ePest Cooldown: §b2m", lines.get(1));
    }

    @Test
    void theSampleHasTwoLines() {
        assertEquals(2, PestTimer.sample().size());
    }

    // ------------------------------------------------------------------ state: spawn and widget

    @Test
    void aSpawnStartsTheCooldownOfTheCustomTimeAndWarnsAgain() {
        PestTimer.applySpawn(NOW, 130_000L);
        assertEquals(NOW, PestTimer.lastSpawnAt());
        assertEquals(NOW + 130_000L, PestTimer.endAt());
        assertFalse(PestTimer.alerted());
    }

    @Test
    void withoutACustomCooldownASpawnWaitsForTheWidget() {
        PestTimer.applySpawn(NOW, 0L);
        assertEquals(NOW, PestTimer.lastSpawnAt());
        assertEquals(0L, PestTimer.endAt(), "the widget brings the end");
        PestTimer.applyReading(new Reading(Kind.SECONDS, 118), NOW + 1_000L, 0L, 5);
        assertEquals(NOW + 1_000L + 118_000L, PestTimer.endAt());
    }

    @Test
    void theWidgetTimeIsTakenFromNow() {
        PestTimer.applyReading(new Reading(Kind.SECONDS, 90), NOW, 0L, 5);
        assertEquals(NOW + 90_000L, PestTimer.endAt());
        assertFalse(PestTimer.ready());
        assertFalse(PestTimer.maxPests());
    }

    @Test
    void aCustomCooldownBeatsTheWidgetAfterASpawn() {
        PestTimer.applySpawn(NOW, 70_000L);
        PestTimer.applyReading(new Reading(Kind.SECONDS, 118), NOW + 5_000L, 70_000L, 5);
        assertEquals(NOW + 70_000L, PestTimer.endAt(), "spawn plus your own time, not the widget's");
    }

    @Test
    void aCustomCooldownWithoutASpawnTakesTheWidget() {
        PestTimer.applyReading(new Reading(Kind.SECONDS, 118), NOW, 130_000L, 5);
        assertEquals(NOW + 118_000L, PestTimer.endAt(), "no pest has spawned yet: there is nothing to count from");
    }

    @Test
    void readyAndMaxPestsDropTheEnd() {
        PestTimer.applyReading(new Reading(Kind.SECONDS, 30), NOW, 0L, 5);
        PestTimer.applyReading(new Reading(Kind.READY, 0), NOW + 1_000L, 0L, 5);
        assertTrue(PestTimer.ready());
        assertEquals(0L, PestTimer.endAt());
        PestTimer.applyReading(new Reading(Kind.MAX_PESTS, 0), NOW + 2_000L, 0L, 5);
        assertTrue(PestTimer.maxPests());
        assertFalse(PestTimer.ready());
        assertEquals(0L, PestTimer.endAt());
    }

    @Test
    void aNewSpawnClearsReadyAndMaxPests() {
        PestTimer.applyReading(new Reading(Kind.READY, 0), NOW, 0L, 5);
        PestTimer.applySpawn(NOW + 1_000L, 0L);
        assertFalse(PestTimer.ready());
        assertFalse(PestTimer.maxPests());
    }

    @Test
    void aNewLongCooldownAfterTheAlertArmsTheAlertAgain() {
        PestTimer.applyReading(new Reading(Kind.SECONDS, 3), NOW, 0L, 5);
        PestTimer.markAlerted();
        assertTrue(PestTimer.alerted());
        // A new cooldown that is longer than the advance warning time plus two seconds: a warning is allowed again
        PestTimer.applyReading(new Reading(Kind.SECONDS, 100), NOW + 4_000L, 0L, 5);
        assertFalse(PestTimer.alerted());
    }

    @Test
    void theSameCooldownCountingDownDoesNotArmTheAlertAgain() {
        PestTimer.applyReading(new Reading(Kind.SECONDS, 6), NOW, 0L, 5);
        PestTimer.markAlerted();
        // Two seconds later the widget reports "4s": the same cooldown, not a new one - it stays at the one warning
        PestTimer.applyReading(new Reading(Kind.SECONDS, 4), NOW + 2_000L, 0L, 5);
        assertTrue(PestTimer.alerted());
        // A widget that is just above the advance warning time (because of rounding) still counts as the same one
        PestTimer.applyReading(new Reading(Kind.SECONDS, 6), NOW + 2_500L, 0L, 5);
        assertTrue(PestTimer.alerted());
    }

    @Test
    void resetForgetsEverything() {
        PestTimer.applySpawn(NOW, 130_000L);
        PestTimer.applyReading(new Reading(Kind.MAX_PESTS, 0), NOW, 130_000L, 5);
        PestTimer.reset();
        assertEquals(0L, PestTimer.lastSpawnAt());
        assertEquals(0L, PestTimer.endAt());
        assertFalse(PestTimer.maxPests());
        assertFalse(PestTimer.alerted());
    }
}
