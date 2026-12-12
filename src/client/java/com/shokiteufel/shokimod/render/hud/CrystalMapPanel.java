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
 * The map of the Crystal Hollows (Mining > Map): a square on which the found locations are shown as colored dots, plus the player's arrow.
 *
 * <p>User request (30.11.): "a Crystal Hollows map itself ... under Mining > Map". Skyblocker's map ({@code CrystalsHudWidget}, LGPL-3.0, read on 30.11.2026) puts an image
 * of the world underneath; here there is no image. Up to 2.9.4 the ground was dark with a grid; since 2.9.5 the five areas lie underneath (user 3.12.: "something huge is missing there, please
 * add the 5 areas, with the same colors"): four quarters (Jungle, Mithril Deposits, Goblin Holdout, Precursor Remnants) and the circle of the Nucleus, self-drawn areas
 * in the colors of Skyblocker's image ({@link CrystalAreas}) - the image itself is not taken over. The names are written small in the quarters; the circle is too small for a name.
 * The world extends from 202 to 823 in X and Z and is mapped onto {@link #MAP} pixels; north is up. The locations carry Skyblocker's colors ({@link Place}), small locations
 * a dot half the size. The arrow is that of the Funny Map (NoammAddons, CC0), rotated to the viewing direction.
 *
 * <p>Since 2.9.11 only the map is there (user 3.12.: "also remove the grid pattern in the areas, and the map description above and below is not needed"): no grid
 * in the areas, no headline "Crystal Hollows" above it and no line "Nothing found yet" / "3 of 12 found" below it. The map sits in a dark frame.
 *
 * <p>A panel of the HUD editor like the others: it extends {@link HudPanel} and measures and draws itself; width and height depend only on the map.
 * It is built at most four times per second (SafariHud) - the locations are then held in fields; the arrow reads the player's position every frame so that it does not stutter.
 */
final class CrystalMapPanel extends HudPanel {

    /** Edge length of the map in pixels */
    static final int MAP = 100;
    private static final int PAD = HudPanel.padding();

    private static final int PANEL_BACKGROUND = 0xFF101010;
    private static final int TOP_EDGE = 0x50FFFFFF;
    private static final int MAP_EDGE = 0xFF000000;
    private static final int DOT_EDGE = 0xFF000000;
    /** The dividing lines of the quarters and the edge of the Nucleus circle */
    private static final int AREA_LINE = 0xFF000000;
    /** The names of the areas: three quarters of the font height (6 of 8 pixels per line) */
    private static final float LABEL_SCALE = 0.75f;
    private static final int LABEL_LINE = 6;
    /** The circle of the Nucleus and its edge (one pixel more), as width per row - calculated once */
    private static final int NUCLEUS_RADIUS = CrystalAreas.nucleusRadius(MAP);
    private static final int[] NUCLEUS_ROWS = CrystalAreas.halfWidths(NUCLEUS_RADIUS);
    private static final int[] NUCLEUS_EDGE_ROWS = CrystalAreas.halfWidths(NUCLEUS_RADIUS + 1);

    /** The arrow of the Funny Map (NoammAddons, CC0): 7 by 7, black edge, light core */
    private static final Identifier ARROW = Identifier.fromNamespaceAndPath("shokimod", "textures/gui/dungeonmap/marker.png");
    private static final int ARROW_SIZE = 10;

    private final int[] dotX;
    private final int[] dotY;
    private final int[] dotColour;
    private final int[] dotSize;
    /** In the HUD editor: the arrow is in the middle instead of at the player's position */
    private final boolean sample;

    /**
     * @param found      the found locations (null: no set, then the examples apply - in the HUD editor outside the Crystal Hollows)
     * @param markerSize the base size of a dot in pixels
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

    /** A location in the HUD editor's example */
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

    // ------------------------------------------------------------------ Dimensions and texts (pure)

    /** The edge length of a dot: a small location has half the size, never below 2 pixels */
    static int dotSize(boolean small, int base) {
        int size = Math.max(2, base);
        return small ? Math.max(2, size / 2) : size;
    }

    /** The width of the panel: the map with its edge (one pixel per side) and the frame */
    static int widthFor() {
        return MAP + 2 + PAD * 2;
    }

    /** The height of the panel: likewise - the panel is square, without a line above or below */
    static int heightFor() {
        return MAP + 2 + PAD * 2;
    }

    /** Where the map (with its edge) starts at the top inside the panel */
    static int mapTop() {
        return PAD + 1;
    }

    /** The left edge of the map inside the panel */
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

    // ------------------------------------------------------------------ Drawing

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
        // The four quarters cover the whole map: a separate ground underneath would need one more call every frame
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

    /** The four quarters, each in the color of its area */
    private static void drawQuadrants(GuiGraphicsExtractor graphics, int mx, int my) {
        for (Area area : Area.values()) {
            if (!area.isQuadrant()) continue;
            int[] b = CrystalAreas.quadrantBounds(area, MAP);
            graphics.fill(mx + b[0], my + b[1], mx + b[2], my + b[3], 0xFF000000 | area.rgb);
        }
    }

    /** The two dividing lines of the quarters and above them the circle of the Nucleus (black edge) in the middle */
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

    /** The names of the four quarters, small and in the middle of the quarter, light or dark depending on the ground; one line per word. The circle of the Nucleus is too small for a name. */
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

    /** The player's arrow, rotated to the viewing direction (north is up, as with the Funny Map) - the position is read every frame so that it does not stutter */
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
