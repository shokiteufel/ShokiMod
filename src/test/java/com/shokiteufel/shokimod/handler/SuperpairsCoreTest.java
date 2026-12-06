package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.SuperpairsCore.Cell;
import com.shokiteufel.shokimod.handler.SuperpairsCore.Colour;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Superpairs (Experimentation Table; Wunsch des Users, 6.12.; Regeln von Skyblocker): was hinter den Knoepfen lag, welche Knoepfe ein Paar sind und welche Farbe jeder
 * verdeckte Knopf bekommt. Die Spielfolge ist die des Spiels: Man klickt einen Knopf, der zeigt seinen Gegenstand; die uebrigen heissen "Click a second button!"; man klickt
 * den zweiten; passen sie nicht zusammen, werden beide wieder verdeckt.
 */
class SuperpairsCoreTest {

    private static final Cell HIDDEN_FIRST = new Cell("cyan_stained_glass|Click a button!|1", "Click a button!", true);
    private static final Cell HIDDEN_SECOND = new Cell("cyan_stained_glass|Click a second button!|1", SuperpairsCore.SECOND_CLICK_TEXT, true);
    private SuperpairsCore core;

    @BeforeEach
    void vorher() {
        core = new SuperpairsCore();
    }

    private static Cell item(String name) {
        return new Cell(SuperpairsCore.keyOf("enchanted_book", name, 1), name, false);
    }

    /** Ein Fenster mit den Plaetzen 10 bis 15, alle verdeckt ("Click a button!" oder "Click a second button!"); {@code revealed} liegt offen */
    private static Map<Integer, Cell> window(boolean secondPhase, Map<Integer, Cell> revealed) {
        Map<Integer, Cell> display = new TreeMap<>();
        for (int slot = 10; slot <= 15; slot++) display.put(slot, secondPhase ? HIDDEN_SECOND : HIDDEN_FIRST);
        display.putAll(revealed);
        return display;
    }

    // ------------------------------------------------------------------ was dahinter lag

    @Test
    void whatIsBehindAnOpenedButtonIsRemembered() {
        core.onClick(10);
        core.tick(window(true, Map.of(10, item("A"))));
        assertEquals(1, core.known());
    }

    @Test
    void aButtonThatIsStillClosedIsNotRemembered() {
        core.onClick(10);
        core.tick(window(false, Map.of()));
        assertEquals(0, core.known(), "die Antwort des Servers ist noch nicht da");
        core.tick(window(true, Map.of(10, item("A"))));
        assertEquals(1, core.known(), "im naechsten Tick ist sie da");
    }

    @Test
    void frameAndEmptySlotsAreNoItems() {
        assertTrue(SuperpairsCore.hiddenPath("cyan_stained_glass"));
        assertTrue(SuperpairsCore.hiddenPath("black_stained_glass_pane"));
        assertTrue(SuperpairsCore.hiddenPath("air"));
        assertTrue(SuperpairsCore.hiddenPath(""));
        assertTrue(SuperpairsCore.hiddenPath(null));
        assertFalse(SuperpairsCore.hiddenPath("enchanted_book"));
        assertFalse(SuperpairsCore.hiddenPath("lime_stained_glass"), "ein anderes Glas kann ein Gegenstand sein");
    }

    @Test
    void theClickedSlotIsOnlyLookedAtOnce() {
        core.onClick(10);
        core.tick(window(true, Map.of(10, item("A"))));
        // Der Platz zeigt spaeter etwas anderes (bei einem Paar bleibt er offen, sonst wird er wieder verdeckt): schon bekannte Plaetze werden nicht neu gelesen
        core.tick(window(false, Map.of(10, item("B"))));
        assertEquals(1, core.known());
        core.tick(window(false, Map.of()));
        assertEquals(1, core.known());
    }

    @Test
    void keysTellTheSameItemsApart() {
        assertEquals(SuperpairsCore.keyOf("enchanted_book", "A", 1), SuperpairsCore.keyOf("enchanted_book", "A", 1));
        assertFalse(SuperpairsCore.keyOf("enchanted_book", "A", 1).equals(SuperpairsCore.keyOf("enchanted_book", "B", 1)));
        assertFalse(SuperpairsCore.keyOf("enchanted_book", "A", 1).equals(SuperpairsCore.keyOf("enchanted_book", "A", 2)), "die Anzahl gehoert zum Gegenstand");
        assertFalse(SuperpairsCore.keyOf("book", "A", 1).equals(SuperpairsCore.keyOf("enchanted_book", "A", 1)));
        assertEquals("book||1", SuperpairsCore.keyOf("book", null, 1));
    }

    // ------------------------------------------------------------------ Paare

