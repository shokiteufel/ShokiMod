package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.handler.SackValue;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chest value (2.9.6): the box next to the page of an Ender Chest - example in the HUD editor and lines */
class ChestValueHudTest {

    @Test
    void theSampleOfTheHudEditorAddsUp() {
        SackValue.Result sample = ChestValueHud.sample();
        long sum = 0;
        for (SackValue.Row row : sample.rows()) {
            assertEquals(Math.round(row.unit() * row.stack().amount()), row.value(), row.stack().name());
            sum += row.value();
        }
        assertEquals(sum, sample.total());
        assertEquals(0, sample.unpriced());
        assertEquals(sample.rows().size(), sample.stored());
    }

    @Test
    void theSampleIsSortedWithTheMostValuableFirst() {
        List<SackValue.Row> rows = ChestValueHud.sample().rows();
        for (int i = 1; i < rows.size(); i++) {
            assertTrue(rows.get(i - 1).value() >= rows.get(i).value(), "row " + i);
        }
    }

    @Test
    void theLinesEndWithTheTotal() {
        List<SackValueHud.Entry> lines = SackValueHud.entries(ChestValueHud.sample(), false);
        assertEquals("Total value:", lines.get(lines.size() - 1).label());
        assertEquals(ChestValueHud.sample().rows().size() + 1, lines.size());
    }

    // ------------------------------------------------------------------ an overview that moves the slots (Skysoft, Skyblocker)

    @Test
    void theSlotsOfAnOrdinaryChestAreInsideTheWindow() {
        // The slots of a chest: columns at 8 + 18 * n, rows from 18 (the rows of the chest) - six rows go up to 18 + 5 * 18 = 108
        for (int row = 0; row < 6; row++) {
            for (int column = 0; column < 9; column++) {
                assertFalse(ChestValueHud.slotOutside(8 + column * 18, 18 + row * 18), "column " + column + " row " + row);
            }
        }
    }

    @Test
    void theSlotsOfAnEnderChestPageNeverLookOutside() {
        // Three rows and the corners: the window is 176 wide
        assertFalse(ChestValueHud.slotOutside(0, 0));
        assertFalse(ChestValueHud.slotOutside(176, 222));
        assertFalse(ChestValueHud.slotOutside(-8, -8), "a little beyond still counts as inside");
        assertFalse(ChestValueHud.slotOutside(184, 230));
    }

    @Test
    void aSlotFarOutsideMeansAnOverlayMovedIt() {
        assertTrue(ChestValueHud.slotOutside(600, 40), "far right, in the third column of the overview");
        assertTrue(ChestValueHud.slotOutside(-300, 40), "far left");
        assertTrue(ChestValueHud.slotOutside(40, -200), "far up");
        assertTrue(ChestValueHud.slotOutside(40, 900), "far down");
        assertTrue(ChestValueHud.slotOutside(-10000, -10000), "a slot that is not being shown right now is far outside the screen");
        assertTrue(ChestValueHud.slotOutside(Integer.MIN_VALUE, 0));
        assertTrue(ChestValueHud.slotOutside(0, Integer.MAX_VALUE));
    }

    @Test
    void theEdgeOfTheTolerance() {
        assertFalse(ChestValueHud.slotOutside(-8, 0));
        assertTrue(ChestValueHud.slotOutside(-9, 0));
        assertFalse(ChestValueHud.slotOutside(184, 0));
        assertTrue(ChestValueHud.slotOutside(185, 0));
        assertFalse(ChestValueHud.slotOutside(0, 230));
        assertTrue(ChestValueHud.slotOutside(0, 231));
    }

    @Test
    void withoutAPageAndOutsideTheEditorTheBoxIsEmptyAndNotShown() {
        assertFalse(ChestValueHud.shownNow(), "off by default");
        assertTrue(ChestValueHud.build().isEmpty(), "without an open page there is nothing to draw");
    }
}
