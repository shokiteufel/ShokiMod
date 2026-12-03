package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.handler.CrystalMap;
import com.shokiteufel.shokimod.util.CrystalAreas;
import com.shokiteufel.shokimod.util.CrystalAreas.Area;
import com.shokiteufel.shokimod.util.CrystalPlaces;
import com.shokiteufel.shokimod.util.CrystalPlaces.Place;
import com.shokiteufel.shokimod.util.TextCache;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Die Karte der Crystal Hollows (Mining > Map): ein Quadrat, auf dem die gefundenen Orte als farbige Punkte stehen und der Pfeil des Spielers.
 *
 * <p>Wunsch des Users (30.11.): "eine Crystalhollows map selber ... unter Mining > Map". Skyblockers Karte ({@code CrystalsHudWidget}, LGPL-3.0, am 30.11.2026 gelesen) legt ein Bild
 * der Welt darunter; hier gibt es kein Bild. Bis 2.9.4 war der Grund dunkel mit einem Raster; seit 2.9.5 liegen die fuenf Gebiete darunter (User 3.12.: "da fehlt gewaltig was, bitte
 * die 5 Areas einfuegen, mit den gleichen Farben"): vier Viertel (Jungle, Mithril Deposits, Goblin Holdout, Precursor Remnants) und der Kreis der Nucleus, selbst gezeichnete Flaechen
 * in den Farben von Skyblockers Bild ({@link CrystalAreas}) - das Bild selbst ist nicht uebernommen. Die Namen stehen klein in den Vierteln; der Kreis ist zu klein fuer einen Namen.
 * Die Welt reicht von 202 bis 823 in X und Z und wird auf {@link #MAP} Punkte gelegt; Norden ist oben. Die Orte tragen die Farben von Skyblocker ({@link Place}), kleine Orte
 * einen halb so grossen Punkt. Der Pfeil ist der der Funny Map (NoammAddons, CC0), gedreht in Blickrichtung.
 *
 * <p>Seit 2.9.11 steht nur noch die Karte da (User 3.12.: "das Gitter-Muster in den Areas noch weg machen und die Map-Beschreibung drueber und drunter braucht man nicht"): kein Raster
 * in den Gebieten, keine Ueberschrift "Crystal Hollows" darueber und keine Zeile "Nothing found yet" / "3 of 12 found" darunter. Die Karte steht in einem dunklen Rahmen.
 *
 * <p>Ein Kasten des HUD-Editors wie die anderen: Er erbt von {@link HudPanel} und misst und zeichnet sich selbst; Breite und Hoehe haengen nur von der Karte ab.
 * Gebaut wird er hoechstens viermal je Sekunde (SafariHud) - die Orte stehen dann in Feldern; der Pfeil liest die Stelle des Spielers in jedem Bild, damit er nicht ruckelt.
 */
final class CrystalMapPanel extends HudPanel {

    /** Kantenlaenge der Karte in Punkten */
    static final int MAP = 100;
    private static final int PAD = HudPanel.padding();

    private static final int PANEL_BACKGROUND = 0xFF101010;
    private static final int TOP_EDGE = 0x50FFFFFF;
    private static final int MAP_EDGE = 0xFF000000;
    private static final int DOT_EDGE = 0xFF000000;
    /** Die Trennlinien der Viertel und der Rand des Kreises der Nucleus */
    private static final int AREA_LINE = 0xFF000000;
    /** Die Namen der Gebiete: drei Viertel der Schrifthoehe (6 von 8 Punkten je Zeile) */
    private static final float LABEL_SCALE = 0.75f;
    private static final int LABEL_LINE = 6;
    /** Der Kreis der Nucleus und sein Rand (ein Punkt mehr), als Breite je Zeile - einmal gerechnet */
    private static final int NUCLEUS_RADIUS = CrystalAreas.nucleusRadius(MAP);
    private static final int[] NUCLEUS_ROWS = CrystalAreas.halfWidths(NUCLEUS_RADIUS);
    private static final int[] NUCLEUS_EDGE_ROWS = CrystalAreas.halfWidths(NUCLEUS_RADIUS + 1);

    /** Der Pfeil der Funny Map (NoammAddons, CC0): 7 mal 7, schwarzer Rand, heller Kern */
    private static final Identifier ARROW = Identifier.fromNamespaceAndPath("shokimod", "textures/gui/dungeonmap/marker.png");
    private static final int ARROW_SIZE = 10;

    private final int[] dotX;
    private final int[] dotY;
    private final int[] dotColour;
    private final int[] dotSize;
    /** Im HUD-Editor: der Pfeil steht in der Mitte statt an der Stelle des Spielers */
    private final boolean sample;

    /**
     * @param found      die gefundenen Orte (null: kein Satz, dann gelten die Beispiele - im HUD-Editor ausserhalb der Crystal Hollows)
     * @param markerSize die Grundgroesse eines Punktes in Punkten
     */
    CrystalMapPanel(CrystalMap.Found[] found, boolean sample, int markerSize) {
        this.sample = sample;
        int n = found == null ? SAMPLE.length : found.length;
        dotX = new int[n];
        dotY = new int[n];
        dotColour = new int[n];
        dotSize = new int[n];
        for (int i = 0; i < n; i++) {
            Place place = found == null ? SAMPLE[i].place : found[i].place;
            double x = found == null ? SAMPLE[i].x : found[i].x + 0.5;
            double z = found == null ? SAMPLE[i].z : found[i].z + 0.5;
            dotX[i] = CrystalPlaces.mapPos(x, MAP);
            dotY[i] = CrystalPlaces.mapPos(z, MAP);
            dotColour[i] = 0xFF000000 | place.rgb;
            dotSize[i] = dotSize(place.small, markerSize);
        }
    }

    /** Ein Ort im Beispiel des HUD-Editors */
    private record Sample(Place place, int x, int z) {
    }

    private static final Sample[] SAMPLE = {
            new Sample(Place.JUNGLE_TEMPLE, 300, 330),
            new Sample(Place.MINES_OF_DIVAN, 700, 300),
            new Sample(Place.GOBLIN_QUEENS_DEN, 720, 700),
            new Sample(Place.LOST_PRECURSOR_CITY, 330, 700),
            new Sample(Place.FAIRY_GROTTO, 450, 280),
            new Sample(Place.KHAZAD_DUM, 560, 760)
    };

    // ------------------------------------------------------------------ Mass und Texte (rein)

    /** Die Kantenlaenge eines Punktes: ein kleiner Ort hat die halbe Groesse, nie unter 2 Punkten */
    static int dotSize(boolean small, int base) {
        int size = Math.max(2, base);
        return small ? Math.max(2, size / 2) : size;
    }

    /** Die Breite des Kastens: die Karte mit ihrem Rand (ein Punkt je Seite) und dem Rahmen */
    static int widthFor() {
        return MAP + 2 + PAD * 2;
    }

    /** Die Hoehe des Kastens: ebenso - der Kasten ist quadratisch, ohne Zeile darueber oder darunter */
    static int heightFor() {
        return MAP + 2 + PAD * 2;
    }

    /** Wo die Karte (mit ihrem Rand) im Kasten oben beginnt */
    static int mapTop() {
        return PAD + 1;
    }

    /** Die linke Kante der Karte im Kasten */
    static int mapLeft() {
        return PAD + 1;
    }

    @Override
    public boolean isEmpty() {
        return false;
    }

    @Override
    public int width(Font font) {
        return widthFor();
    }

    @Override
    public int height() {
        return heightFor();
    }

    // ------------------------------------------------------------------ Zeichnen

    private static int withAlpha(int colour, float alpha) {
        int a = Math.round(((colour >>> 24) & 0xFF) * Math.clamp(alpha, 0f, 1f));
        return (a << 24) | (colour & 0xFFFFFF);
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, Font font, int left, int top, float alpha) {
        int right = left + widthFor();
        graphics.fill(left, top, right, top + heightFor(), withAlpha(PANEL_BACKGROUND, alpha));
        graphics.fill(left, top, right, top + 1, withAlpha(TOP_EDGE, alpha));

        int mx = left + mapLeft();
        int my = top + mapTop();
        graphics.fill(mx - 1, my - 1, mx + MAP + 1, my + MAP + 1, MAP_EDGE);
        // Die vier Viertel decken die ganze Karte: ein eigener Grund darunter braeuchte jedes Bild einen Aufruf mehr
        drawQuadrants(graphics, mx, my);
        drawDividersAndNucleus(graphics, mx, my);
        drawLabels(graphics, font, mx, my);

        for (int i = 0; i < dotX.length; i++) {
            int half = dotSize[i] / 2;
            int x0 = mx + dotX[i] - half;
            int y0 = my + dotY[i] - half;
            graphics.fill(x0 - 1, y0 - 1, x0 + dotSize[i] + 1, y0 + dotSize[i] + 1, DOT_EDGE);
            graphics.fill(x0, y0, x0 + dotSize[i], y0 + dotSize[i], dotColour[i]);
        }

        drawPlayer(graphics, mx, my);
    }

    /** Die vier Viertel, jedes in der Farbe seines Gebiets */
    private static void drawQuadrants(GuiGraphicsExtractor graphics, int mx, int my) {
        for (Area area : Area.values()) {
            if (!area.isQuadrant()) continue;
            int[] b = CrystalAreas.quadrantBounds(area, MAP);
            graphics.fill(mx + b[0], my + b[1], mx + b[2], my + b[3], 0xFF000000 | area.rgb);
        }
    }

    /** Die zwei Trennlinien der Viertel und darueber der Kreis der Nucleus (Rand schwarz) in der Mitte */
    private static void drawDividersAndNucleus(GuiGraphicsExtractor graphics, int mx, int my) {
        int split = CrystalAreas.splitAt(MAP);
        graphics.fill(mx + split, my, mx + split + 1, my + MAP, AREA_LINE);
        graphics.fill(mx, my + split, mx + MAP, my + split + 1, AREA_LINE);

        int cx = mx + split;
        int cy = my + split;
        int outer = NUCLEUS_RADIUS + 1;
        for (int i = 0; i < NUCLEUS_EDGE_ROWS.length; i++) {
            int half = NUCLEUS_EDGE_ROWS[i];
            graphics.fill(cx - half, cy + i - outer, cx + half + 1, cy + i - outer + 1, AREA_LINE);
        }
        int nucleus = 0xFF000000 | Area.NUCLEUS.rgb;
        for (int i = 0; i < NUCLEUS_ROWS.length; i++) {
            int half = NUCLEUS_ROWS[i];
            graphics.fill(cx - half, cy + i - NUCLEUS_RADIUS, cx + half + 1, cy + i - NUCLEUS_RADIUS + 1, nucleus);
        }
    }

    /** Die Namen der vier Viertel, klein und in der Mitte des Viertels, hell oder dunkel je nach Grund; je Wort eine Zeile. Der Kreis der Nucleus ist zu klein fuer einen Namen. */
    private static void drawLabels(GuiGraphicsExtractor graphics, Font font, int mx, int my) {
        for (Area area : Area.values()) {
            if (!area.isQuadrant()) continue;
            int[] b = CrystalAreas.quadrantBounds(area, MAP);
            String[] lines = CrystalAreas.lines(area);
            int colour = CrystalAreas.labelColour(area.rgb);
            float centerX = mx + (b[0] + b[2]) / 2.0f;
            float y = my + (b[1] + b[3]) / 2.0f - lines.length * LABEL_LINE / 2.0f;
            for (String line : lines) {
                float x = centerX - TextCache.breite(font, line) * LABEL_SCALE / 2.0f;
                graphics.pose().pushMatrix();
                graphics.pose().translate(x, y);
                graphics.pose().scale(LABEL_SCALE, LABEL_SCALE);
                graphics.text(font, line, 0, 0, colour, false);
                graphics.pose().popMatrix();
                y += LABEL_LINE;
            }
        }
    }

    /** Der Pfeil des Spielers, in Blickrichtung gedreht (Norden ist oben, wie bei der Funny Map) - die Stelle wird in jedem Bild gelesen, damit er nicht ruckelt */
    private void drawPlayer(GuiGraphicsExtractor graphics, int mx, int my) {
        double worldX = (CrystalPlaces.MIN_XZ + CrystalPlaces.MAX_XZ) / 2.0;
        double worldZ = worldX;
        double yaw = 180.0;
        if (!sample) {
            var player = Minecraft.getInstance().player;
            if (player == null) return;
            worldX = player.getX();
            worldZ = player.getZ();
            yaw = player.getYRot() + 180.0;
        }
        int px = mx + CrystalPlaces.mapPos(worldX, MAP);
        int py = my + CrystalPlaces.mapPos(worldZ, MAP);
        graphics.pose().pushMatrix();
        graphics.pose().translate(px, py);
        graphics.pose().rotate((float) Math.toRadians(yaw));
        graphics.blit(RenderPipelines.GUI_TEXTURED, ARROW, -ARROW_SIZE / 2, -ARROW_SIZE / 2, 0f, 0f, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE, 0xFFFFFFFF);
        graphics.pose().popMatrix();
    }
}
