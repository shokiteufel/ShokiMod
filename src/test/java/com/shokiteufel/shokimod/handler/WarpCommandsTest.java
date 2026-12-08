package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Misc > Shorten /warp und Replace /warp is (2.4.16): was aus einem getippten Befehl wird. */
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
        assertNull(WarpCommands.replacement("wizard", false, true, false), "Replace /warp is gilt nur fuer /warp is");
    }

    @Test
    void anythingBehindTheNameKeepsTheCommandAsItIs() {
        assertNull(WarpCommands.replacement("wizard now", true, false, false));
        assertNull(WarpCommands.replacement("warp wizard", true, false, false), "der richtige Befehl bleibt");
        assertNull(WarpCommands.replacement("shoki", true, false, false), "kein Warp");
        assertNull(WarpCommands.replacement("", true, true, false));
        assertNull(WarpCommands.replacement(null, true, true, false));
    }

    @Test
    void jerryStaysJerryOnThePrivateIsland() {
        assertNull(WarpCommands.replacement("jerry", true, false, true));
        assertEquals("warp jerry", WarpCommands.replacement("jerry", true, false, false));
        assertEquals("warp wizard", WarpCommands.replacement("wizard", true, false, true), "nur jerry ist ausgenommen");
    }

    @Test
    void warpIsBecomesIs() {
        assertEquals("is", WarpCommands.replacement("warp is", false, true, false));
        assertEquals("is", WarpCommands.replacement("Warp IS", true, true, false));
        assertNull(WarpCommands.replacement("warp is", true, false, false), "ohne den zweiten Schalter bleibt es");
        assertNull(WarpCommands.replacement("warp island", false, true, false));
    }

    @Test
    void golemBecomesWarpGolem() {
        // Seit 2.9.9: "/golem" geht zur Golemforge ("Spawn"), wie die anderen Warps ohne alles dahinter
        assertEquals("warp golem", WarpCommands.replacement("golem", true, false, false));
        assertEquals("warp golem", WarpCommands.replacement("Golem", true, false, false));
        assertEquals("warp golem", WarpCommands.replacement("golem  ", true, false, false));
        assertEquals("warp golem", WarpCommands.replacement("golem", true, false, true), "auch auf der privaten Insel: nur jerry ist ausgenommen");
        assertNull(WarpCommands.replacement("golem", false, false, false), "ohne den Schalter bleibt es");
        assertNull(WarpCommands.replacement("golem now", true, false, false), "mit etwas dahinter bleibt es");
        assertNull(WarpCommands.replacement("warp golem", true, false, false), "der richtige Befehl bleibt");
    }

    @Test
    void golemIsSuggestedBehindWarpToo() {
        assertTrue(WarpCommands.warps().contains("golem"), "die Vorschlaege hinter /warp kommen aus derselben Liste");
        assertTrue(WarpCommands.warps().indexOf("gold") < WarpCommands.warps().indexOf("golem"), "alphabetisch");
    }

    @Test
    void restAndRestlessBecomeWarpRestless() {
        assertEquals("warp restless", WarpCommands.replacement("rest", true, false, false));
        assertEquals("warp restless", WarpCommands.replacement("Rest ", true, false, false));
        assertEquals("warp restless", WarpCommands.replacement("restless", true, false, false));
        assertNull(WarpCommands.replacement("rest", false, false, false), "ohne den Schalter bleibt es");
        assertNull(WarpCommands.replacement("rest now", true, false, false), "mit etwas dahinter bleibt es");
        assertNull(WarpCommands.replacement("warp restless", true, false, false), "der richtige Befehl bleibt");
        assertTrue(WarpCommands.warps().contains("restless"), "auch als Vorschlag hinter /warp");
        assertFalse(WarpCommands.warps().contains("rest"), "die Kurzform ist kein Warp-Name");
    }

    @Test
    void theListHasAllNinetyEightWarps() {
        assertEquals(98, WarpCommands.WARPS.size(), "die 96 von SkyHanni, golem und restless");
        for (String name : new String[] {"arachne", "hub", "da", "nucleus", "workshop", "wizard", "dhub", "kuudra", "museum", "golem", "restless"}) {
            assertTrue(WarpCommands.WARPS.contains(name), name);
        }
        assertFalse(WarpCommands.WARPS.contains("is"), "is ist ein eigener Befehl");
        for (String name : WarpCommands.WARPS) {
            assertEquals(name, name.toLowerCase(), "die Liste steht klein, so wird verglichen");
        }
    }
}
