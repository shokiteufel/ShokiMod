package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dojo > Force helper (requested by the user, 6.12.; rules from Skyblocker): which zombies cost points, how the time above them runs and looks, when the helper
 * works. The writing above the zombies and the outline need the game; the pure parts are here.
 */
class DojoForceTest {

    private static final String START = "[NPC] Master Tao: Ahhh, here we go! Let's get you into the Arena.";
    private static final long NOW = 5_000_000L;
    private ModConfig saved;

    @BeforeEach
    void vorher() {
        saved = ModConfig.INSTANCE;
        ModConfig.INSTANCE = new ModConfig();
        DojoState.reset();
        DojoForce.clear();
    }

    @AfterEach
    void nachher() {
        ModConfig.INSTANCE = saved;
        DojoState.reset();
        DojoForce.clear();
    }

    // ------------------------------------------------------------------ minus zombies

    @Test
    void aMinusInTheNameMeansItCostsPoints() {
        assertTrue(DojoForce.isNegative("-30"));
        assertTrue(DojoForce.isNegative("§c-30"), "with colour code");
        assertTrue(DojoForce.isNegative("§c-§l30"));
        assertTrue(DojoForce.isNegative("Zombie -10 points"));
    }

    @Test
    void anythingWithoutAMinusIsNotNegative() {
        assertFalse(DojoForce.isNegative("+30"));
        assertFalse(DojoForce.isNegative("§a+30"));
        assertFalse(DojoForce.isNegative("30"));
        assertFalse(DojoForce.isNegative(""));
        assertFalse(DojoForce.isNegative(null));
        assertFalse(DojoForce.isNegative("§-"), "a colour code character is not a minus in the name");
    }

    // ------------------------------------------------------------------ time

    @Test
    void theTimeCountsDownAndNeverGoesBelowZero() {
        assertEquals(10.1f, DojoForce.secondsLeft(NOW + 10_100L, NOW), 1e-4f);
        assertEquals(1.5f, DojoForce.secondsLeft(NOW + 1_500L, NOW), 1e-4f);
        assertEquals(0f, DojoForce.secondsLeft(NOW, NOW), 1e-6f);
        assertEquals(0f, DojoForce.secondsLeft(NOW - 3_000L, NOW), 1e-6f, "expired: never below zero");
    }

    @Test
    void theTextHasOneDecimalAlwaysWithADot() {
        assertEquals("10.1", DojoForce.text(10.1f));
        assertEquals("0.0", DojoForce.text(0f));
        assertEquals("2.5", DojoForce.text(2.5f));
        assertEquals("3.0", DojoForce.text(3f));
    }

    @Test
    void theColourGoesFromGreenThroughYellowToRed() {
        int green = DojoForce.colour(5f);
        int yellow = DojoForce.colour(0.5f);
        int red = DojoForce.colour(0f);
        assertEquals(green, DojoForce.colour(1.01f), "above one second green");
        assertEquals(yellow, DojoForce.colour(1f), "exactly one second is already yellow");
        assertEquals(yellow, DojoForce.colour(0.01f));
        assertEquals(red, DojoForce.colour(-1f));
        assertTrue(green != yellow && yellow != red && green != red, "three different colours");
    }

    @Test
    void theTimeOfAZombieStartsOnceAndAHitStartsItAgain() {
        assertTrue(DojoForce.track(42, NOW), "the time starts");
        assertEquals(NOW + DojoForce.LIFETIME_MS, DojoForce.expiresAtOf(42));
        assertFalse(DojoForce.track(42, NOW + 4_000L), "whoever already has a time does not get it anew");
        assertEquals(NOW + DojoForce.LIFETIME_MS, DojoForce.expiresAtOf(42));
        assertTrue(DojoForce.hit(42, NOW + 4_000L), "a hit resets it");
        assertEquals(NOW + 4_000L + DojoForce.LIFETIME_MS, DojoForce.expiresAtOf(42));
    }

    @Test
    void aHitOnAZombieWithoutATimeStartsNothing() {
        assertFalse(DojoForce.hit(7, NOW), "a zombie the mod has never seen");
        assertNull(DojoForce.expiresAtOf(7));
    }

    @Test
    void theLifetimeIsTheOneOfSkyblocker() {
        assertEquals(10_100L, DojoForce.LIFETIME_MS);
    }

    @Test
    void aNewTestForgetsTheNumbersOfTheOldOne() {
        DojoForce.syncGeneration(1);
        DojoForce.track(42, NOW);
        assertFalse(DojoForce.syncGeneration(1), "same number: nothing to do");
        assertEquals(NOW + DojoForce.LIFETIME_MS, DojoForce.expiresAtOf(42));
        assertTrue(DojoForce.syncGeneration(2), "a different number: new test");
        assertNull(DojoForce.expiresAtOf(42), "the game numbers are reused: nothing from the old test may remain");
    }

    // ------------------------------------------------------------------ when the helper works

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfForce() {
        assertFalse(DojoForce.active(), "switch off");
        ModConfig.INSTANCE.dojo.force = true;
        assertFalse(DojoForce.active(), "not in the arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoForce.active(), "the test has not been named yet");
        DojoState.onChatMessage("  Test of Discipline OBJECTIVES");
        assertFalse(DojoForce.active(), "a different test");
        DojoState.reset();
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Force OBJECTIVES");
        assertTrue(DojoForce.active());
        DojoState.onChatMessage("  CHALLENGE FAILED");
        assertFalse(DojoForce.active(), "test over");
    }

    @Test
    void theSwitchOf263StopsItAndTheTwoHelpersDoNotDisturbEachOther() {
        ModConfig.INSTANCE.dojo.force = true;
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Force OBJECTIVES");
        assertTrue(DojoForce.active());
        assertFalse(DojoDiscipline.active(), "the other helper is off and the test is not its own");
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoForce.active(), "with the 26.3 switch off the helper rests, the setting remains");
        assertTrue(ModConfig.INSTANCE.dojo.force);
    }
}
