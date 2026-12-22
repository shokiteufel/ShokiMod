package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PetCandyNumbersTest {

    @Test
    void theCandyComesFromThePetsOwnData() {
        assertEquals(5, PetCandyNumbers.candyOfInfo("{\"type\":\"ENDERMAN\",\"active\":false,\"exp\":1234.5,\"tier\":\"EPIC\",\"candyUsed\":5}"));
        assertEquals(0, PetCandyNumbers.candyOfInfo("{\"type\":\"ENDERMAN\",\"candyUsed\":0}"));
        assertEquals(-1, PetCandyNumbers.candyOfInfo("{\"type\":\"ENDERMAN\"}"));
        assertEquals(-1, PetCandyNumbers.candyOfInfo(""));
        assertEquals(-1, PetCandyNumbers.candyOfInfo("not json {"));
    }

    @Test
    void theDescriptionIsTheSecondWay() {
        assertEquals(10, PetCandyNumbers.candyOfLore(List.of("Combat Pet", "", "(10/10) Pet Candy Used", "", "LEGENDARY")));
        assertEquals(-1, PetCandyNumbers.candyOfLore(List.of("Combat Pet", "LEGENDARY")));
    }

    @Test
    void onlyTooltipIgnoresWhatTheDescriptionLeavesOut() {
        String info = "{\"candyUsed\":5}";
        assertEquals(5, PetCandyNumbers.candyOf(info, List.of("MAX LEVEL"), false));
        assertEquals(0, PetCandyNumbers.candyOf(info, List.of("MAX LEVEL"), true));
        assertEquals(5, PetCandyNumbers.candyOf(info, List.of("(5/10) Pet Candy Used"), true));
    }

    @Test
    void noCandyNoNumber() {
        assertNull(PetCandyNumbers.textOf(0));
        assertEquals("7", PetCandyNumbers.textOf(7));
    }
}
