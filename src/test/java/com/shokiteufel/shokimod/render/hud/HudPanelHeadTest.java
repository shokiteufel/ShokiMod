package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The line with a head in the box (party box, 7.12.): eight pixels of head, two of spacing, then the name - without an image the space stays free too */
class HudPanelHeadTest {

    /** Six pixels per visible character, color codes without width */
    private static final ToIntFunction<String> FONT = text -> text.replaceAll("§.", "").length() * 6;
    private static final int COLOUR = 0xFFFFFFFF;

    @Test
    void aHeadRowIsTenPointsWiderThanTheSameTextRow() {
        HudPanel head = new HudPanel(false).head((g, x, y, size) -> {
        }, "§fWolfgang_Amadeus", COLOUR);
        HudPanel text = new HudPanel(false).line("§fWolfgang_Amadeus", COLOUR);
        assertEquals(text.contentWidth(FONT) + 10, head.contentWidth(FONT));
    }

    @Test
    void aHeadRowWithoutAPictureKeepsItsPlaceAndItsHeight() {
        HudPanel head = new HudPanel(false).head(null, "§fWolfgang_Amadeus", COLOUR);
        HudPanel text = new HudPanel(false).line("§fWolfgang_Amadeus", COLOUR);
        assertEquals(text.contentWidth(FONT) + 10, head.contentWidth(FONT), "the space stays free so that the names are aligned with each other");
        assertEquals(text.height(), head.height(), "as tall as a text line");
        assertNull(head.headAt(0));
    }

    @Test
    void theHeadBelongsToItsOwnRowOnly() {
        HudPanel panel = new HudPanel(false).title("Party (2)", COLOUR).head((g, x, y, size) -> {
        }, "A", COLOUR).line("B", COLOUR);
        assertNull(panel.headAt(0));
        assertNotNull(panel.headAt(1));
        assertNull(panel.headAt(2));
        assertNull(panel.headAt(-1));
        assertNull(panel.headAt(3), "none behind the last line");
    }

    @Test
    void aHeadRowHasNoBoldValueAndStaysAsItWas() {
        HudPanel plain = new HudPanel(true).head((g, x, y, size) -> {
        }, "§fWolfgang_Amadeus", COLOUR);
        int before = plain.contentWidth(FONT);
        HudPanel marked = new HudPanel(true).head((g, x, y, size) -> {
        }, "§fWolfgang_Amadeus", COLOUR).boldValue();
        assertEquals(before, marked.contentWidth(FONT), "a head line has no value that could become bold");
    }
}
