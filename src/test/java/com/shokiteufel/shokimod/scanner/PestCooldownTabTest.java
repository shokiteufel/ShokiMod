package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.scanner.PestCooldownTab.Kind;
import com.shokiteufel.shokimod.scanner.PestCooldownTab.Reading;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Pest timer (2.9.8): Der Cooldown aus dem Widget "Pests" der Tab-Liste. Die Zeilen sind die REGEX-TEST-Zeilen von SkyHanni (PestSpawnTimer): " Cooldown: READY", " Cooldown: 1m 58s",
 * " Cooldown: 1m", " Cooldown: 58s", " Cooldown: MAX PESTS", " Alive: 8".
 */
class PestCooldownTabTest {

    // ------------------------------------------------------------------ eine Zeile "Cooldown:"

    @Test
    void minutesAndSecondsAreAdded() {
        assertEquals(new Reading(Kind.SECONDS, 118), PestCooldownTab.parseCooldown(" Cooldown: 1m 58s"));
        assertEquals(new Reading(Kind.SECONDS, 62), PestCooldownTab.parseCooldown("Cooldown: 1m 2s"));
        assertEquals(new Reading(Kind.SECONDS, 130), PestCooldownTab.parseCooldown("Cooldown: 2m 10s"));
    }

    @Test
    void minutesAloneAndSecondsAloneAreRead() {
        assertEquals(new Reading(Kind.SECONDS, 60), PestCooldownTab.parseCooldown(" Cooldown: 1m"));
        assertEquals(new Reading(Kind.SECONDS, 58), PestCooldownTab.parseCooldown(" Cooldown: 58s"));
        assertEquals(new Reading(Kind.SECONDS, 5), PestCooldownTab.parseCooldown("Cooldown: 5s"));
    }

    @Test
    void readyAndMaxPestsAreKinds() {
        assertEquals(new Reading(Kind.READY, 0), PestCooldownTab.parseCooldown(" Cooldown: READY"));
        assertEquals(new Reading(Kind.MAX_PESTS, 0), PestCooldownTab.parseCooldown(" Cooldown: MAX PESTS"));
    }

    @Test
    void textAfterTheTimeDoesNotMatter() {
        assertEquals(new Reading(Kind.SECONDS, 118), PestCooldownTab.parseCooldown("Cooldown: 1m 58s (reduced)"));
    }

    @Test
    void aLineThatSaysNothingReadableGivesNone() {
        assertNull(PestCooldownTab.parseCooldown(null));
        assertNull(PestCooldownTab.parseCooldown(""));
        assertNull(PestCooldownTab.parseCooldown("Cooldown:"));
        assertNull(PestCooldownTab.parseCooldown("Cooldown: soon"));
        assertNull(PestCooldownTab.parseCooldown("Cooldown: ???"));
        assertNull(PestCooldownTab.parseCooldown("Alive: 3"));
        assertNull(PestCooldownTab.parseCooldown("Spray Cooldown: 1m"), "nur eine Zeile, die mit Cooldown anfaengt");
    }

    // ------------------------------------------------------------------ Alive

    @Test
    void theNumberOfAlivePestsIsRead() {
        assertEquals(8, PestCooldownTab.aliveOf(" Alive: 8"));
        assertEquals(0, PestCooldownTab.aliveOf("Alive: 0"));
        assertEquals(-1, PestCooldownTab.aliveOf("Alive: many"));
        assertEquals(-1, PestCooldownTab.aliveOf("Cooldown: 5s"));
        assertEquals(-1, PestCooldownTab.aliveOf(null));
    }

    // ------------------------------------------------------------------ das Widget in der Liste

    @Test
    void theCooldownUnderThePestsHeaderIsRead() {
        List<String> lines = List.of("Area: Garden", "Pests: (3)", " Alive: 3", " Infested Plots: 4, 5", " Cooldown: 1m 58s", "Spray: None");
        assertEquals(new Reading(Kind.SECONDS, 118), PestCooldownTab.read(lines));
    }

    @Test
    void readyIsRead() {
        assertEquals(new Reading(Kind.READY, 0), PestCooldownTab.read(List.of("Pests:", " Alive: 0", " Cooldown: READY")));
    }

    @Test
    void eightAlivePestsMeanMaxPestsWhateverTheCooldownLineSays() {
        // Hypixel schickt das Widget manchmal nur zum Teil: SkyHanni prueft "Alive: 8" zuerst
        assertEquals(new Reading(Kind.MAX_PESTS, 0), PestCooldownTab.read(List.of("Pests: (8)", " Alive: 8", " Cooldown: 1m")));
        assertEquals(new Reading(Kind.MAX_PESTS, 0), PestCooldownTab.read(List.of("Pests: (8)", " Alive: 8")));
    }

    @Test
    void aCooldownLineOutsideTheWidgetIsNotThePestCooldown() {
        List<String> lines = List.of("Area: Garden", "Spray: 1m", "Cooldown: 2m", "Pest Traps: 1/3");
        assertNull(PestCooldownTab.read(lines), "ohne die Ueberschrift 'Pests:' gehoert die Zeile einem anderen Widget");
    }

    @Test
    void aCooldownTooFarBehindTheHeaderIsNotTaken() {
        List<String> lines = List.of("Pests:", "a", "b", "c", "d", "e", "f", "g", " Cooldown: 5s");
        assertNull(PestCooldownTab.read(lines), "mehr als sechs Zeilen dahinter gehoert nicht mehr dazu");
    }

    @Test
    void theWidgetWithoutACooldownLineGivesNone() {
        assertNull(PestCooldownTab.read(List.of("Pests:", " Alive: 2")));
        assertNull(PestCooldownTab.read(List.of()));
        assertNull(PestCooldownTab.read(List.of("Area: Garden")));
    }

    @Test
    void blankLinesInTheWidgetAreSkipped() {
        assertEquals(new Reading(Kind.SECONDS, 30), PestCooldownTab.read(List.of("Pests:", "", " Alive: 1", "  ", " Cooldown: 30s")));
    }
}
