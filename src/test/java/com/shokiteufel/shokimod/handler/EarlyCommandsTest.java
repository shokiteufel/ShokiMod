package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;

import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Misc > Prevent early commands (modelled on SkyHanni, requested by the user, 7.12.): Hypixel rejects some commands in the first seconds on a server; the mod remembers the command and sends it
 * again after the cooldown. All pure, with the time as a number - without the game.
 */
class EarlyCommandsTest {

    private static final String ANSWER_4 = "You may only use this command after 4s on the server!";
    private ModConfig saved;

    @BeforeEach
    void setUp() {
        saved = ModConfig.INSTANCE;
        ModConfig.INSTANCE = new ModConfig();
        EarlyCommands.resetForTests();
    }

    @AfterEach
    void tearDown() {
        ModConfig.INSTANCE = saved;
        EarlyCommands.resetForTests();
    }

    @Test
    void theAnswerOfTheServerIsHeldAndTheCommandWaitsForTheRestOfTheCooldown() {
        EarlyCommands.worldJoined(10_000);
        EarlyCommands.commandSent("warp hub", 11_000, false);
        EarlyCommands.Retry retry = EarlyCommands.cooldownAnswer(ANSWER_4, 11_200);
        assertNotNull(retry);
        assertEquals("warp hub", retry.command());
        // 4 s since joining, 1.2 s have passed: 2.8 s remain, plus the reserve of 0.5 s
        assertEquals(11_200 + 2_800 + EarlyCommands.MARGIN_MILLIS, retry.dueAt());
        assertEquals(3, retry.seconds(), "what is shown is the cooldown that remains, rounded up - without the reserve");
        assertEquals(1, EarlyCommands.pendingForTests());
    }

    @Test
    void theCommandGoesOutOnlyWhenItsTimeHasCome() {
        EarlyCommands.worldJoined(0);
        EarlyCommands.commandSent("is", 500, false);
        EarlyCommands.Retry retry = EarlyCommands.cooldownAnswer(ANSWER_4, 700);
        List<String> sent = new ArrayList<>();
        EarlyCommands.step(retry.dueAt() - 1, sent::add);
        assertTrue(sent.isEmpty(), "one millisecond too early");
        EarlyCommands.step(retry.dueAt(), sent::add);
        assertEquals(List.of("is"), sent);
        assertEquals(0, EarlyCommands.pendingForTests());
        EarlyCommands.step(retry.dueAt() + 5_000, sent::add);
        assertEquals(1, sent.size(), "only once");
    }

    @Test
    void aSlashAndBlanksAroundTheCommandDoNotMatter() {
        assertEquals("warp hub", EarlyCommands.clean("/warp hub "));
        assertEquals("warp hub", EarlyCommands.clean("warp hub"));
        assertEquals("", EarlyCommands.clean("   "));
        assertEquals("", EarlyCommands.clean(null));
        EarlyCommands.worldJoined(0);
        EarlyCommands.commandSent("/hub ", 100, false);
        assertEquals("hub", EarlyCommands.cooldownAnswer(ANSWER_4, 200).command());
    }

    @Test
    void otherLinesAreNeverTouched() {
        EarlyCommands.worldJoined(0);
        EarlyCommands.commandSent("hub", 100, false);
        assertNull(EarlyCommands.cooldownAnswer("You may only use this command after 4s", 200));
        assertNull(EarlyCommands.cooldownAnswer("You may only use this command after on the server!", 200));
        assertNull(EarlyCommands.cooldownAnswer("Sending request to join lobby...", 200));
        assertNull(EarlyCommands.cooldownAnswer("[MVP+] Anna: You may only use this command after 4s on the server!", 200),
                "a player writing the sentence is not an answer from the server");
        assertNull(EarlyCommands.cooldownAnswer(null, 200));
        assertEquals(0, EarlyCommands.pendingForTests());
    }

    @Test
    void withoutAKnownCommandTheAnswerStaysInTheChat() {
        EarlyCommands.worldJoined(0);
        assertNull(EarlyCommands.cooldownAnswer(ANSWER_4, 300), "no command known: Hypixel's line stays");
        assertEquals(0, EarlyCommands.pendingForTests());
    }

    @Test
    void anAnswerThatComesMuchLaterDoesNotBelongToTheCommand() {
        EarlyCommands.worldJoined(0);
        EarlyCommands.commandSent("hub", 1_000, false);
        assertNotNull(EarlyCommands.cooldownAnswer(ANSWER_4, 1_000 + EarlyCommands.ANSWER_WINDOW_MILLIS));
        EarlyCommands.resetForTests();
        EarlyCommands.commandSent("hub", 1_000, false);
        assertNull(EarlyCommands.cooldownAnswer(ANSWER_4, 1_001 + EarlyCommands.ANSWER_WINDOW_MILLIS));
    }

