package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VincentRotationTest {

    /** What /dyes showed in the game */
    @Test
    void theYearsReadInTheGame() {
        assertEquals(new VincentRotation.Year(528, "Fossil", "Pearlescent", "Necron"), sorted(528, "Pearlescent", "Necron"));
        assertEquals(new VincentRotation.Year(529, "Flame", "Bone", "Midnight"), sorted(529, "Bone", "Midnight"));
        assertEquals(3, VincentRotation.of(531).factor("Cyclamen"));
        assertEquals(2, VincentRotation.of(531).factor("Mango"));
        assertEquals(new VincentRotation.Year(532, "Frostbitten", "Treasure", "Fossil"), sorted(532, "Treasure", "Fossil"));
        assertEquals(new VincentRotation.Year(533, "Celadon", "Midnight", "Cyclamen"), sorted(533, "Midnight", "Cyclamen"));
        assertEquals(new VincentRotation.Year(534, "Frostbitten", "Brass", "Emerald"), sorted(534, "Brass", "Emerald"));
    }

    /** The calculated year with its two 2x dyes in the order named here - the order of those two says nothing */
    private static VincentRotation.Year sorted(int year, String first, String second) {
        VincentRotation.Year of = VincentRotation.of(year);
        return of.factor(first) == 2 && of.factor(second) == 2 ? new VincentRotation.Year(year, of.triple(), first, second) : of;
    }

    @Test
    void theYearsOfOneDye() {
        assertEquals(List.of(568, 602), VincentRotation.years("Treasure", 3, 534, 2));
        assertEquals(List.of(556, 578, 586), VincentRotation.years("Treasure", 2, 534, 3));
        assertEquals(List.of(), VincentRotation.years("Nothing", 2, 534, 1));
    }

    @Test
    void autofillPutsTheBeginningFirst() {
        assertEquals(List.of("Aquamarine"), VincentRotation.suggestions("Aq"));
        assertEquals("Mango", VincentRotation.suggestions("ma").getFirst());
        assertEquals(List.of("Treasure"), VincentRotation.suggestions("treasure dye"));
        assertEquals(List.of(), VincentRotation.suggestions(" "));
    }
}
