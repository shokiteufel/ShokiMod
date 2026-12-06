package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.UltrasequencerCore.Cell;
import com.shokiteufel.shokimod.handler.UltrasequencerCore.State;
import com.shokiteufel.shokimod.handler.UltrasequencerCore.Verdict;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Der Ultrasequencer (Experimentation Table; Wunsch des Users, 6.12.; Regeln von Skyblocker und SkyHanni): die Zahlen merken, waehrend das Spiel sie zeigt, und danach wissen,
 * welcher Platz als naechster dran ist. Die Folgen sind die, die das Spiel zeigt: Zahlen auf den Plaetzen mit "Remember the pattern!", dann die Uhr und leere Scheiben, am Ende
 * wechseln die Scheiben die Farbe.
 */
class UltrasequencerCoreTest {

    private UltrasequencerCore core;

    @BeforeEach
    void vorher() {
        core = new UltrasequencerCore();
    }

    /**
     * Ein Spielfeld: die Plaetze mit den Zahlen {@code numberSlots[0]} = Platz der 1, {@code [1]} = Platz der 2 usw.; alle anderen sind Scheiben in dieser Farbe. Platz 9 ist
     * immer eine schwarze Scheibe (Rahmen). {@code showNumbers} false: die Zahlen sind weg (die Uhr laeuft), an ihrer Stelle liegen Scheiben.
     */
    private static List<Cell> board(int[] numberSlots, String pane, boolean showNumbers) {
        List<Cell> cells = new ArrayList<>();
        for (int slot = UltrasequencerCore.FIRST_CELL; slot <= UltrasequencerCore.LAST_CELL; slot++) {
            String name = "";
            String colour = slot == 9 ? "black" : pane;
            for (int i = 0; i < numberSlots.length; i++) {
                if (numberSlots[i] == slot && showNumbers) {
                    name = String.valueOf(i + 1);
                    colour = null;
                }
            }
            cells.add(new Cell(slot, name, colour));
        }
        return cells;
    }

    private void remember(int[] slots, String pane) {
        core.tick("Remember the pattern!", board(slots, pane, true));
    }

    private void timer(int[] slots, String pane) {
        core.tick("Timer: 10s", board(slots, pane, false));
    }

    // ------------------------------------------------------------------ eine Runde

    @Test
    void theNumbersAreRememberedAndTheTimerStartsTheClicking() {
        int[] slots = {12, 20, 30};
        remember(slots, "red");
        assertEquals(State.REMEMBER, core.state());
        assertEquals(3, core.known());
        assertEquals(0, core.nextSlot(), "noch nicht dran");
        timer(slots, "red");
        assertEquals(State.SHOW, core.state());
        assertEquals(12, core.nextSlot(), "die 1 zuerst");
    }

    @Test
    void theClicksFollowTheNumbersAndTheFinishedRoundLeavesNoSlotDue() {
        int[] slots = {12, 20, 30};
        remember(slots, "red");
        timer(slots, "red");
        assertEquals(Verdict.CORRECT, core.onClick(12));
        assertEquals(20, core.nextSlot());
        assertEquals(Verdict.CORRECT, core.onClick(20));
        assertEquals(30, core.nextSlot());
        assertEquals(Verdict.CORRECT, core.onClick(30));
        assertEquals(0, core.nextSlot(), "die letzte Zahl war dran: nichts mehr zu klicken");
        assertEquals(Verdict.WRONG, core.onClick(30), "ein weiterer Klick ist falsch");
    }

    @Test
    void aWrongClickChangesNothing() {
        int[] slots = {12, 20, 30};
        remember(slots, "red");
        timer(slots, "red");
        assertEquals(Verdict.WRONG, core.onClick(30), "die 3 vor der 1");
        assertEquals(Verdict.WRONG, core.onClick(40), "ein Platz ohne Zahl");
        assertEquals(Verdict.WRONG, core.onClick(9), "eine schwarze Scheibe des Rahmens im Spielfeld");
        assertEquals(12, core.nextSlot());
        assertEquals(Verdict.CORRECT, core.onClick(12), "danach geht es ganz normal weiter");
    }

