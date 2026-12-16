package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.garden.PlotGrid;
import com.shokiteufel.shokimod.gui.HudEditorScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

import java.util.Set;
import java.util.function.IntFunction;

/**
 * The map of the plots as a grid of square cells - like the window "Configure Plots" (user request, 28.11.: "should rather look like the window").
 *
 * <p>Five by five cells, in the arrangement of the plots ({@link PlotGrid#MAP}), each cell like a slot in the inventory: dark ground with an edge. In each cell the icon that was
 * given to the plot in the window Configure Plots ({@code PlotIcons}); if none is known, the two-digit number is in it. The state shows on the frame inside the cell:
 * infested red, the plot you are standing on green, both red outside and green inside - and on the ground (slightly red, slightly green). The frame lies outside the icon (the cell
 * is 22 pixels in size, the icon 16), because everything drawn after an item image can disappear underneath it. With the inventory open, the cell under the pointer lights
 * up, and below the grid is its number; a click on it sends {@code /plottp} (see {@link GardenPlotsHud}).
 *
 * <p>A panel of the HUD editor like the others: it extends {@link HudPanel} and measures and draws itself. Height and width depend only on the font of the headline
 * and do not change with the content - otherwise the panel would jump when pointing at a cell. The panel is built like the others at most four times per second
 * (SafariHud); everything that depends on the content - the numbers, the frames, the ground per plot - is created once in the process, and the text widths are measured once per font. In the
 * frame there is only reading and drawing.
 */
final class GardenPlotsPanel extends HudPanel {

    /** Edge length of a cell: 16 pixels of icon and two frames of one pixel each all around, plus the edge */
    static final int CELL = 22;
    /** The whole grid */
    static final int GRID = CELL * PlotGrid.SIZE;
    private static final int PAD = HudPanel.padding();
    private static final int LINE = 10;
    private static final int GAP = 3;
    static final String TITLE = "Garden Plots";
    private static final int PLOTS = PlotGrid.SIZE * PlotGrid.SIZE;

    /** Where in the cell the icon sits: the edge, one pixel, and two frames of one pixel each */
    private static final int ICON_OFFSET = 3;

    private static final int PANEL_BACKGROUND = 0xFF101010;
    private static final int TOP_EDGE = 0x50FFFFFF;
    private static final int SLOT_EDGE = 0xFF0B0B0B;
    private static final int SLOT_BACKGROUND = 0xFF2B2B2B;
    private static final int SLOT_HOVER = 0xFF5A5A5A;
    private static final int SLOT_INFESTED = 0xFF4A1A1A;
    private static final int SLOT_CURRENT = 0xFF1A3A1F;

    private final Set<Integer> infested;
    private final boolean anyIcon;
    private final IntFunction<ItemStack> icons;

    /** Per plot (0 = barn), once when building: the number in the color of the state, the two frames and the ground */
    private final String[] numberText = new String[PLOTS];
    private final int[] frameOuter = new int[PLOTS];
    private final int[] frameInner = new int[PLOTS];
    private final int[] background = new int[PLOTS];
    /** The icon per plot, queried once when building (null: none known) */
    private final ItemStack[] icon = new ItemStack[PLOTS];

    /** Measured once per font: the width of the headline and that of the numbers */
    private Font measuredFont = null;
    private int titleWidth = 0;
    private final int[] numberWidth = new int[PLOTS];

    /** The line below the grid for the plot under the pointer: only new when the pointer moves to another plot */
    private int captionFor = Integer.MIN_VALUE;
    private String captionText = "";

