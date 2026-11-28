package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.garden.PlotsState;
import com.shokiteufel.shokimod.garden.VisitorBook;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Die zwei Kaesten des Gartens: die Karte der Plots (ein Raster quadratischer Felder) und die Einkaufsliste (ohne Besucher leer).
 */
class GardenBoxesTest {

    @AfterEach
    void reset() {
        PlotsState.reset();
        VisitorBook.INSTANCE.clear();
    }

    @Test
    void theMapIsAGridOfSquareFieldsNotRowsOfText() {
        PlotsState.reset();
        HudPanel panel = GardenPlotsHud.build();
        assertTrue(panel instanceof GardenPlotsPanel, "seit 2.7.12 ein Raster wie im Fenster Configure Plots");
        assertFalse(panel.isEmpty());
        assertEquals(0, ((GardenPlotsPanel) panel).infestedCount());
    }

    @Test
    void theMapKnowsTheInfestedPlots() {
        PlotsState.onTabList(List.of(" Plots: 4, 12"));
        assertEquals(2, ((GardenPlotsPanel) GardenPlotsHud.build()).infestedCount());
    }

    @Test
    void theShoppingListIsEmptyWithoutVisitors() {
        VisitorBook.INSTANCE.clear();
        assertTrue(VisitorShoppingHud.build().isEmpty());
    }

    @Test
    void theShoppingListHasOneRowPerLineOfTheText() {
        VisitorBook.INSTANCE.getOrCreate("Jacob");
        VisitorBook.INSTANCE.getOrCreate("Anita");
        // Ein neuer Besucher je Zeile plus Ueberschrift: zwei Besucher, keine Gegenstaende
        assertEquals(1 + 2, VisitorShoppingHud.build().rowCount());
    }
}