    @Test
    void theSameItemBehindTwoButtonsIsAPair() {
        core.onClick(10);
        core.tick(window(true, Map.of(10, item("A"))));
        core.onClick(11);
        core.tick(window(false, Map.of(11, item("B"))));
        assertTrue(core.duplicates().isEmpty(), "A und B sind verschieden");
        core.onClick(12);
        core.tick(window(true, Map.of(12, item("A"))));
        assertEquals(Set.of(10, 12), core.duplicates());
    }

    // ------------------------------------------------------------------ Farben

    @Test
    void theOpenedItemAndOpenPairsGetNoColour() {
        core.onClick(10);
        Map<Integer, Cell> display = window(true, Map.of(10, item("A")));
        core.tick(display);
        assertFalse(core.colours(display).containsKey(10), "der Platz zeigt, was dahinter liegt");
    }

    @Test
    void theButtonWithTheSameItemAsTheOneJustOpenedIsGreen() {
        // Erst A hinter 10 und B hinter 11 aufdecken (verschieden, beide wieder verdeckt), dann mit 12 noch einmal A als ersten Knopf
        core.onClick(10);
        core.tick(window(true, Map.of(10, item("A"))));
        core.onClick(11);
        core.tick(window(false, Map.of(11, item("B"))));
        core.onClick(12);
        Map<Integer, Cell> display = window(true, Map.of(12, item("A")));
        core.tick(display);
        Map<Integer, Colour> colours = core.colours(display);
        assertEquals(Colour.GREEN, colours.get(10), "hier liegt dasselbe wie hinter dem gerade aufgedeckten Knopf");
        assertEquals(Colour.RED, colours.get(11), "gesehen, aber der Partner fehlt noch");
        assertFalse(colours.containsKey(12));
        assertFalse(colours.containsKey(13), "ein Knopf, hinter dem noch nichts bekannt ist, bleibt ohne Farbe");
    }

    @Test
    void greenNeedsTheSecondClickPrompt() {
        core.onClick(10);
        core.tick(window(true, Map.of(10, item("A"))));
        core.onClick(11);
        core.tick(window(false, Map.of(11, item("B"))));
        core.onClick(12);
        // Der gerade aufgedeckte Gegenstand ist A, die Knoepfe heissen aber noch "Click a button!" (der Server hat die Namen noch nicht umgestellt)
        Map<Integer, Cell> display = window(false, Map.of(12, item("A")));
        core.tick(display);
        assertEquals(Colour.YELLOW, core.colours(display).get(10), "ohne die Aufforderung gilt das Paar nur als bekannt");
    }

    @Test
    void aKnownPairIsYellowWhenYouAreNotHoldingItsItem() {
        core.onClick(10);
        core.tick(window(true, Map.of(10, item("A"))));
        core.onClick(11);
        core.tick(window(false, Map.of(11, item("B"))));
        core.onClick(12);
        core.tick(window(true, Map.of(12, item("A"))));
        // Statt des Partners wird versehentlich 13 geoeffnet: C
        core.onClick(13);
        Map<Integer, Cell> display = window(false, Map.of(13, item("C")));
        core.tick(display);
        Map<Integer, Colour> colours = core.colours(display);
        assertEquals(Colour.YELLOW, colours.get(10), "beide A sind bekannt");
        assertEquals(Colour.YELLOW, colours.get(12));
        assertEquals(Colour.RED, colours.get(11), "B hat noch keinen Partner");
        assertFalse(colours.containsKey(13));
    }

    @Test
    void aClickForgetsTheItemJustOpened() {
        core.onClick(10);
        core.tick(window(true, Map.of(10, item("A"))));
        core.onClick(11);
        core.tick(window(false, Map.of(11, item("B"))));
        core.onClick(12);
        core.tick(window(true, Map.of(12, item("A"))));
        // Der naechste Klick (der Partner): Das zuletzt aufgedeckte Stueck gilt nicht mehr, bevor das neue da ist
        core.onClick(10);
        Map<Integer, Cell> display = window(true, Map.of(12, item("A")));
        Map<Integer, Colour> colours = core.colours(display);
        assertEquals(Colour.YELLOW, colours.get(10), "kein aufgedecktes Stueck mehr: nur noch das bekannte Paar");
    }

    @Test
    void resetForgetsEverything() {
        core.onClick(10);
        core.tick(window(true, Map.of(10, item("A"))));
        core.reset();
        assertEquals(0, core.known());
        assertTrue(core.duplicates().isEmpty());
        assertTrue(core.colours(window(false, Map.of())).isEmpty());
    }

    @Test
    void withoutAnyClickNothingIsRememberedOrColoured() {
        Map<Integer, Cell> display = window(false, Map.of(10, item("A")));
        core.tick(display);
        assertEquals(0, core.known(), "Platz 0 ist der zuletzt angeklickte, solange nichts angeklickt wurde");
        assertTrue(core.colours(display).isEmpty());
    }
}
