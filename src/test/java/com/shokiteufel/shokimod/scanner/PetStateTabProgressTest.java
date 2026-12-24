package com.shokiteufel.shokimod.scanner;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PetStateTabProgressTest {

    @Test
    void theProgressIsReadFromTheTabLine() {
        assertArrayEquals(new double[] {669.6, 730, 91.7}, PetState.tabProgress("669.6/730 XP (91.7%)"), 1e-9);
        assertArrayEquals(new double[] {33915, 179700, 18.9}, PetState.tabProgress("33,915/179.7k XP (18.9%)"), 1e-9);
        assertNull(PetState.tabProgress("+171,772.5 XP"));
        assertNull(PetState.tabProgress("MAX LEVEL"));
    }
}
