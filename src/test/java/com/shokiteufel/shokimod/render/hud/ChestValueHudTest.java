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

    @Test
    void withoutAPageAndOutsideTheEditorTheBoxIsEmptyAndNotShown() {
        assertFalse(ChestValueHud.shownNow(), "von Haus aus aus");
        assertTrue(ChestValueHud.build().isEmpty(), "ohne offene Seite gibt es nichts zu zeichnen");
    }
}