    /**
     * @param infested the infested plots
     * @param current  the plot you are standing on, or -1
     * @param icons    the icon of a plot (null or empty: none known); queried once per plot when building
     * @param anyIcon  whether any icon is known (otherwise it says below the grid how to get them)
     */
    GardenPlotsPanel(Set<Integer> infested, int current, IntFunction<ItemStack> icons, boolean anyIcon) {
        this.infested = infested == null ? Set.of() : infested;
        this.anyIcon = anyIcon;
        this.icons = icons;
        for (int plot = 0; plot < PLOTS; plot++) {
            boolean bad = this.infested.contains(plot);
            boolean here = plot == current;
            int[] frame = frame(bad, here);
            frameOuter[plot] = frame[0];
            frameInner[plot] = frame[1];
            background[plot] = background(false, bad, here);
            numberText[plot] = PlotGrid.colourOf(plot, this.infested, current) + PlotGrid.cellText(plot);
            ItemStack stack = icons == null ? null : icons.apply(plot);
            icon[plot] = stack == null || stack.isEmpty() ? null : stack;
        }
    }

    int infestedCount() {
        return infested.size();
    }

    /** Measure the text widths once per font - not every frame */
    private void measure(Font font) {
        if (font == measuredFont) return;
        measuredFont = font;
        titleWidth = font.width(TITLE);
        for (int plot = 0; plot < PLOTS; plot++) numberWidth[plot] = font.width(numberText[plot]);
    }

    // ------------------------------------------------------------------ Dimensions

    static int widthFor(int titleWidth) {
        return Math.max(GRID, titleWidth) + PAD * 2;
    }

    static int heightFor() {
        return PAD + LINE + GAP + GRID + GAP + LINE + PAD;
    }

    static int gridTop() {
        return PAD + LINE + GAP;
    }

    /** The left edge of the grid inside the panel: centered, in case the headline should be wider than the grid */
    static int gridLeft(int titleWidth) {
        return PAD + (Math.max(GRID, titleWidth) - GRID) / 2;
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

    // ------------------------------------------------------------------ Click and pointer

    /**
     * Pure: the plot under a point of the panel, or -1 outside the grid. The cells lie next to each other without gaps.
     *
     * @param localX    the distance from the left edge of the panel, in its dimensions (without the scaling)
     * @param localY    the distance from its top edge
     * @param gridLeft  the left edge of the grid inside the panel ({@link #gridLeft})
     */
    static int plotAt(double localX, double localY, int gridLeft) {
        double x = localX - gridLeft;
        double y = localY - gridTop();
        if (x < 0 || y < 0) return -1;
        int column = (int) (x / CELL);
        int row = (int) (y / CELL);
        if (column >= PlotGrid.SIZE || row >= PlotGrid.SIZE) return -1;
        return PlotGrid.plotInCell(row, column);
    }

    /** The plot under a point of the panel (with the font of the headline for the position of the grid), or -1 */
    int plotAt(Font font, double localX, double localY) {
        measure(font);
        return plotAt(localX, localY, gridLeft(titleWidth));
    }

    /** The plot under the pointer - only with the inventory open, because only there a click counts; otherwise -1 */
    private int hoveredPlot(Font font) {
        if (!NearbyOverlay.interactive() || HudEditorScreen.isOpen()) return -1;
        Minecraft client = Minecraft.getInstance();
        if (client.getWindow() == null) return -1;
        SafariHud.Panel panel = SafariHud.Panel.GARDEN_PLOTS;
        float scale = SafariHud.scaleNow(panel, panel.scale());
        if (scale <= 0) return -1;
        double mouseX = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / client.getWindow().getScreenWidth();
        double mouseY = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / client.getWindow().getScreenHeight();
        return plotAt(font, (mouseX - SafariHud.originX(panel)) / scale, (mouseY - SafariHud.originY(panel)) / scale);
    }

    // ------------------------------------------------------------------ State

    /**
     * Pure: the two frames of a cell, outer and inner (0: none). Infested red, here green; both: red outside, green inside - this way the plot you are
     * standing on that is also infested can still be recognized as both.
     */
    static int[] frame(boolean infested, boolean here) {
        if (infested && here) return new int[] {HudColours.RED, HudColours.GREEN};
        if (infested) return new int[] {HudColours.RED, HudColours.RED};
        if (here) return new int[] {HudColours.GREEN, HudColours.GREEN};
        return new int[] {0, 0};
    }

    /** Pure: the ground of a cell: light under the pointer, otherwise tinted by state (infested before here) */
    static int background(boolean hovered, boolean infested, boolean here) {
        if (hovered) return SLOT_HOVER;
        if (infested) return SLOT_INFESTED;
        if (here) return SLOT_CURRENT;
        return SLOT_BACKGROUND;
    }

    /**
     * Pure: the line below the grid. When pointing at a cell, its number is shown (the barn as "Barn", an infested plot with "infested"); otherwise, if plots are
     * infested, how many; otherwise - as long as no icon is known yet - the hint on how to get the icons; otherwise nothing.
     *
     * @param hovered         the plot under the pointer, or -1
     * @param hoveredInfested whether this plot is infested
     * @param infestedCount   how many plots are infested
     * @param anyIcon         whether any icon is known
     */
    static String caption(int hovered, boolean hoveredInfested, int infestedCount, boolean anyIcon) {
        if (hovered >= 0) {
            return "§7" + (hovered == PlotGrid.BARN ? "Barn" : "Plot " + hovered) + (hoveredInfested ? " §c(infested)" : "");
        }
        if (infestedCount > 0) return "§c" + infestedCount + " infested";
        if (!anyIcon) return "§8Open Configure Plots for icons";
        return "";
    }

    // ------------------------------------------------------------------ Drawing

    /** Opacity only on the ground of the panel, as with the other panels (the text stays fully opaque) */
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

        int gridX = left + gridLeft(titleWidth);
        int gridY = top + gridTop();
        int hovered = hoveredPlot(font);
        for (int row = 0; row < PlotGrid.SIZE; row++) {
            for (int column = 0; column < PlotGrid.SIZE; column++) {
                drawCell(graphics, font, gridX + column * CELL, gridY + row * CELL, PlotGrid.plotInCell(row, column), hovered);
            }
        }
        if (hovered != captionFor) {
            captionFor = hovered;
            captionText = caption(hovered, hovered >= 0 && infested.contains(hovered), infested.size(), anyIcon);
        }
        if (!captionText.isEmpty()) graphics.text(font, captionText, left + PAD, gridY + GRID + GAP, HudColours.WHITE, true);
    }