    @Test
    void aCommandIsSentAgainAtMostTwice() {
        EarlyCommands.worldJoined(0);
        EarlyCommands.commandSent("warp hub", 100, false);
        assertNotNull(EarlyCommands.cooldownAnswer(ANSWER_4, 200));
        // The mod sends it again itself: the same command, not a new one
        EarlyCommands.commandSent("warp hub", 4_600, true);
        assertNotNull(EarlyCommands.cooldownAnswer(ANSWER_4, 4_700));
        EarlyCommands.commandSent("warp hub", 9_200, true);
        assertNull(EarlyCommands.cooldownAnswer(ANSWER_4, 9_300), "the third answer stays: this ends a loop that the server keeps triggering");
    }

    @Test
    void aNewlyTypedCommandStartsCountingAgain() {
        EarlyCommands.worldJoined(0);
        EarlyCommands.commandSent("hub", 100, false);
        EarlyCommands.cooldownAnswer(ANSWER_4, 200);
        EarlyCommands.commandSent("hub", 4_600, true);
        EarlyCommands.cooldownAnswer(ANSWER_4, 4_700);
        EarlyCommands.commandSent("is", 5_000, false);
        assertEquals("is", EarlyCommands.cooldownAnswer(ANSWER_4, 5_100).command(), "a typed command replaces the remembered one and resets the counter");
    }

    @Test
    void anOwnResendKeepsTheCommandButRefreshesTheTime() {
        EarlyCommands.worldJoined(0);
        EarlyCommands.commandSent("hub", 100, false);
        EarlyCommands.cooldownAnswer(ANSWER_4, 200);
        EarlyCommands.commandSent("hub", 9_000, true);
        EarlyCommands.Retry retry = EarlyCommands.cooldownAnswer("You may only use this command after 20s on the server!", 9_100);
        assertNotNull(retry, "the time of the answer counts from the own send");
        assertEquals("hub", retry.command());
    }

    @Test
    void aNewWorldDropsEverythingThatWaits() {
        EarlyCommands.worldJoined(0);
        EarlyCommands.commandSent("hub", 100, false);
        EarlyCommands.cooldownAnswer(ANSWER_4, 200);
        assertEquals(1, EarlyCommands.pendingForTests());
        EarlyCommands.worldJoined(2_000);
        assertEquals(0, EarlyCommands.pendingForTests(), "the waiting ones belonged to the old world");
        assertNull(EarlyCommands.cooldownAnswer(ANSWER_4, 2_100), "the remembered command also only applies in its world");
    }

    @Test
    void theRemainingTimeIsNeverNegative() {
        EarlyCommands.worldJoined(0);
        EarlyCommands.commandSent("hub", 9_900, false);
        EarlyCommands.Retry retry = EarlyCommands.cooldownAnswer(ANSWER_4, 10_000);
        assertEquals(10_000 + EarlyCommands.MARGIN_MILLIS, retry.dueAt(), "the cooldown is long over: only the reserve");
        assertEquals(1, retry.seconds(), "at least one second in the hint");
    }

    @Test
    void severalWaitingCommandsGoOutOneAfterAnotherWithAGap() {
        EarlyCommands.worldJoined(0);
        EarlyCommands.commandSent("hub", 100, false);
        EarlyCommands.cooldownAnswer(ANSWER_4, 150);
        EarlyCommands.commandSent("is", 160, false);
        EarlyCommands.cooldownAnswer(ANSWER_4, 170);
        assertEquals(2, EarlyCommands.pendingForTests());
        List<String> sent = new ArrayList<>();
        long due = 170 + 3_830 + EarlyCommands.MARGIN_MILLIS;
        EarlyCommands.step(due + 100, sent::add);
        EarlyCommands.step(due + 200, sent::add);
        assertEquals(List.of("hub"), sent, "the second one waits out the gap");
        EarlyCommands.step(due + 100 + EarlyCommands.GAP_MILLIS, sent::add);
        assertEquals(List.of("hub", "is"), sent);
    }

    @Test
    void theNoteNamesTheCommandAndTheSeconds() {
        assertEquals("Cannot execute /warp hub yet. Running it in 3 seconds.", EarlyCommands.note("warp hub", 3));
        assertEquals("Cannot execute /is yet. Running it in 1 second.", EarlyCommands.note("is", 1));
    }

    @Test
    void offFromTheStartAndTheLineStaysWhileOff() {
        assertFalse(new ModConfig().misc.preventEarlyCommands);
        EarlyCommands.worldJoined(0);
        EarlyCommands.commandSent("hub", 100, false);
        assertFalse(EarlyCommands.hides(ANSWER_4), "with the switch off, Hypixel's line stays in chat");
        assertEquals(0, EarlyCommands.pendingForTests(), "and nothing gets scheduled");
    }

    @Test
    void theMenuOptionNamesTheSourceAndStaysShort() throws NoSuchFieldException {
        ConfigOption option = ModConfig.MiscCategory.class.getField("preventEarlyCommands").getAnnotation(ConfigOption.class);
        assertNotNull(option);
        assertEquals("Prevent early commands", option.name());
        assertTrue(option.desc().contains("Idea from SkyHanni."));
        assertTrue(option.desc().length() <= 163, "descriptions stay short: " + option.desc().length());
    }
}
