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
 * Die Karte der Plots als Raster quadratischer Felder - wie das Fenster "Configure Plots" (Wunsch des Users, 28.11.: "soll eher wie das Fenster aussehen").
 *
 * <p>Fuenf mal fuenf Felder, in der Anordnung der Plots ({@link PlotGrid#MAP}), das Feld wie ein Platz im Inventar: dunkler Grund mit Rand. In jedem Feld das Symbol, das man
 * dem Plot im Fenster Configure Plots gegeben hat ({@code PlotIcons}); ist keines bekannt, steht die zweistellige Nummer darin. Der Zustand zeigt sich am Rahmen innen im Feld:
 * befallen rot, der Plot, auf dem man steht, gruen, beides rot aussen und gruen innen - und am Grund (leicht rot, leicht gruen). Der Rahmen liegt ausserhalb des Symbols (das Feld
 * ist 22 Punkte gross, das Symbol 16), denn alles, was nach einem Gegenstandsbild gezeichnet wird, kann darunter verschwinden. Bei offenem Inventar hellt das Feld unter dem Zeiger
 * auf, und unter dem Raster steht seine Nummer; ein Klick darauf schickt {@code /plottp} (siehe {@link GardenPlotsHud}).
 *
 * <p>Ein Kasten des HUD-Editors wie die anderen: Er erbt von {@link HudPanel} und misst und zeichnet sich selbst. Hoehe und Breite haengen nur von der Schrift der Ueberschrift ab
 * und aendern sich nicht mit dem Inhalt - sonst wuerde der Kasten beim Zeigen auf ein Feld springen. Gebaut wird der Kasten wie die anderen hoechstens viermal je Sekunde
 * (SafariHud); alles, was vom Inhalt abhaengt - die Zahlen, die Rahmen, der Grund je Plot -, entsteht dabei einmal, und die Schriftbreiten werden einmal je Schrift gemessen. Im
 * Bild wird nur gelesen und gezeichnet.
 */
final class GardenPlotsPanel extends HudPanel {

    /** Kantenlaenge eines Felds: 16 Punkte Symbol und zwei Rahmen von je einem Punkt rundherum, dazu der Rand */
    static final int CELL = 22;
    /** Das ganze Raster */
    static final int GRID = CELL * PlotGrid.SIZE;
    private static final int PAD = HudPanel.padding();
    private static final int LINE = 10;
    private static final int GAP = 3;
    static final String TITLE = "Garden Plots";
    private static final int PLOTS = PlotGrid.SIZE * PlotGrid.SIZE;

    /** Wo im Feld das Symbol sitzt: der Rand, ein Punkt, und zwei Rahmen von je einem Punkt */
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

    /** Je Plot (0 = Scheune), einmal beim Bau: die Nummer in der Farbe des Zustands, die beiden Rahmen und der Grund */
    private final String[] numberText = new String[PLOTS];
    private final int[] frameOuter = new int[PLOTS];
    private final int[] frameInner = new int[PLOTS];
    private final int[] background = new int[PLOTS];
    /** Das Symbol je Plot, einmal beim Bau gefragt (null: keines bekannt) */
    private final ItemStack[] icon = new ItemStack[PLOTS];

    /** Einmal je Schrift gemessen: die Breite der Ueberschrift und die der Nummern */
    private Font measuredFont = null;
    private int titleWidth = 0;
    private final int[] numberWidth = new int[PLOTS];

    /** Die Zeile unter dem Raster fuer den Plot unter dem Zeiger: nur neu, wenn der Zeiger auf einen anderen Plot kommt */
    private int captionFor = Integer.MIN_VALUE;
    private String captionText = "";

    /**
     * @param infested die befallenen Plots
     * @param current  der Plot, auf dem man steht, oder -1
     * @param icons    das Symbol eines Plots (null oder leer: keines bekannt); wird beim Bau einmal je Plot gefragt
     * @param anyIcon  ob irgendein Symbol bekannt ist (sonst steht unter dem Raster, wie man sie holt)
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

    /** Die Schriftbreiten einmal je Schrift messen - nicht in jedem Bild */
    private void measure(Font font) {
        if (font == measuredFont) return;
        measuredFont = font;
        titleWidth = font.width(TITLE);
        for (int plot = 0; plot < PLOTS; plot++) numberWidth[plot] = font.width(numberText[plot]);
    }

    // ------------------------------------------------------------------ Mass

    static int widthFor(int titleWidth) {
        return Math.max(GRID, titleWidth) + PAD * 2;
    }

    static int heightFor() {
        return PAD + LINE + GAP + GRID + GAP + LINE + PAD;
    }

    static int gridTop() {
        return PAD + LINE + GAP;
    }

    /** Die linke Kante des Rasters im Kasten: mittig, falls die Ueberschrift breiter sein sollte als das Raster */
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

    // ------------------------------------------------------------------ Klick und Zeiger

    /**
     * Rein: Der Plot unter einem Punkt des Kastens, oder -1 ausserhalb des Rasters. Die Felder liegen ohne Luecke nebeneinander.
     *
     * @param localX    der Abstand vom linken Rand des Kastens, in seinen Massen (ohne die Skalierung)
     * @param localY    der Abstand von seiner Oberkante
     * @param gridLeft  die linke Kante des Rasters im Kasten ({@link #gridLeft})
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

    /** Der Plot unter einem Punkt des Kastens (mit der Schrift der Ueberschrift fuer die Lage des Rasters), oder -1 */
    int plotAt(Font font, double localX, double localY) {
        measure(font);
        return plotAt(localX, localY, gridLeft(titleWidth));
    }

    /** Der Plot unter dem Zeiger - nur bei offenem Inventar, denn nur dort gilt ein Klick; sonst -1 */
    private int hoveredPlot(Font font) {
        if (!NearbyOverlay.interactive() || HudEditorScreen.isOpen()) return -1;
        Minecraft client = Minecraft.getInstance();
        if (client.getWindow() == null) return -1;
        SafariHud.Panel panel = SafariHud.Panel.GARDEN_PLOTS;
        float scale = panel.scale();
        if (scale <= 0) return -1;
        double mouseX = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / client.getWindow().getScreenWidth();
        double mouseY = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / client.getWindow().getScreenHeight();
        return plotAt(font, (mouseX - SafariHud.originX(panel)) / scale, (mouseY - SafariHud.originY(panel)) / scale);
    }

    // ------------------------------------------------------------------ Zustand

    /**
     * Rein: Die beiden Rahmen eines Felds, aussen und innen (0: keiner). Befallen rot, hier gruen; beides: rot aussen, gruen innen - so bleibt auch der Plot, auf dem man
     * steht und der befallen ist, als beides zu erkennen.
     */
    static int[] frame(boolean infested, boolean here) {
        if (infested && here) return new int[] {HudColours.RED, HudColours.GREEN};
        if (infested) return new int[] {HudColours.RED, HudColours.RED};
        if (here) return new int[] {HudColours.GREEN, HudColours.GREEN};
        return new int[] {0, 0};
    }

    /** Rein: Der Grund eines Felds: unter dem Zeiger hell, sonst nach Zustand getoent (befallen vor hier) */
    static int background(boolean hovered, boolean infested, boolean here) {
        if (hovered) return SLOT_HOVER;
        if (infested) return SLOT_INFESTED;
        if (here) return SLOT_CURRENT;
        return SLOT_BACKGROUND;
    }

    /**
     * Rein: Die Zeile unter dem Raster. Zeigt man auf ein Feld, steht seine Nummer da (die Scheune als "Barn", ein befallener Plot mit "infested"); sonst, wenn Plots befallen
     * sind, wie viele; sonst - solange noch kein Symbol bekannt ist - der Hinweis, wie man die Symbole holt; sonst nichts.
     *
     * @param hovered         der Plot unter dem Zeiger, oder -1
     * @param hoveredInfested ob dieser Plot befallen ist
     * @param infestedCount   wie viele Plots befallen sind
     * @param anyIcon         ob irgendein Symbol bekannt ist
     */
    static String caption(int hovered, boolean hoveredInfested, int infestedCount, boolean anyIcon) {
        if (hovered >= 0) {
            return "§7" + (hovered == PlotGrid.BARN ? "Barn" : "Plot " + hovered) + (hoveredInfested ? " §c(infested)" : "");
        }
        if (infestedCount > 0) return "§c" + infestedCount + " infested";
        if (!anyIcon) return "§8Open Configure Plots for icons";
        return "";
    }

    // ------------------------------------------------------------------ Zeichnen

    /** Deckkraft nur auf den Grund des Kastens, wie bei den anderen Kaesten (die Schrift bleibt voll deckend) */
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
        // Kein Symbol bekannt: die Nummer in der Farbe des Zustands (wie die Karte vorher, als Text)
        graphics.text(font, numberText[plot], x + (CELL - numberWidth[plot]) / 2, y + (CELL - font.lineHeight) / 2 + 1, HudColours.WHITE, true);
    }

    /** Ein Rahmen von einem Punkt Staerke: ein Quadrat der Kantenlaenge {@code size}, dessen Rand gezeichnet wird */
    private static void ring(GuiGraphicsExtractor graphics, int x, int y, int size, int colour) {
        graphics.fill(x, y, x + size, y + 1, colour);
        graphics.fill(x, y + size - 1, x + size, y + size, colour);
        graphics.fill(x, y + 1, x + 1, y + size - 1, colour);
        graphics.fill(x + size - 1, y + 1, x + size, y + size - 1, colour);
    }
}
