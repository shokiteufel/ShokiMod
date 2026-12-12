package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.GlassColour;
import com.shokiteufel.shokimod.dungeonkarte.Raster;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "I hate doors" (from NoammAddons): where a door is, according to its calculation - from the corner of the first room on in steps of 16 blocks,
 * a place is a door if row and column together are odd, three blocks wide, height 69 to 72 - and that nothing is replaced by default.
 */
class IHateDoorsTest {

    private static final int START = Raster.START;   // centre of the first room: -185

    @Test
    void theDoorBetweenTheFirstTwoRoomsOfTheFirstRowIsFoundOnAllThreeBlocksAcrossAndInAllFourHeights() {
        int x = START + 16;     // between room 0 and room 1 of the first row
        int z = START;
        for (int y = 69; y <= 72; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    assertTrue(IHateDoors.tuerPlatz(x + dx, y, z + dz), x + dx + "," + y + "," + (z + dz));
                }
            }
        }
    }

    @Test
    void theDoorIsOnlyThreeBlocksWideAndFourHigh() {
        int x = START + 16;
        int z = START;
        assertFalse(IHateDoors.tuerPlatz(x + 2, 70, z), "one block next to it: wall or room");
        assertFalse(IHateDoors.tuerPlatz(x - 2, 70, z));
        assertFalse(IHateDoors.tuerPlatz(x, 70, z + 2));
        assertFalse(IHateDoors.tuerPlatz(x, 68, z), "below the door");
        assertFalse(IHateDoors.tuerPlatz(x, 73, z), "above the door");
    }

    @Test
    void aRoomPlaceIsNeverADoor() {
        // room centres: even row and even column
        for (int zeile = 0; zeile <= 10; zeile += 2) {
            for (int spalte = 0; spalte <= 10; spalte += 2) {
                assertFalse(IHateDoors.tuerPlatz(START + spalte * 16, 70, START + zeile * 16), "Raum " + zeile + "/" + spalte);
            }
        }
    }

    @Test
    void everyOddPlaceOfTheGridIsADoorAndTheCountIsSixty() {
        int tueren = 0;
        for (int zeile = 0; zeile <= 10; zeile++) {
            for (int spalte = 0; spalte <= 10; spalte++) {
                boolean tuer = IHateDoors.tuerPlatz(START + spalte * 16, 70, START + zeile * 16);
                assertEquals(((zeile + spalte) & 1) != 0, tuer, zeile + "/" + spalte);
                if (tuer) tueren++;
            }
        }
        assertEquals(60, tueren, "a 6 by 6 grid has 60 door places (60 of 121 places are odd)");
    }

    @Test
    void outsideTheGridThereAreNoDoors() {
        assertFalse(IHateDoors.tuerPlatz(START - 20, 70, START + 16));
        assertFalse(IHateDoors.tuerPlatz(START + 16, 70, START - 20));
        assertFalse(IHateDoors.tuerPlatz(START + 10 * 16 + 20, 70, START + 16));
        assertFalse(IHateDoors.tuerPlatz(START + 16, 70, START + 10 * 16 + 20));
    }

    @Test
    void theLastDoorOfTheGridIsStillFound() {
        // row 9, column 10: odd sum, right at the edge of the grid
        assertTrue(IHateDoors.tuerPlatz(START + 10 * 16 + 1, 70, START + 9 * 16 - 1));
    }

    @Test
    void nothingIsReplacedByDefault() {
        // Nothing is configured by default: the block is returned unchanged without even being looked at (null would otherwise be an error)
        assertNull(IHateDoors.renderState(START + 16, 70, START, null));
    }

    @Test
    void theSettingsAreOffByDefaultAndTheColoursAreTheOnesOfNoammAddons() {
        ModConfig.IHateDoorsCategory c = new ModConfig.IHateDoorsCategory();
        assertFalse(c.enabled);
        assertFalse(c.glassEntrance);
        assertFalse(c.glassWither);
        assertFalse(c.glassBlood);
        assertEquals(GlassColour.WHITE, c.entranceGlass, "Entrance: weiss");
        assertEquals(GlassColour.BLACK, c.witherGlass, "Wither: black");
        assertEquals(GlassColour.RED, c.bloodGlass, "Blood: rot");
    }

    @Test
    void theGlassListIsTheOneOfNoammAddons() {
        assertEquals(17, GlassColour.values().length, "the ordinary glass and the 16 colours");
        assertEquals(GlassColour.DEFAULT, GlassColour.values()[0]);
        assertEquals("glass", GlassColour.DEFAULT.blockId());
        assertEquals("light_blue_stained_glass", GlassColour.LIGHT_BLUE.blockId());
        assertEquals("light_gray_stained_glass", GlassColour.LIGHT_GRAY.blockId());
        for (GlassColour g : GlassColour.values()) {
            if (g == GlassColour.DEFAULT) continue;
            assertTrue(g.blockId().endsWith("_stained_glass"), g.name());
            assertEquals(g.name().toLowerCase(java.util.Locale.ROOT) + "_stained_glass", g.blockId());
        }
        assertEquals("Light Blue", GlassColour.LIGHT_BLUE.toString(), "that is how it appears in the dropdown");
    }
}
