package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.handler.SackValue;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chest value (2.9.6): der Kasten neben der Seite einer Enderchest - Beispiel im HUD-Editor und Zeilen */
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
            assertTrue(rows.get(i - 1).value() >= rows.get(i).value(), "Zeile " + i);
        }
    }

    @Test
    void theLinesEndWithTheTotal() {
        List<SackValueHud.Entry> lines = SackValueHud.entries(ChestValueHud.sample(), false);
        assertEquals("Total value:", lines.get(lines.size() - 1).label());
        assertEquals(ChestValueHud.sample().rows().size() + 1, lines.size());
    }

    // ------------------------------------------------------------------ eine Uebersicht, die die Plaetze verschiebt (Skysoft, Skyblocker)

    @Test
    void theSlotsOfAnOrdinaryChestAreInsideTheWindow() {
        // Die Plaetze einer Truhe: Spalten bei 8 + 18 * n, Reihen ab 18 (die Reihen der Truhe) - sechs Reihen gehen bis 18 + 5 * 18 = 108
        for (int row = 0; row < 6; row++) {
            for (int column = 0; column < 9; column++) {
                assertFalse(ChestValueHud.slotOutside(8 + column * 18, 18 + row * 18), "Spalte " + column + " Reihe " + row);
            }
        }
    }

    @Test
    void theSlotsOfAnEnderChestPageNeverLookOutside() {
        // Drei Reihen und die Ecken: das Fenster ist 176 breit
        assertFalse(ChestValueHud.slotOutside(0, 0));
        assertFalse(ChestValueHud.slotOutside(176, 222));
        assertFalse(ChestValueHud.slotOutside(-8, -8), "ein wenig darueber hinaus gilt noch als drinnen");
        assertFalse(ChestValueHud.slotOutside(184, 230));
    }

    @Test
    void aSlotFarOutsideMeansAnOverlayMovedIt() {
        assertTrue(ChestValueHud.slotOutside(600, 40), "weit rechts, in der dritten Spalte der Uebersicht");
        assertTrue(ChestValueHud.slotOutside(-300, 40), "weit links");
        assertTrue(ChestValueHud.slotOutside(40, -200), "weit oben");
        assertTrue(ChestValueHud.slotOutside(40, 900), "weit unten");
        assertTrue(ChestValueHud.slotOutside(-10000, -10000), "ein Platz, der gerade nicht gezeigt wird, steht weit ausserhalb des Bildschirms");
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
        assertFalse(ChestValueHud.shownNow(), "von Haus aus aus");
        assertTrue(ChestValueHud.build().isEmpty(), "ohne offene Seite gibt es nichts zu zeichnen");
    }
}