    @Test
    void anEarlyClickIsWrongAsSoonAsThePatternIsKnown() {
        int[] slots = {12, 20};
        remember(slots, "red");
        assertEquals(Verdict.WRONG, core.onClick(12), "die Zahlen werden noch gezeigt");
        timer(slots, "red");
        assertEquals(Verdict.CORRECT, core.onClick(12));
    }

    // ------------------------------------------------------------------ Ende der Runde und naechste Runde

    @Test
    void theNextRoundForgetsTheOldPatternAndReadsTheNewOne() {
        int[] first = {12, 20, 30};
        remember(first, "red");
        timer(first, "red");
        core.onClick(12);
        core.onClick(20);
        core.onClick(30);
        // Die Scheiben wechseln die Farbe: Die Runde ist zu Ende
        core.tick("Timer: 3s", board(first, "blue", false));
        assertEquals(State.END, core.state());
        assertEquals(0, core.nextSlot());
        // Das Spiel zeigt die naechste Runde, eine Zahl mehr, an anderen Plaetzen
        int[] second = {25, 14, 33, 41};
        core.tick("Remember the pattern!", board(second, "blue", true));
        assertEquals(State.REMEMBER, core.state());
        assertEquals(4, core.known());
        core.tick("Timer: 10s", board(second, "blue", false));
        assertEquals(State.SHOW, core.state());
        assertEquals(25, core.nextSlot());
        assertEquals(Verdict.CORRECT, core.onClick(25));
        assertEquals(14, core.nextSlot());
        assertEquals(Verdict.WRONG, core.onClick(12), "der Platz der alten 1 ist nichts mehr");
    }

    @Test
    void theColourOfTheFirstPaneOnlySetsTheStartNotTheEnd() {
        int[] slots = {12, 20};
        remember(slots, "red");
        assertEquals(State.REMEMBER, core.state(), "die erste Farbe, die man sieht, beendet nichts");
        timer(slots, "red");
        assertEquals(State.SHOW, core.state());
        core.tick("Timer: 8s", board(slots, "red", false));
        assertEquals(State.SHOW, core.state(), "dieselbe Farbe: die Runde laeuft");
    }

    @Test
    void blackPanesAreTheFrameAndDoNotCountAsAColourChange() {
        int[] slots = {12, 20};
        remember(slots, "red");
        timer(slots, "red");
        // Nur schwarze Scheiben im Feld: keine Farbe, kein Wechsel
        List<Cell> onlyBlack = new ArrayList<>();
        for (int slot = 9; slot <= 44; slot++) onlyBlack.add(new Cell(slot, "", "black"));
        core.tick("Timer: 5s", onlyBlack);
        assertEquals(State.SHOW, core.state());
    }

    @Test
    void anythingElseInTheStatusAfterTheEndResetsTheGame() {
        int[] slots = {12, 20};
        remember(slots, "red");
        timer(slots, "red");
        core.tick("Timer: 3s", board(slots, "blue", false));
        assertEquals(State.END, core.state());
        core.tick("Experiment over", board(slots, "blue", false));
        assertEquals(State.REMEMBER, core.state());
        assertEquals(0, core.known(), "ein neues Spiel beginnt von vorn");
        assertEquals(Verdict.IGNORED, core.onClick(12), "ohne bekanntes Muster wird nichts gesperrt");
    }

    // ------------------------------------------------------------------ Sicherungen

    @Test
    void withoutAKnownPatternNothingIsEverBlocked() {
        assertEquals(Verdict.IGNORED, core.onClick(12));
        // Die Uhr erscheint, ohne dass je Zahlen zu sehen waren: Wir wissen nichts, also sperren wir nichts
        timer(new int[]{12, 20}, "red");
        assertEquals(State.REMEMBER, core.state(), "ohne Zahlen keine Antwort: bleibt im Merken");
        assertEquals(Verdict.IGNORED, core.onClick(12));
        assertEquals(Verdict.IGNORED, core.onClick(20));
        assertEquals(0, core.nextSlot());
    }

