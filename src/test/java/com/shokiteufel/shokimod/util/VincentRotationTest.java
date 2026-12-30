package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VincentRotationTest {

    @Test
    void theYearsOfThePublishedCalculation() {
        assertEquals(new VincentRotation.Year(533, "Celadon", "Midnight", "Cyclamen"), VincentRotation.of(533));
        assertEquals(new VincentRotation.Year(534, "Frostbitten", "Copper", "Emerald"), VincentRotation.of(534));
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
