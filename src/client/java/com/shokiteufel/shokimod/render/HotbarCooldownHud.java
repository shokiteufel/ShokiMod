package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.handler.HotbarCooldown;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/**
 * Die Zahlen der Abklingzeit (Misc > Hotbar cooldowns) auf den Plätzen der Schnellzugriffsleiste, siehe {@link HotbarCooldown}.
 *
 * Gerechnet wird nichts im Bild: Texte, Farben und Breiten baut der Tick ({@link HotbarCooldown#shown()}), das Bild liest sie und zeichnet.
 *
 * Die Plätze liegen, wie das Spiel sie zeichnet: die Leiste ist 182 breit und sitzt mittig, das Item des Platzes {@code i} steht bei
 * {@code Breite / 2 - 90 + i * 20 + 2} und 19 über dem unteren Rand, 16 mal 16 groß. Die Zahl liegt mittig darauf. Hat ein Item zwei
 * Zähler (zwei Fähigkeiten), stehen sie untereinander, kleiner.
 */
public final class HotbarCooldownHud {

    private static final int YELLOW = 0xFFFFFF55;
    private static final int RED = 0xFFFF5555;

    private HotbarCooldownHud() {
    }

    /** Ein Aufruf je Bild: ohne laufenden Zähler ist die Liste leer und es bleibt bei einem Blick darauf */
    public static void render(GuiGraphicsExtractor graphics) {
        List<HotbarCooldown.Shown> list = HotbarCooldown.shown();
        if (list.isEmpty()) return;
        Minecraft client = Minecraft.getInstance();
        // Bei offenem Fenster liegt die Leiste hinter ihm
        if (client.gui.screen() != null) return;
        int left = graphics.guiWidth() / 2 - 90 + 2;
        int top = graphics.guiHeight() - 19;
        for (HotbarCooldown.Shown s : list) draw(graphics, client.font, s.rows(), left + s.slot() * 20, top);
    }

    private static void draw(GuiGraphicsExtractor graphics, Font font, List<HotbarCooldown.Row> rows, int x, int y) {
        float scale = rows.size() == 1 ? 1.0f : 0.7f;
        float block = rows.size() * font.lineHeight * scale;
        for (int i = 0; i < rows.size(); i++) {
            HotbarCooldown.Row row = rows.get(i);
            // Eine lange Zahl ("120") bleibt auf dem Platz: schmaler, statt über die Nachbarn zu ragen
            float s = row.width() * scale > 16f ? 16f / row.width() : scale;
            graphics.pose().pushMatrix();
            graphics.pose().translate(x + 8f, y + 8f - block / 2f + i * font.lineHeight * scale);
            graphics.pose().scale(s, s);
            graphics.text(font, row.text(), -row.width() / 2, 0, row.red() ? RED : YELLOW, true);
            graphics.pose().popMatrix();
        }
    }
}