    private void drawCell(GuiGraphicsExtractor graphics, Font font, int x, int y, int plot, int hovered) {
        graphics.fill(x, y, x + CELL, y + CELL, SLOT_EDGE);
        graphics.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, plot == hovered ? SLOT_HOVER : background[plot]);
        if (frameOuter[plot] != 0) ring(graphics, x + 1, y + 1, CELL - 2, frameOuter[plot]);
        if (frameInner[plot] != 0) ring(graphics, x + 2, y + 2, CELL - 4, frameInner[plot]);

        ItemStack stack = icon[plot];
        if (stack != null) {
            graphics.fakeItem(stack, x + ICON_OFFSET, y + ICON_OFFSET);
            return;
        }
        // No icon known: the number in the color of the state (like the map before, as text)
        graphics.text(font, numberText[plot], x + (CELL - numberWidth[plot]) / 2, y + (CELL - font.lineHeight) / 2 + 1, HudColours.WHITE, true);
    }

    /** A frame one pixel thick: a square of edge length {@code size} whose edge is drawn */
    private static void ring(GuiGraphicsExtractor graphics, int x, int y, int size, int colour) {
        graphics.fill(x, y, x + size, y + 1, colour);
        graphics.fill(x, y + size - 1, x + size, y + size, colour);
        graphics.fill(x, y + 1, x + 1, y + size - 1, colour);
        graphics.fill(x + size - 1, y + 1, x + size, y + size - 1, colour);
    }
}
