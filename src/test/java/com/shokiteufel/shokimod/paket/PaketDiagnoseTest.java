package com.shokiteufel.shokimod.paket;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Checks how the diagnostics file is read (the switch for the diagnostics without launch options). */
class PaketDiagnoseTest {
    @Test
    void theFirstLineWithContentThatIsNoCommentIsTheMode() {
        assertEquals("zaehlen,alle", PaketDiagnose.modusAusZeilen(List.of("# Kommentar", "", "  Zaehlen,Alle  ", "ablauf")));
    }

    @Test
    void aByteOrderMarkBeforeACommentDoesNotTurnTheCommentIntoAMode() {
        // Exactly the case from the first 26.1.2 test: PowerShell and Notepad write a BOM at the start of the file
        assertEquals("zaehlen,ablauf", PaketDiagnose.modusAusZeilen(List.of("﻿# Diagnose der Paket-Schicht", "zaehlen,ablauf")));
    }

    @Test
    void aByteOrderMarkDirectlyBeforeTheModeIsIgnored() {
        assertEquals("zaehlen", PaketDiagnose.modusAusZeilen(List.of("﻿zaehlen")));
    }

    @Test
    void aFileWithOnlyCommentsAndBlanksSwitchesTheDiagnosisOff() {
        assertEquals("", PaketDiagnose.modusAusZeilen(List.of("# nur Kommentar", "   ", "")));
        assertEquals("", PaketDiagnose.modusAusZeilen(List.of()));
    }
}