    @Test
    void thePatternNeedsTheOneBeforeItIsTrusted() {
        // Die Zahlen 2 und 3 sind da, die 1 noch nicht angekommen: noch nichts gemerkt
        core.tick("Remember the pattern!", List.of(new Cell(20, "2", null), new Cell(30, "3", null)));
        assertEquals(0, core.known());
        assertEquals(Verdict.IGNORED, core.onClick(20));
        // Im naechsten Tick ist auch die 1 da
        core.tick("Remember the pattern!", List.of(new Cell(12, "1", null), new Cell(20, "2", null), new Cell(30, "3", null)));
        assertEquals(3, core.known());
    }

    @Test
    void theNumbersAreReadAgainWhileTheGameStillShowsThem() {
        // Erst kommen die 1 und die 2, im naechsten Tick die 3: Nach der Uhr muss die ganze Folge bekannt sein
        core.tick("Remember the pattern!", List.of(new Cell(12, "1", null), new Cell(20, "2", null)));
        assertEquals(2, core.known());
        core.tick("Remember the pattern!", List.of(new Cell(12, "1", null), new Cell(20, "2", null), new Cell(30, "3", null)));
        assertEquals(3, core.known());
        core.tick("Timer: 10s", board(new int[]{12, 20, 30}, "red", false));
        core.onClick(12);
        core.onClick(20);
        assertEquals(30, core.nextSlot());
        assertEquals(Verdict.CORRECT, core.onClick(30));
    }

    @Test
    void clicksOutsideTheFieldAreNeverOurBusiness() {
        int[] slots = {12, 20};
        remember(slots, "red");
        timer(slots, "red");
        assertEquals(Verdict.IGNORED, core.onClick(UltrasequencerCore.STATUS_SLOT), "die Anzeige");
        assertEquals(Verdict.IGNORED, core.onClick(45), "die Reihe darunter");
        assertEquals(Verdict.IGNORED, core.onClick(3), "darueber");
        assertEquals(Verdict.IGNORED, core.onClick(0));
        assertEquals(12, core.nextSlot(), "und sie aendern nichts");
    }

    @Test
    void resetForgetsEverything() {
        int[] slots = {12, 20};
        remember(slots, "red");
        timer(slots, "red");
        core.reset();
        assertEquals(State.REMEMBER, core.state());
        assertEquals(0, core.known());
        assertEquals(0, core.nextSlot());
        assertEquals(Verdict.IGNORED, core.onClick(12));
    }

    // ------------------------------------------------------------------ Namen lesen

    @Test
    void aNumberIsReadFromTheNameOfTheItem() {
        assertEquals(1, UltrasequencerCore.numberOf("1"));
        assertEquals(12, UltrasequencerCore.numberOf("12"));
        assertEquals(36, UltrasequencerCore.numberOf("36"));
        assertNull(UltrasequencerCore.numberOf(""));
        assertNull(UltrasequencerCore.numberOf(" 3"), "mit Leerzeichen ist es keine Nummer eines Platzes");
        assertNull(UltrasequencerCore.numberOf("a1"));
        assertNull(UltrasequencerCore.numberOf("1.5"));
        assertNull(UltrasequencerCore.numberOf("1234"), "mehr Stellen, als ein Spielfeld Plaetze hat");
        assertNull(UltrasequencerCore.numberOf("Remember the pattern!"));
        assertNull(UltrasequencerCore.numberOf(null));
    }

    @Test
    void thePaneColourComesFromTheRegistryName() {
        assertEquals("red", UltrasequencerCore.paneColourOf("red_stained_glass_pane"));
        assertEquals("light_blue", UltrasequencerCore.paneColourOf("light_blue_stained_glass_pane"));
        assertEquals("black", UltrasequencerCore.paneColourOf("black_stained_glass_pane"));
        assertNull(UltrasequencerCore.paneColourOf("red_stained_glass"), "der Block ist keine Scheibe");
        assertNull(UltrasequencerCore.paneColourOf("stained_glass_pane"), "die ungefaerbte Scheibe gibt es nicht");
        assertNull(UltrasequencerCore.paneColourOf("glass_pane"));
        assertNull(UltrasequencerCore.paneColourOf("air"));
        assertNull(UltrasequencerCore.paneColourOf(null));
    }
}
