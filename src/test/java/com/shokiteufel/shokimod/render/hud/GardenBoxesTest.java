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
 * The two boxes of the garden: the map of the plots (a grid of square fields) and the shopping list (empty without visitors).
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
        assertTrue(panel instanceof GardenPlotsPanel, "since 2.7.12 a grid like in the Configure Plots window");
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
        // A new visitor per line plus a heading: two visitors, no items
        assertEquals(1 + 2, VisitorShoppingHud.build().rowCount());
    }
}
