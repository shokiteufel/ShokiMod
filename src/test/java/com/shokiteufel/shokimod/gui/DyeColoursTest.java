package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.util.VincentRotation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class DyeColoursTest {

    @Test
    void everyDyeOfTheRotationHasItsColour() {
        for (String dye : VincentRotation.DYES) assertNotEquals(0xFFFFFFFF, DyeColours.of(dye), dye);
    }

    @Test
    void onlyDarkColoursAreLightened() {
        assertEquals(0xFFB2FFFF, DyeColours.of("Celeste"));
        assertNotEquals(0xFF301934, DyeColours.of("Dark Purple"));
    }
}
