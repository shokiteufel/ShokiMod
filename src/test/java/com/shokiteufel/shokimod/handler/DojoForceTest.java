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
 * Dojo > Force helper (Wunsch des Users, 6.12.; Regeln von Skyblocker): welche Zombies Punkte kosten, wie die Zeit ueber ihnen laeuft und aussieht, wann der Helfer
 * arbeitet. Das Schreiben ueber den Zombies und der Umriss brauchen das Spiel; hier stehen die reinen Teile.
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

    // ------------------------------------------------------------------ Minus-Zombies

    @Test
    void aMinusInTheNameMeansItCostsPoints() {
        assertTrue(DojoForce.isNegative("-30"));
        assertTrue(DojoForce.isNegative("§c-30"), "mit Farbcode");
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
        assertFalse(DojoForce.isNegative("§-"), "ein Farbcode-Zeichen ist kein Minus im Namen");
    }

    // ------------------------------------------------------------------ Zeit

    @Test
    void theTimeCountsDownAndNeverGoesBelowZero() {
        assertEquals(10.1f, DojoForce.secondsLeft(NOW + 10_100L, NOW), 1e-4f);
        assertEquals(1.5f, DojoForce.secondsLeft(NOW + 1_500L, NOW), 1e-4f);
        assertEquals(0f, DojoForce.secondsLeft(NOW, NOW), 1e-6f);
        assertEquals(0f, DojoForce.secondsLeft(NOW - 3_000L, NOW), 1e-6f, "abgelaufen: nie unter null");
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
        assertEquals(green, DojoForce.colour(1.01f), "ueber einer Sekunde gruen");
        assertEquals(yellow, DojoForce.colour(1f), "genau eine Sekunde ist schon gelb");
        assertEquals(yellow, DojoForce.colour(0.01f));
        assertEquals(red, DojoForce.colour(-1f));
        assertTrue(green != yellow && yellow != red && green != red, "drei verschiedene Farben");
    }

    @Test
    void theTimeOfAZombieStartsOnceAndAHitStartsItAgain() {
        assertTrue(DojoForce.track(42, NOW), "die Zeit beginnt");
        assertEquals(NOW + DojoForce.LIFETIME_MS, DojoForce.expiresAtOf(42));
        assertFalse(DojoForce.track(42, NOW + 4_000L), "wer schon eine Zeit hat, bekommt sie nicht neu");
        assertEquals(NOW + DojoForce.LIFETIME_MS, DojoForce.expiresAtOf(42));
        assertTrue(DojoForce.hit(42, NOW + 4_000L), "ein Schlag setzt sie zurueck");
        assertEquals(NOW + 4_000L + DojoForce.LIFETIME_MS, DojoForce.expiresAtOf(42));
    }

    @Test
    void aHitOnAZombieWithoutATimeStartsNothing() {
        assertFalse(DojoForce.hit(7, NOW), "ein Zombie, den die Mod nie gesehen hat");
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
        assertFalse(DojoForce.syncGeneration(1), "dieselbe Zahl: nichts zu tun");
        assertEquals(NOW + DojoForce.LIFETIME_MS, DojoForce.expiresAtOf(42));
        assertTrue(DojoForce.syncGeneration(2), "eine andere Zahl: neuer Test");
        assertNull(DojoForce.expiresAtOf(42), "die Spiel-Nummern werden wiederverwendet: nichts aus dem alten Test darf bleiben");
    }

    // ------------------------------------------------------------------ wann der Helfer arbeitet

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfForce() {
        assertFalse(DojoForce.active(), "Schalter aus");
        ModConfig.INSTANCE.dojo.force = true;
        assertFalse(DojoForce.active(), "nicht in der Arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoForce.active(), "der Test ist noch nicht genannt");
        DojoState.onChatMessage("  Test of Discipline OBJECTIVES");
        assertFalse(DojoForce.active(), "ein anderer Test");
        DojoState.reset();
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Force OBJECTIVES");
        assertTrue(DojoForce.active());
        DojoState.onChatMessage("  CHALLENGE FAILED");
        assertFalse(DojoForce.active(), "Test zu Ende");
    }

    @Test
    void theSwitchOf263StopsItAndTheTwoHelpersDoNotDisturbEachOther() {
        ModConfig.INSTANCE.dojo.force = true;
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Force OBJECTIVES");
        assertTrue(DojoForce.active());
        assertFalse(DojoDiscipline.active(), "der andere Helfer ist aus und der Test nicht seiner");
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoForce.active(), "mit dem 26.3-Schalter aus ruht der Helfer, die Einstellung bleibt");
        assertTrue(ModConfig.INSTANCE.dojo.force);
    }
}
