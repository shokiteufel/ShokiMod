package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.ChronomatronCore.State;
import com.shokiteufel.shokimod.handler.ChronomatronCore.Verdict;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Der Chronomatron (Experimentation Table; Wunsch des Users, 6.12.; Regeln von Skyblocker): die Farben merken, waehrend das Spiel sie zeigt, und danach wissen, welcher Klick
 * der richtige ist. Die Folgen sind die, die das Spiel schickt: ein Platz glaenzt (Farbe), der Glanz geht aus, die Uhr in Platz 49 erscheint, man klickt.
 */
class ChronomatronCoreTest {

    private ChronomatronCore core;

    @BeforeEach
    void vorher() {
        core = new ChronomatronCore();
        core.start(true);
    }

    private void flash(int slot, String colour) {
        core.onSlot(slot, colour, true, "");
    }

    private void off(int slot, String colour) {
        core.onSlot(slot, colour, false, "");
    }

    private void status(String name) {
        core.onSlot(ChronomatronCore.STATUS_SLOT, null, false, name);
    }

    /** Eine ganze Runde bis zum Klicken: die bekannten Farben noch einmal zeigen, die neue am Ende, dann die Uhr */
    private void showRound(List<String> known, String added, int slotOfAdded) {
        int slot = 19;
        for (String colour : known) {
            flash(slot, colour);
            off(slot, colour);
            slot++;
        }
        flash(slotOfAdded, added);
        off(slotOfAdded, added);
        status("Timer: 8s");
    }

    // ------------------------------------------------------------------ eine Runde

    @Test
    void theFirstColourIsRememberedAndTheTimerStartsTheClicking() {
        assertEquals(State.REMEMBER, core.state());
        flash(20, "red");
        assertEquals(State.WAIT, core.state(), "die neue Farbe ist gemerkt, das Spiel wartet auf die Uhr");
        assertEquals(List.of("red"), core.colours());
        assertNull(core.nextColour(), "noch nicht dran");
        off(20, "red");
        status("Timer: 8s");
        assertEquals(State.SHOW, core.state());
        assertEquals("red", core.nextColour());
    }

    @Test
    void aCorrectClickAdvancesAndTheLastOneEndsTheRound() {
        flash(20, "red");
        status("Timer: 8s");
        assertEquals(Verdict.CORRECT, core.onClick("red"));
        assertEquals(State.END, core.state());
        assertNull(core.nextColour());
    }

    @Test
    void theNextRoundShowsTheKnownColoursAgainAndAddsOne() {
        flash(20, "red");
        status("Timer: 8s");
        core.onClick("red");
        status("Remember the pattern!");
        assertEquals(State.REMEMBER, core.state());
        // Die zweite Runde: rot noch einmal, dann die neue Farbe blau
        flash(21, "red");
        assertEquals(State.REMEMBER, core.state(), "eine bekannte Farbe aendert die Folge nicht");
        off(21, "red");
        flash(23, "blue");
        assertEquals(State.WAIT, core.state());
        assertEquals(List.of("red", "blue"), core.colours());
        status("Timer: 8s");
        assertEquals("red", core.nextColour());
        assertEquals(Verdict.CORRECT, core.onClick("red"));
        assertEquals("blue", core.nextColour());
        assertEquals(Verdict.CORRECT, core.onClick("blue"));
        assertEquals(State.END, core.state());
    }

    @Test
    void theFirstFlashOfANewRoundCountsEvenIfTheSlotOfTheLastRoundWasNeverReported() {
        // Der Platz vom letzten Leuchten (20) bleibt in WAIT unbeachtet; die neue Runde darf davon nicht blockiert werden
        flash(20, "red");
        status("Timer: 8s");
        core.onClick("red");
        status("Remember the pattern!");
        flash(22, "red");
        off(22, "red");
        flash(23, "blue");
        assertEquals(State.WAIT, core.state(), "die erste Farbe zaehlte, also war blau die neue");
        assertEquals(List.of("red", "blue"), core.colours());
    }

    @Test
    void threeRoundsInARow() {
        showRound(List.of(), "red", 20);
        assertEquals(List.of("red"), core.colours());
        core.onClick("red");
        status("Remember the pattern!");
        showRound(List.of("red"), "blue", 23);
        core.onClick("red");
        core.onClick("blue");
        status("Remember the pattern!");
        showRound(List.of("red", "blue"), "lime", 24);
        assertEquals(List.of("red", "blue", "lime"), core.colours());
        assertEquals("red", core.nextColour());
        core.onClick("red");
        core.onClick("blue");
        assertEquals("lime", core.nextColour());
        core.onClick("lime");
        assertEquals(State.END, core.state());
    }

    // ------------------------------------------------------------------ Klicks

    @Test
    void aWrongClickChangesNothing() {
        showRound(List.of(), "red", 20);
        core.onClick("red");
        status("Remember the pattern!");
        showRound(List.of("red"), "blue", 23);
        assertEquals(Verdict.WRONG, core.onClick("blue"), "blau kommt erst nach rot");
        assertEquals(0, core.ordinal());
        assertEquals("red", core.nextColour());
        assertEquals(Verdict.WRONG, core.onClick(null), "ein Platz ohne Farbe (Rahmen)");
        assertEquals(Verdict.WRONG, core.onClick("green"));
        assertEquals(Verdict.CORRECT, core.onClick("red"), "nach den Fehlern geht es ganz normal weiter");
        assertEquals("blue", core.nextColour());
    }

    @Test
    void clicksWhileYouAreNotOnTheMoveAreIgnored() {
        assertEquals(Verdict.IGNORED, core.onClick("red"), "REMEMBER");
        flash(20, "red");
        assertEquals(Verdict.IGNORED, core.onClick("red"), "WAIT");
        status("Timer: 8s");
        core.onClick("red");
        assertEquals(State.END, core.state());
        assertEquals(Verdict.IGNORED, core.onClick("red"), "END");
    }

