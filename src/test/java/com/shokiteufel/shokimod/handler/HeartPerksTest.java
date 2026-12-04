package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.HeartPerks.Read;
import com.shokiteufel.shokimod.handler.HeartPerks.State;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Heart perks (2.10.1, Wunsch des Users: "bei SH oder Skyblocker wurde im /hotm und /hotf die Skills highlightet und die Stufe vom Perk mit angezeigt"): Fenstertitel, Erkennung aus der
 * Beschreibung, Farben und Stufentext. Das Zeichnen braucht das Spiel und ist hier nicht pruefbar.
 */
class HeartPerksTest {

    // ------------------------------------------------------------------ Titel

    @Test
    void bothTreeWindowsAreRecognisedByTheirTitle() {
        assertTrue(HeartPerks.isTreeTitle("Heart of the Mountain"));
        assertTrue(HeartPerks.isTreeTitle("Heart of the Forest"));
        assertTrue(HeartPerks.isTreeTitle("§aHeart of the Mountain "));
        assertFalse(HeartPerks.isTreeTitle("Heart of the Sea"));
        assertFalse(HeartPerks.isTreeTitle("Skyblock Menu"));
        assertFalse(HeartPerks.isTreeTitle(null));
    }

    @Test
    void theTwoCoresAreKnownByName() {
        assertTrue(HeartPerks.isCore("Core of the Mountain"));
        assertTrue(HeartPerks.isCore("§9Center of the Forest"));
        assertFalse(HeartPerks.isCore("Mining Speed"));
        assertFalse(HeartPerks.isCore(null));
    }

    // ------------------------------------------------------------------ Erkennung

    @Test
    void anEnabledPerkBelowItsMaximumHasState_Enabled_AndItsLevel() {
        Read read = HeartPerks.read("Mining Speed", List.of("Level 5/50 (123 4%)", "", "Grants +100 Mining Speed.", "", "Cost", "21 Token of the Mountain", "", "ENABLED"));
        assertEquals(State.ENABLED, read.state());
        assertEquals(5, read.level());
        assertFalse(read.max());
    }

    @Test
    void aPerkWithoutTheEnabledLineIsOff() {
        Read read = HeartPerks.read("Mining Speed", List.of("Level 5/50", "", "Grants +100 Mining Speed.", "", "DISABLED", "Click to enable!"));
        assertEquals(State.DISABLED, read.state());
        assertEquals(5, read.level());
    }

    @Test
    void onTheHighestLevelThePartAfterTheSlashIsMissing() {
        Read read = HeartPerks.read("Mining Fortune", List.of("Level 50", "", "ENABLED"));
        assertEquals(State.ENABLED, read.state());
        assertEquals(50, read.level());
        assertTrue(read.max());
    }

    @Test
    void theSelectedAbilityCountsAsEnabled() {
        assertEquals(State.ENABLED, HeartPerks.read("Pickobulus", List.of("Level 2/3", "", "SELECTED")).state());
        assertEquals(State.DISABLED, HeartPerks.read("Pickobulus", List.of("Level 2/3", "", "Click to select!")).state());
    }

    @Test
    void aLockedPerkIsRecognisedByItsLastLine() {
        assertEquals(State.LOCKED, HeartPerks.read("Gemstone Infusion", List.of("Some perk", "", "Requires Tier 10")).state());
        assertEquals(State.LOCKED, HeartPerks.read("X", List.of("Level 1", "", "Requires Mining Speed")).state());
        assertEquals(State.LOCKED, HeartPerks.read("X", List.of("A perk", "", "Click to unlock!")).state());
        assertEquals(State.LOCKED, HeartPerks.read("X", List.of("A perk", "", "Reach tier 4 of the Heart of the Mountain!")).state());
        assertEquals(State.LOCKED, HeartPerks.read("X", List.of("A perk", "", "Upgrade the Heart of the Forest!")).state());
        assertEquals(0, HeartPerks.read("X", List.of("A perk", "", "Requires Tier 10")).level());
    }

    @Test
    void aCoreIsEnabledFromLevelOneWithoutAnEnabledLine() {
        Read core = HeartPerks.read("Core of the Mountain", List.of("Level 7/10", "", "Unlocks perks."));
        assertEquals(State.ENABLED, core.state());
        assertEquals(7, core.level());
        Read forest = HeartPerks.read("Center of the Forest", List.of("Level 2/5", "text"));
        assertEquals(State.ENABLED, forest.state());
        assertEquals(State.DISABLED, HeartPerks.read("Core of the Mountain", List.of("Level 0/10", "text")).state());
    }

