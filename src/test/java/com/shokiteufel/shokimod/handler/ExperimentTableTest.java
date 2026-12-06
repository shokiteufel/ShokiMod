package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.ChronomatronCore.Verdict;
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
    void onlyAWrongClickIsBlockedAndOnlyWithTheSwitchOn() {
        assertTrue(ExperimentTable.shouldBlock(Verdict.WRONG, true));
        assertFalse(ExperimentTable.shouldBlock(Verdict.WRONG, false), "Sperre aus: der falsche Klick geht durch");
        assertFalse(ExperimentTable.shouldBlock(Verdict.CORRECT, true));
        assertFalse(ExperimentTable.shouldBlock(Verdict.IGNORED, true), "nicht dran: nichts sperren");
    }
}
