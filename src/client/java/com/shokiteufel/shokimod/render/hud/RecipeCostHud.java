package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.ItemSearch;
import com.shokiteufel.shokimod.handler.RecipeCost;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.BuyOrderPrice;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.ArrayList;
import java.util.List;

/**
 * The panel for Recipe cost: above the recipe window the costs of the ingredients, one line per ingredient, the total at the bottom (see {@link RecipeCost}).
 *
 * <p>The user's request (28.11.): "above the craft window an extra window that shows the craft costs, with a small settings button like with the trackers, where
 * you can set Insta Buy or Buy Order - for all crafts". The button is the underlined price type in the heading, like the underlined period in the Profit
 * Tracker: one click switches between Insta Buy and Buy Order ({@link ModConfig.RecipeCostMode#other()}); the choice is also in the settings.
 *
 * <p>A feature of its own, not one of the 26.3 migration. It stands - depending on the "Position" setting - close above the window, in the middle; if there is too little space above it (a tall
 * recipe with a large GUI), it becomes smaller, down to {@link #MIN_ABOVE} of the chosen size, and if it still does not fit then, it stands to the left of the window (like NPC Shop
 * Values). Or where it was placed in the HUD editor ({@code /shoki hud}). In the HUD editor it is always there, with an example.
 */
public final class RecipeCostHud {

    /** The distance between the panel and the upper edge of the window */
    private static final int GAP_ABOVE = 4;
    /** To the left of the window there are often buttons of other mods; the same distance as with NPC Shop Values */
    private static final int GAP_LEFT = 42;
    private static final int MARGIN = 2;
    /** The width of a window with six rows (the same for every chest window) */
    static final int WINDOW_WIDTH = 176;
    /** The panel above the window does not become smaller than this share of the chosen size - the text could no longer be read */
    static final float MIN_ABOVE = 0.6f;
    /** To the left of the window it goes down to this, like NPC Shop Values */
    static final float MIN_LEFT = 0.35f;

    private static final String TITLE = "Craft cost";
    /** Two spaces between the title and the button; the click measures exactly this text */
    private static final String TITLE_GAP = "  ";