    // ------------------------------------------------------------------ welche Plaetze zaehlen

    @Test
    void withOneRowOnlySlotsSeventeenToTwentyFiveCount() {
        flash(26, "red");
        assertEquals(State.REMEMBER, core.state(), "Platz 26 gibt es bei einer Reihe nicht");
        flash(16, "red");
        assertEquals(State.REMEMBER, core.state(), "Platz 16 liegt davor");
        flash(25, "red");
        assertEquals(State.WAIT, core.state());
    }

    @Test
    void withTwoRowsSlotsUpToThirtyFourCount() {
        core.start(false);
        flash(35, "red");
        assertEquals(State.REMEMBER, core.state(), "Platz 35 liegt dahinter");
        flash(34, "red");
        assertEquals(State.WAIT, core.state());
        assertEquals(List.of("red"), core.colours());
    }

    @Test
    void theEdgesOfTheRangeBelongToIt() {
        core.start(true);
        flash(17, "red");
        assertEquals(State.WAIT, core.state(), "Platz 17 ist der erste");
    }

    @Test
    void theStatusSlotIsIgnoredWhileRemembering() {
        core.onSlot(ChronomatronCore.STATUS_SLOT, null, true, "Timer: 5s");
        assertEquals(State.REMEMBER, core.state());
        core.onSlot(ChronomatronCore.STATUS_SLOT, "red", true, "");
        assertEquals(State.REMEMBER, core.state());
        assertTrue(core.colours().isEmpty());
    }

    @Test
    void aGlowingSlotWithoutAColourIsNoColour() {
        flash(20, null);
        assertEquals(State.REMEMBER, core.state());
        assertTrue(core.colours().isEmpty());
    }

    @Test
    void aSlotWithoutGlowIsNoFlash() {
        off(20, "red");
        assertEquals(State.REMEMBER, core.state());
        assertTrue(core.colours().isEmpty());
    }

    // ------------------------------------------------------------------ Anzeige in Platz 49

    @Test
    void theStatusTextsOnlyCountInTheirOwnState() {
        flash(20, "red");
        status("Remember the pattern!");
        assertEquals(State.WAIT, core.state(), "in WAIT zaehlt nur die Uhr");
        status("Timer: 8s");
        assertEquals(State.SHOW, core.state());
        status("Remember the pattern!");
        assertEquals(State.SHOW, core.state(), "in SHOW aendert die Anzeige nichts");
        core.onClick("red");
        status("Timer: 3s");
        assertEquals(State.END, core.state(), "in END aendert die Uhr nichts");
    }

    @Test
    void anythingElseInTheStatusSlotAfterTheEndResetsTheGame() {
        flash(20, "red");
        status("Timer: 8s");
        core.onClick("red");
        status("Chronomatron finished");
        assertEquals(State.REMEMBER, core.state());
        assertTrue(core.colours().isEmpty(), "ein neues Spiel beginnt von vorn");
        assertEquals(0, core.ordinal());
    }

    @Test
    void startForgetsEverythingAndSetsTheRows() {
        flash(30, "red");
        core.start(false);
        assertTrue(core.colours().isEmpty());
        flash(30, "red");
        assertEquals(State.WAIT, core.state(), "mit zwei Reihen zaehlt Platz 30");
        core.start(true);
        assertTrue(core.colours().isEmpty());
        flash(30, "red");
        assertEquals(State.REMEMBER, core.state(), "mit einer Reihe nicht");
    }

    // ------------------------------------------------------------------ Farben und Titel

    @Test
    void theColourComesFromTheRegistryName() {
        assertEquals("red", ChronomatronCore.colourOf("red_terracotta"));
        assertEquals("red", ChronomatronCore.colourOf("red_stained_glass"), "Terrakotta leuchtet auf, Glas klickt man: dieselbe Farbe");
        assertEquals("light_blue", ChronomatronCore.colourOf("light_blue_stained_glass"));
        assertEquals("light_blue", ChronomatronCore.colourOf("light_blue_terracotta"));
        assertEquals("lime", ChronomatronCore.colourOf("lime_terracotta"));
    }

    @Test
    void otherItemsHaveNoColour() {
        assertNull(ChronomatronCore.colourOf("terracotta"), "die ungefaerbte");
        assertNull(ChronomatronCore.colourOf("stained_glass"));
        assertNull(ChronomatronCore.colourOf("orange_glazed_terracotta"), "glasiert ist etwas anderes");
        assertNull(ChronomatronCore.colourOf("red_stained_glass_pane"), "die Scheibe ist der Rahmen");
        assertNull(ChronomatronCore.colourOf("black_stained_glass_pane"));
        assertNull(ChronomatronCore.colourOf("red_wool"));
        assertNull(ChronomatronCore.colourOf("air"));
        assertNull(ChronomatronCore.colourOf(""));
        assertNull(ChronomatronCore.colourOf(null));
    }

    @Test
    void theThreeLowestLevelsHaveOneRow() {
        assertTrue(ChronomatronCore.singleRowTitle("Chronomatron (High)"));
        assertTrue(ChronomatronCore.singleRowTitle("Chronomatron (Grand)"));
        assertTrue(ChronomatronCore.singleRowTitle("Chronomatron (Supreme)"));
        assertFalse(ChronomatronCore.singleRowTitle("Chronomatron (Transcendent)"));
        assertFalse(ChronomatronCore.singleRowTitle("Chronomatron (Metaphysical)"));
        assertFalse(ChronomatronCore.singleRowTitle(null));
    }
}
