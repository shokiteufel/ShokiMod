package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Experiments (seit 2.12.3): woran die Mod das Fenster erkennt und wann ein Klick gesperrt wird. Die Plaetze aus den Paketen und das Sperren selbst brauchen das Spiel. */
class ExperimentTableTest {

    @Test
    void theChronomatronWindowIsRecognisedByItsTitle() {
        assertTrue(ExperimentTable.isChronomatronTitle("Chronomatron (High)"));
        assertTrue(ExperimentTable.isChronomatronTitle("Chronomatron (Grand)"));
        assertTrue(ExperimentTable.isChronomatronTitle("Chronomatron (Supreme)"));
        assertTrue(ExperimentTable.isChronomatronTitle("Chronomatron (Transcendent)"));
        assertTrue(ExperimentTable.isChronomatronTitle("Chronomatron (Metaphysical)"));
    }

    @Test
    void otherWindowsAreNotTheChronomatron() {
        assertFalse(ExperimentTable.isChronomatronTitle("Chronomatron"), "ohne die Stufe");
        assertFalse(ExperimentTable.isChronomatronTitle("Ultrasequencer (High)"));
        assertFalse(ExperimentTable.isChronomatronTitle("Superpairs (High)"));
        assertFalse(ExperimentTable.isChronomatronTitle("Experimentation Table"));
        assertFalse(ExperimentTable.isChronomatronTitle("Chronomatron (High) extra"));
        assertFalse(ExperimentTable.isChronomatronTitle("My Chronomatron (High)"));
        assertFalse(ExperimentTable.isChronomatronTitle(""));
        assertFalse(ExperimentTable.isChronomatronTitle(null));
    }

    @Test
    void theUltrasequencerWindowIsRecognisedByItsTitle() {
        assertTrue(ExperimentTable.isUltrasequencerTitle("Ultrasequencer (High)"));
        assertTrue(ExperimentTable.isUltrasequencerTitle("Ultrasequencer (Metaphysical)"));
        assertTrue(ExperimentTable.isUltrasequencerTitle("Ultrasequencer (Transcendent)"));
    }

    @Test
    void otherWindowsAreNotTheUltrasequencer() {
        assertFalse(ExperimentTable.isUltrasequencerTitle("Ultrasequencer"), "ohne die Stufe");
        assertFalse(ExperimentTable.isUltrasequencerTitle("Chronomatron (High)"));
        assertFalse(ExperimentTable.isUltrasequencerTitle("Superpairs (High)"));
        assertFalse(ExperimentTable.isUltrasequencerTitle("Ultrasequencer (High) extra"));
        assertFalse(ExperimentTable.isUltrasequencerTitle(""));
        assertFalse(ExperimentTable.isUltrasequencerTitle(null));
    }

    @Test
    void theSuperpairsWindowIsRecognisedByItsTitle() {
        assertTrue(ExperimentTable.isSuperpairsTitle("Superpairs (High)"));
        assertTrue(ExperimentTable.isSuperpairsTitle("Superpairs (Metaphysical)"));
        assertFalse(ExperimentTable.isSuperpairsTitle("Superpairs"), "ohne die Stufe");
        assertFalse(ExperimentTable.isSuperpairsTitle("Chronomatron (High)"));
        assertFalse(ExperimentTable.isSuperpairsTitle("Ultrasequencer (High)"));
        assertFalse(ExperimentTable.isSuperpairsTitle("Superpairs (High) extra"));
        assertFalse(ExperimentTable.isSuperpairsTitle(null));
    }

    @Test
    void onlyAWrongClickIsBlockedAndOnlyWithTheSwitchOn() {
        assertTrue(ExperimentTable.shouldBlock(true, true));
        assertFalse(ExperimentTable.shouldBlock(true, false), "Sperre aus: der falsche Klick geht durch");
        assertFalse(ExperimentTable.shouldBlock(false, true), "kein falscher Klick: nichts sperren");
        assertFalse(ExperimentTable.shouldBlock(false, false));
    }
}