    @Test
    void aCoreIsNeverLockedByItsLastLine() {
        assertEquals(State.ENABLED, HeartPerks.read("Core of the Mountain", List.of("Level 3/10", "", "Requires nothing here")).state());
    }

    @Test
    void thingsThatAreNoPerkGetNothing() {
        assertEquals(State.NONE, HeartPerks.read("Heart of the Mountain", List.of("Token of the Mountain: 15", "", "Click to reset!")).state());
        assertEquals(State.NONE, HeartPerks.read("Reset Heart of the Mountain", List.of("Reset your perks", "", "Click to reset")).state());
        assertEquals(State.NONE, HeartPerks.read("Glass", List.of()).state());
        assertEquals(State.NONE, HeartPerks.read("Glass", null).state());
    }

    @Test
    void theHeartItselfAndTheResetButtonAreNotLockedEvenIfTheirLastLineEndsLikeOne() {
        assertEquals(State.NONE, HeartPerks.read("Heart of the Mountain", List.of("Level 3/7", "", "Upgrade the Heart of the Mountain!")).state());
        assertEquals(State.NONE, HeartPerks.read("§5Heart of the Forest", List.of("Tokens of the Forest: 4", "", "Explore the Forest!")).state());
        assertEquals(State.NONE, HeartPerks.read("Reset Heart of the Mountain", List.of("Reset", "", "Click to unlock!")).state());
    }

    @Test
    void spacesAroundTheLinesDoNotMatter() {
        assertEquals(State.ENABLED, HeartPerks.read("X", List.of("  Level 4/10  ", "", " ENABLED ")).state());
        assertEquals(State.LOCKED, HeartPerks.read("X", List.of("A perk", "  Requires Tier 3  ")).state());
    }

    @Test
    void aNullLineIsTolerated() {
        java.util.ArrayList<String> lore = new java.util.ArrayList<>();
        lore.add("Level 4/10");
        lore.add(null);
        lore.add("ENABLED");
        assertEquals(State.ENABLED, HeartPerks.read("X", lore).state());
    }

    // ------------------------------------------------------------------ Farben und Stufe

    @Test
    void theColoursAreTheOnesOfSkyHanni() {
        assertEquals(0xFF555555, HeartPerks.highlightColour(State.LOCKED));
        assertEquals(0xFF55FF55, HeartPerks.highlightColour(State.ENABLED));
        assertEquals(0xFFFF5555, HeartPerks.highlightColour(State.DISABLED));
        assertEquals(0, HeartPerks.highlightColour(State.NONE));
    }

    @Test
    void theLevelShowsOnlyForAnEnabledPerkBelowItsMaximum() {
        assertEquals("5", HeartPerks.levelText(new Read(State.ENABLED, 5, false), false));
        assertNull(HeartPerks.levelText(new Read(State.ENABLED, 50, true), false), "auf der Hoechststufe keine Zahl (SkyHanni)");
        assertNull(HeartPerks.levelText(new Read(State.ENABLED, 0, false), false), "Stufe 0");
        assertNull(HeartPerks.levelText(new Read(State.DISABLED, 5, false), false), "ein ausgeschalteter Perk wirkt nicht: keine Zahl");
        assertNull(HeartPerks.levelText(new Read(State.LOCKED, 0, false), false));
        assertNull(HeartPerks.levelText(Read.NONE, false));
        assertNull(HeartPerks.levelText(null, false));
    }

    @Test
    void withShowMaxTheHighestLevelShowsToo() {
        assertEquals("50", HeartPerks.levelText(new Read(State.ENABLED, 50, true), true));
        assertEquals("5", HeartPerks.levelText(new Read(State.ENABLED, 5, false), true));
        assertNull(HeartPerks.levelText(new Read(State.DISABLED, 50, true), true), "ausgeschaltet bleibt ohne Zahl");
    }

    @Test
    void theLevelIsYellowAndGoldOnTheHighestLevel() {
        assertEquals(HeartPerks.LEVEL_YELLOW, HeartPerks.levelColour(new Read(State.ENABLED, 5, false)));
        assertEquals(HeartPerks.LEVEL_GOLD, HeartPerks.levelColour(new Read(State.ENABLED, 50, true)));
        assertEquals(HeartPerks.LEVEL_YELLOW, HeartPerks.levelColour(null));
    }
}
