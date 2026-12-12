package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Misc > Shorten /warp and Replace /warp is (2.4.16): what becomes of a typed command. */
class WarpCommandsTest {

    @Test
    void aWarpNameAloneBecomesAWarpCommand() {
        assertEquals("warp wizard", WarpCommands.replacement("wizard", true, false, false));
        assertEquals("warp hub", WarpCommands.replacement("hub", true, false, false));
        assertEquals("warp dungeon_hub", WarpCommands.replacement("dungeon_hub", true, false, false));
        assertEquals("warp nucleus", WarpCommands.replacement("nucleus", true, true, false));
    }

    @Test
    void capitalsAndTrailingSpacesDoNotMatter() {
        assertEquals("warp wizard", WarpCommands.replacement("Wizard", true, false, false));
        assertEquals("warp wizard", WarpCommands.replacement("wizard  ", true, false, false));
    }

    @Test
    void nothingChangesWhenTheSwitchIsOff() {
        assertNull(WarpCommands.replacement("wizard", false, false, false));
        assertNull(WarpCommands.replacement("wizard", false, true, false), "Replace /warp is applies only to /warp is");
    }

    @Test
    void anythingBehindTheNameKeepsTheCommandAsItIs() {
        assertNull(WarpCommands.replacement("wizard now", true, false, false));
        assertNull(WarpCommands.replacement("warp wizard", true, false, false), "the correct command stays");
        assertNull(WarpCommands.replacement("shoki", true, false, false), "not a warp");
        assertNull(WarpCommands.replacement("", true, true, false));
        assertNull(WarpCommands.replacement(null, true, true, false));
    }

    @Test
    void jerryStaysJerryOnThePrivateIsland() {
        assertNull(WarpCommands.replacement("jerry", true, false, true));
        assertEquals("warp jerry", WarpCommands.replacement("jerry", true, false, false));
        assertEquals("warp wizard", WarpCommands.replacement("wizard", true, false, true), "only jerry is excluded");
    }

    @Test
    void warpIsBecomesIs() {
        assertEquals("is", WarpCommands.replacement("warp is", false, true, false));
        assertEquals("is", WarpCommands.replacement("Warp IS", true, true, false));
        assertNull(WarpCommands.replacement("warp is", true, false, false), "without the second switch it stays");
        assertNull(WarpCommands.replacement("warp island", false, true, false));
    }

    @Test
    void golemBecomesWarpGolem() {
        // Since 2.9.9: "/golem" goes to the Golemforge ("Spawn"), like the other warps without anything after it
        assertEquals("warp golem", WarpCommands.replacement("golem", true, false, false));
        assertEquals("warp golem", WarpCommands.replacement("Golem", true, false, false));
        assertEquals("warp golem", WarpCommands.replacement("golem  ", true, false, false));
        assertEquals("warp golem", WarpCommands.replacement("golem", true, false, true), "also on the private island: only jerry is excluded");
        assertNull(WarpCommands.replacement("golem", false, false, false), "without the switch it stays");
        assertNull(WarpCommands.replacement("golem now", true, false, false), "with something after it it stays");
        assertNull(WarpCommands.replacement("warp golem", true, false, false), "the correct command stays");
    }

    @Test
    void golemIsSuggestedBehindWarpToo() {
        assertTrue(WarpCommands.warps().contains("golem"), "the suggestions after /warp come from the same list");
        assertTrue(WarpCommands.warps().indexOf("gold") < WarpCommands.warps().indexOf("golem"), "alphabetisch");
    }

    @Test
    void restAndRestlessBecomeWarpRestless() {
        assertEquals("warp restless", WarpCommands.replacement("rest", true, false, false));
        assertEquals("warp restless", WarpCommands.replacement("Rest ", true, false, false));
        assertEquals("warp restless", WarpCommands.replacement("restless", true, false, false));
        assertNull(WarpCommands.replacement("rest", false, false, false), "without the switch it stays");
        assertNull(WarpCommands.replacement("rest now", true, false, false), "with something after it it stays");
        assertNull(WarpCommands.replacement("warp restless", true, false, false), "the correct command stays");
        assertTrue(WarpCommands.warps().contains("restless"), "also as a suggestion after /warp");
        assertFalse(WarpCommands.warps().contains("rest"), "the short form is not a warp name");
    }

    @Test
    void theListHasAllNinetyEightWarps() {
        assertEquals(98, WarpCommands.WARPS.size(), "the 96 from SkyHanni, golem and restless");
        for (String name : new String[] {"arachne", "hub", "da", "nucleus", "workshop", "wizard", "dhub", "kuudra", "museum", "golem", "restless"}) {
            assertTrue(WarpCommands.WARPS.contains(name), name);
        }
        assertFalse(WarpCommands.WARPS.contains("is"), "is is a command of its own");
        for (String name : WarpCommands.WARPS) {
            assertEquals(name, name.toLowerCase(), "the list is in lower case, that is how it is compared");
        }
    }
}
