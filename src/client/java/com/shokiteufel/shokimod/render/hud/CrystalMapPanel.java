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
 * <p>Ein Kasten des HUD-Editors wie die anderen: Er erbt von {@link HudPanel} und misst und zeichnet sich selbst; Breite und Hoehe haengen nur von der Schrift der Ueberschrift ab.
 * Gebaut wird er hoechstens viermal je Sekunde (SafariHud) - die Orte stehen dann in Feldern; der Pfeil liest die Stelle des Spielers in jedem Bild, damit er nicht ruckelt.
 */
final class CrystalMapPanel extends HudPanel {

    /** Kantenlaenge der Karte in Punkten */
    static final int MAP = 100;
    static final String TITLE = "Crystal Hollows";
    private static final int PAD = HudPanel.padding();
    private static final int LINE = 10;
    private static final int GAP = 3;
    /** Wie viele echte Orte es gibt (ohne "Unknown") */
    static final int PLACES = Place.values().length - 1;

    private static final int PANEL_BACKGROUND = 0xFF101010;
    private static final int TOP_EDGE = 0x50FFFFFF;
    private static final int MAP_EDGE = 0xFF000000;
    private static final int GRID = 0x26FFFFFF;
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
    private final String caption;
    /** Im HUD-Editor: der Pfeil steht in der Mitte statt an der Stelle des Spielers */
    private final boolean sample;

    private Font measuredFont = null;
    private int titleWidth = 0;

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
        int real = 0;
        for (int i = 0; i < n; i++) {
            Place place = found == null ? SAMPLE[i].place : found[i].place;
            double x = found == null ? SAMPLE[i].x : found[i].x + 0.5;
            double z = found == null ? SAMPLE[i].z : found[i].z + 0.5;
            dotX[i] = CrystalPlaces.mapPos(x, MAP);
            dotY[i] = CrystalPlaces.mapPos(z, MAP);
            dotColour[i] = 0xFF000000 | place.rgb;
            dotSize[i] = dotSize(place.small, markerSize);
            if (place.real()) real++;
        }
        this.caption = caption(real, found == null);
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

    /** Die Zeile unter der Karte: wie viele der Orte gefunden sind. Im Beispiel des HUD-Editors eine feste Zahl */
    static String caption(int found, boolean sample) {
        if (sample) return "§73 of " + PLACES + " found";
        if (found == 0) return "§8Nothing found yet";
        return "§7" + found + " of " + PLACES + " found";
    }

    static int widthFor(int titleWidth) {
        return Math.max(MAP + 2, titleWidth) + PAD * 2;
    }

    static int heightFor() {
        return PAD + LINE + GAP + MAP + 2 + GAP + LINE + PAD;
    }

    /** Wo die Karte (mit ihrem Rand) im Kasten oben beginnt */
    static int mapTop() {
        return PAD + LINE + GAP + 1;
    }

    /** Die linke Kante der Karte im Kasten: mittig, falls die Ueberschrift breiter sein sollte */
    static int mapLeft(int titleWidth) {
        return PAD + 1 + (Math.max(MAP + 2, titleWidth) - (MAP + 2)) / 2;
    }

    String captionText() {
        return caption;
    }

    private void measure(Font font) {
        if (font == measuredFont) return;
        measuredFont = font;
        titleWidth = font.width(TITLE);
    }

    @Override
    public boolean isEmpty() {
        return false;
    }

    @Override
    public int width(Font font) {
        measure(font);
        return widthFor(titleWidth);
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
        measure(font);
        int right = left + widthFor(titleWidth);
        graphics.fill(left, top, right, top + heightFor(), withAlpha(PANEL_BACKGROUND, alpha));
        graphics.fill(left, top, right, top + 1, withAlpha(TOP_EDGE, alpha));
        graphics.text(font, TITLE, left + PAD, top + PAD, HudColours.GOLD, true);

        int mx = left + mapLeft(titleWidth);
        int my = top + mapTop();
        graphics.fill(mx - 1, my - 1, mx + MAP + 1, my + MAP + 1, MAP_EDGE);
        // Die vier Viertel decken die ganze Karte: ein eigener Grund darunter braeuchte jedes Bild einen Aufruf mehr
        drawQuadrants(graphics, mx, my);
        // Ein Raster aus vier mal vier Feldern: zum Abschaetzen, wo etwas liegt
        for (int i = 1; i < 4; i++) {
            int offset = i * MAP / 4;
            graphics.fill(mx + offset, my, mx + offset + 1, my + MAP, GRID);
            graphics.fill(mx, my + offset, mx + MAP, my + offset + 1, GRID);
        }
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

        graphics.text(font, caption, left + PAD, my + MAP + 1 + GAP, HudColours.WHITE, true);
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