    private RecipeCostHud() {
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.enabled) return false;
        return RecipeCost.active() || HudEditorScreen.isOpen();
    }

    // ------------------------------------------------------------------ Lines

    /** A line of the panel: on the left amount and name (with colour code), on the right the price, in this colour */
    record Entry(String label, String value, int valueColour) {
    }

    /** The lines below the heading, pure: one per ingredient, then the total (and for a recipe with several results the price per piece) */
    static List<Entry> entries(RecipeCost.Cost cost, boolean loading) {
        List<Entry> out = new ArrayList<>(cost.lines().size() + 3);
        for (RecipeCost.Line line : cost.lines()) {
            out.add(new Entry(labelOf(line.ingredient()), line.priced() ? ItemValue.format(line.total()) + noteOf(line.via()) : "?", line.priced() ? HudColours.GOLD : HudColours.RED));
        }
        // A total with a question mark: a price is missing, so the number is too small - that has to be stated
        String total = ItemValue.format(cost.total()) + (cost.complete() ? "" : "+?");
        out.add(new Entry("Total:", total, cost.complete() ? HudColours.GOLD : HudColours.YELLOW));
        if (cost.yield() > 1) {
            out.add(new Entry("Per item (x" + cost.yield() + "):", ItemValue.format(cost.perItem()) + (cost.complete() ? "" : "+?"), cost.complete() ? HudColours.GOLD : HudColours.YELLOW));
        }
        if (loading) out.add(new Entry("Loading prices...", "", HudColours.GRAY));
        return out;
    }

    /** Where the price comes from, if not from the chosen price type: the buy order would not be filled (see {@link BuyOrderPrice}) - that has to stand next to the number */
    static String noteOf(BuyOrderPrice.Via via) {
        return switch (via) {
            case CRAFT -> " §7(craft)";
            case OFFER -> " §7(instant)";
            case MARKET -> "";
        };
    }

    /** Amount and name of an ingredient, as they stand on the left in its line: the amount grey, the name in its colour. The click on this text searches for the ingredient ({@link ItemSearch}) */
    static String labelOf(RecipeCost.Ingredient ingredient) {
        return "§7" + ingredient.count() + "x §r" + ingredient.colour() + ingredient.name();
    }

    /** The heading: "Craft cost" and after it the price type, underlined, because you can click it */
    static String titleText(ModConfig.RecipeCostMode mode) {
        return TITLE + TITLE_GAP + "§n" + mode + "§r";
    }

    /** The example in the HUD editor */
    static RecipeCost.Cost sample() {
        RecipeCost.Ingredient ice = new RecipeCost.Ingredient("ENCHANTED_ICE", "Enchanted Ice", "§a", 16);
        RecipeCost.Ingredient wood = new RecipeCost.Ingredient("ENCHANTED_OAK_LOG", "Enchanted Oak Wood", "§a", 4);
        RecipeCost.Ingredient mixin = new RecipeCost.Ingredient("EXAMPLE", "Rare Ingredient", "§9", 1);
        return new RecipeCost.Cost(List.of(
                new RecipeCost.Line(ice, 2_000, 32_000),
                new RecipeCost.Line(wood, 1_500, 6_000),
                new RecipeCost.Line(mixin, 0, 0)), 38_000, false, 1);
    }

    public static HudPanel build() {
        ModConfig.RecipeCostCategory cfg = ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost;
        RecipeCost.Cost cost = RecipeCost.cost();
        boolean editor = HudEditorScreen.isOpen();
        if (cost == null) {
            if (!editor) return new HudPanel();
            cost = sample();
        }
        HudPanel panel = new HudPanel();
        panel.title(titleText(cfg.mode), HudColours.AQUA);
        // For the recipe window the state of the Bazaar is decisive; as long as it is not loaded, the question marks do not stand for "no price"
        boolean loading = !editor && !ItemValue.BAZAAR.ready();
        for (Entry entry : entries(cost, loading)) {
            if (entry.value().isEmpty()) panel.line(entry.label(), HudColours.GRAY);
            else panel.pair(entry.label(), entry.value(), HudColours.WHITE, entry.valueColour()).boldValue();
        }
        return panel;
    }

    // ------------------------------------------------------------------ Button

    /**
     * Pure: is the click on the price type in the heading? {@code localX} is the distance from the left edge of the text in the dimensions of the panel (without the scaling
     * and without the margin); {@code titleWidth} the width of "Craft cost" including spacing, {@code labelWidth} that of the price type.
     */
    static boolean onButton(double localX, int titleWidth, int labelWidth) {
        return localX >= titleWidth && localX < titleWidth + labelWidth;
    }

    /**
     * Pure: which ingredient is in this line of the panel? Line 0 is the heading, after it comes one line per ingredient (the lines of the total are behind them); returns the
     * number of the ingredient, or -1 where there is none.
     */
    static int ingredientRow(int row, int lineCount) {
        return row >= 1 && row <= lineCount ? row - 1 : -1;
    }

    /** Pure: is the click on the name of the ingredient (amount and name, the text on the left in the line)? The price on the right and the empty space in between do not count */
    static boolean onName(double localX, int labelWidth) {
        return localX >= 0 && localX < labelWidth;
    }

    /**
     * A click: if it is on the button in the heading, the price type switches; if it is on the name of an ingredient, it is searched for - in the Bazaar if that carries it, otherwise
     * in the Auction House ({@link ItemSearch}). In both cases the click is consumed. Otherwise it stays with the window - the panel swallows no click that is not on its
     * button or a name (it does lie over the window, but not on its slots).
     */
    public static boolean handleClick(double mouseX, double mouseY) {
        SafariHud.Panel panel = SafariHud.Panel.RECIPE_COST;
        if (HudEditorScreen.isOpen() || !panel.visible() || !panel.showsHere() || !panel.showsNow()) return false;
        Minecraft client = Minecraft.getInstance();
        HudPanel content = panel.build();
        float scale = SafariHud.scaleNow(panel, effectiveScale(panel));
        int left = SafariHud.originX(panel);
        int row = content.rowAt(client.font, left, SafariHud.originY(panel), scale, mouseX, mouseY);
        if (row < 0 || scale <= 0) return false;

        double localX = (mouseX - left) / scale - HudPanel.padding();
        Font font = client.font;
        if (row == 0) {
            ModConfig.RecipeCostCategory cfg = ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost;
            if (!onButton(localX, font.width(TITLE + TITLE_GAP), font.width(cfg.mode.toString()))) return false;
            cfg.mode = cfg.mode.other();
            ModConfig.INSTANCE.saveNow();
            SafariHud.invalidate(panel);
            return true;
        }

        RecipeCost.Cost cost = RecipeCost.cost();
        if (cost == null) return false;
        int index = ingredientRow(row, cost.lines().size());
        if (index < 0) return false;
        RecipeCost.Ingredient ingredient = cost.lines().get(index).ingredient();
        if (!onName(localX, font.width(labelOf(ingredient)))) return false;
        // The click is consumed even if the search does not start (the Bazaar list is still loading: then there is a line in chat)
        ItemSearch.start(ingredient.id(), ingredient.name());
        return true;
    }

    // ------------------------------------------------------------------ Placement

    /** Where the panel stands: top left, and with which size */
    record Placement(int x, int y, float scale) {
    }

    /**
     * Pure: where the panel stands above (or next to) the window.
     *
     * <p>First above the window, in the middle: if it does not fit in height (space between the screen edge and the upper edge of the window), it becomes as much smaller as needed for
     * it to fit - but not below {@link #MIN_ABOVE} of the chosen size. If that is not enough either, it stands to the left of the window (distance {@link #GAP_LEFT}), there as
     * small as necessary, down to {@link #MIN_LEFT}, level with the upper edge of the window. Never larger than chosen.
     *
     * @param leftPos      left edge of the window
     * @param topPos       upper edge of the window
     * @param windowWidth  width of the window
     * @param screenWidth  width of the screen in GUI points
     * @param naturalWidth width of the panel in the chosen size
     * @param naturalHeight height of the panel in the chosen size
     * @param chosen       the chosen size
     */
    static Placement place(int leftPos, int topPos, int windowWidth, int screenWidth, int naturalWidth, int naturalHeight, float chosen) {
        int roomAbove = topPos - GAP_ABOVE - MARGIN;
        float aboveScale = naturalHeight <= 0 || naturalHeight <= roomAbove ? chosen : chosen * Math.max(roomAbove, 0) / naturalHeight;
        if (roomAbove > 0 && aboveScale >= Math.min(chosen, MIN_ABOVE) - 1.0e-4f) {
            float factor = chosen <= 0 ? 1.0f : aboveScale / chosen;
            int width = Math.round(naturalWidth * factor);
            int height = Math.round(naturalHeight * factor);
            int x = leftPos + (windowWidth - width) / 2;
            x = Math.max(MARGIN, Math.min(x, screenWidth - width - MARGIN));
            return new Placement(x, Math.max(MARGIN, topPos - GAP_ABOVE - height), aboveScale);
        }
        int roomLeft = leftPos - GAP_LEFT - MARGIN;
        float leftScale = naturalWidth <= 0 || naturalWidth <= roomLeft ? chosen : Math.max(Math.min(chosen, MIN_LEFT), chosen * Math.max(roomLeft, 0) / naturalWidth);
        float factor = chosen <= 0 ? 1.0f : leftScale / chosen;
        int width = Math.round(naturalWidth * factor);
        return new Placement(Math.max(MARGIN, leftPos - width - GAP_LEFT), Math.max(MARGIN, topPos), leftScale);
    }

    /** The placement above the open window, or null if the set position applies (setting, HUD editor, no recipe window) */
    private static Placement placement(SafariHud.Panel panel) {
        if (ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.position != ModConfig.RecipeCostPosition.ABOVE_WINDOW || HudEditorScreen.isOpen()) return null;
        Minecraft client = Minecraft.getInstance();
        Screen screen = client.gui.screen();
        if (!(screen instanceof AbstractContainerScreen<?> window) || !RecipeCost.active() || client.getWindow() == null) return null;
        HudPanel content = panel.build();
        float chosen = panel.scale();
        int width = Math.round(content.width(client.font) * chosen);
        int height = Math.round(content.height() * chosen);
        AbstractContainerScreenAccessor accessor = (AbstractContainerScreenAccessor) window;
        return place(accessor.shokimod$leftPos(), accessor.shokimod$topPos(), WINDOW_WIDTH, client.getWindow().getGuiScaledWidth(), width, height, chosen);
    }

    /** The size in which the panel is drawn: the chosen one, or - above/next to the window - the one with which it fits */
    public static float effectiveScale(SafariHud.Panel panel) {
        Placement placed = placement(panel);
        return placed == null ? panel.scale() : placed.scale();
    }

    /** The left edge of the panel above the window, or null if the set position applies */
    public static Integer anchoredX(SafariHud.Panel panel) {
        Placement placed = placement(panel);
        return placed == null ? null : placed.x();
    }

    /** The upper edge of the panel above the window, or null if the set position applies */
    public static Integer anchoredY(SafariHud.Panel panel) {
        Placement placed = placement(panel);
        return placed == null ? null : placed.y();
    }
}
