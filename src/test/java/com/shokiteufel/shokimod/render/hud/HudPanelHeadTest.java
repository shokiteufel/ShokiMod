package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Die Zeile mit Kopf im Kasten (Party-Kasten, 7.12.): acht Punkte Kopf, zwei Abstand, dann der Name - auch ohne Bild bleibt der Platz frei */
class HudPanelHeadTest {

    /** Sechs Punkte je sichtbares Zeichen, Farbcodes ohne Breite */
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
        assertEquals(text.contentWidth(FONT) + 10, head.contentWidth(FONT), "der Platz bleibt frei, damit die Namen untereinander stehen");
        assertEquals(text.height(), head.height(), "so hoch wie eine Textzeile");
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
        assertNull(panel.headAt(3), "hinter der letzten Zeile keiner");
    }

    @Test
    void aHeadRowHasNoBoldValueAndStaysAsItWas() {
        HudPanel plain = new HudPanel(true).head((g, x, y, size) -> {
        }, "§fWolfgang_Amadeus", COLOUR);
        int before = plain.contentWidth(FONT);
        HudPanel marked = new HudPanel(true).head((g, x, y, size) -> {
        }, "§fWolfgang_Amadeus", COLOUR).boldValue();
        assertEquals(before, marked.contentWidth(FONT), "eine Kopfzeile hat keinen Wert, der fett werden koennte");
    }
}
