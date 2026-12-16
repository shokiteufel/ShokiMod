package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.HuntingBoxValue;
import com.shokiteufel.shokimod.handler.SackValue;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.render.hud.SackValueHud.Entry;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.ArrayList;
import java.util.List;

/**
 * The panel for Hunting Box value: to the left of the Hunting Box window every shard of the page, the most valuable at the top, below that the total of the page and that of the pages read together
 * (see {@link HuntingBoxValue}).
 *
 * <p>The user's request (28.11.): "to the left of the window a Hunting Box Value of the page, this time of all shards, and a Total Price with a button for Insta Sell or Sell Order, and
 * again a glow when you point over the shard in the display". It is the panel of Sack value ({@link SackValueHud}) - the same button in the heading (the underlined
 * price type, one click switches), the same lighting up -, with two differences: the list is not shortened, and because a page has up to thirty shards, the panel is drawn smaller not only for lists
 * that are too wide but also for those that are too tall, until it fits next to the window and on the screen.
 *
 * <p>A feature of its own, not one of the 26.3 migration. It stands - depending on the "Position" setting - close to the left of the window (right edge of the panel at the left edge of the window, at the top level with
 * the upper edge) or where it was placed in the HUD editor ({@code /shoki hud}). In the HUD editor it is always there, with an example.
 */
public final class HuntingBoxValueHud {

    private static final String TITLE = "Hunting Box value";
    /** Two spaces between the title and the button; the click measures exactly this text */
    private static final String TITLE_GAP = "  ";

    private HuntingBoxValueHud() {
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.enabled) return false;
        return HuntingBoxValue.active() || HudEditorScreen.isOpen();
    }

    // ------------------------------------------------------------------ Lines

    /** The heading: "Hunting Box value" and after it the price type, underlined, because you can click it */
    static String titleText(ModConfig.SackValueMode mode) {
        return TITLE + TITLE_GAP + "§n" + mode + "§r";
    }

    /**
     * The lines below the heading, pure: one per shard of the page (with its slot in the box), then the total of the page; if the box has several pages, after that the total of all pages read
     * and - as long as some are missing - the hint to keep flipping. Shards without a price are not in the totals; this is stated, otherwise a number that is too small passes for the whole.
     */
    static List<Entry> entries(HuntingBoxValue.Report report, boolean loading) {
        SackValue.Result page = report.page();
        List<Entry> out = new ArrayList<>(page.rows().size() + 6);
        for (SackValue.Row row : page.rows()) {
            out.add(new Entry(SackValueHud.labelOf(row), ItemValue.format(row.value()), HudColours.GOLD, row.stack().slot()));
        }
        if (page.stored() == 0) out.add(new Entry("No shards on this page", "", HudColours.GRAY, -1));
        boolean pageOpen = page.unpriced() > 0;
        out.add(new Entry("Page total:", ItemValue.format(page.total()) + (pageOpen ? "+?" : ""), pageOpen ? HudColours.YELLOW : HudColours.GOLD, -1));
        if (pageOpen) out.add(new Entry(page.unpriced() + " without a price", "", HudColours.GRAY, -1));

        if (report.pagesTotal() > 1) {
            boolean allOpen = report.allUnpriced() > 0;
            out.add(new Entry("All read pages (" + report.pagesRead() + "/" + report.pagesTotal() + "):",
                    ItemValue.format(report.allTotal()) + (allOpen ? "+?" : ""), allOpen ? HudColours.YELLOW : HudColours.GOLD, -1));
            if (report.pagesRead() < report.pagesTotal()) out.add(new Entry("page on to read the rest", "", HudColours.GRAY, -1));
        }
        // As long as the Bazaar is not loaded, "no price" does not stand for "no price"
        if (loading) out.add(new Entry("Loading prices...", "", HudColours.GRAY, -1));
        return out;
    }

    /** The example in the HUD editor */
    static HuntingBoxValue.Report sample() {
        SackValue.Stack strongarm = new SackValue.Stack(10, "Strongarm", "§f", 567, List.of());
        SackValue.Stack ghost = new SackValue.Stack(11, "Ghost", "§a", 120, List.of());
        SackValue.Stack sprawl = new SackValue.Stack(12, "Sprawl", "§9", 35, List.of());
        SackValue.Result page = new SackValue.Result(List.of(
                new SackValue.Row(strongarm, 1_500.0, 850_500),
                new SackValue.Row(ghost, 900.0, 108_000),
                new SackValue.Row(sprawl, 700.0, 24_500)), 983_000, 0, 3);
        return new HuntingBoxValue.Report(page, 2_400_000, 0, 3, 5);
    }

    /** The slots for the lines of the panel as it was last built (index 0 is the heading) - through them the pointer finds its shard */
    private static volatile List<Integer> slotAt = List.of();

    public static HudPanel build() {
        ModConfig.HuntingBoxValueCategory cfg = ModConfig.INSTANCE.inventory.sacks.huntingBoxValue;
        HuntingBoxValue.Report report = HuntingBoxValue.report();
        boolean editor = HudEditorScreen.isOpen();
        if (report == null) {
            if (!editor) {
                slotAt = List.of();
                return new HudPanel();
            }
            report = sample();
        }
        HudPanel panel = new HudPanel();
        panel.title(titleText(cfg.mode), HudColours.AQUA);
        List<Integer> slots = new ArrayList<>(report.page().rows().size() + 6);
        slots.add(-1);
        boolean loading = !editor && !ItemValue.BAZAAR.ready();
        for (Entry entry : entries(report, loading)) {
            if (entry.value().isEmpty()) panel.line(entry.label(), HudColours.GRAY);
            else panel.pair(entry.label(), entry.value(), HudColours.WHITE, entry.valueColour()).boldValue();
            slots.add(entry.slot());
        }
        slotAt = slots;
        return panel;
    }

    // ------------------------------------------------------------------ Button

    /**
     * A click: if it is on the price type in the heading, it switches between Insta Sell and Sell Order, and the click is consumed. Otherwise it stays with the window - the panel
     * stands next to the box and swallows no click that is not on its button.
     */
    public static boolean handleClick(double mouseX, double mouseY) {
        SafariHud.Panel panel = SafariHud.Panel.HUNTING_BOX_VALUE;
        if (HudEditorScreen.isOpen() || !panel.visible() || !panel.showsHere() || !panel.showsNow() || !HuntingBoxValue.active()) return false;
        Minecraft client = Minecraft.getInstance();
        HudPanel content = panel.build();
        float scale = SafariHud.scaleNow(panel, effectiveScale(panel));
        int left = SafariHud.originX(panel);
        int row = content.rowAt(client.font, left, SafariHud.originY(panel), scale, mouseX, mouseY);
        if (row != 0 || scale <= 0) return false;

        double localX = (mouseX - left) / scale - HudPanel.padding();
        Font font = client.font;
        ModConfig.HuntingBoxValueCategory cfg = ModConfig.INSTANCE.inventory.sacks.huntingBoxValue;
        if (!RecipeCostHud.onButton(localX, font.width(TITLE + TITLE_GAP), font.width(cfg.mode.toString()))) return false;
        cfg.mode = cfg.mode.other();
        ModConfig.INSTANCE.saveNow();
        SafariHud.invalidate(panel);
        return true;
    }

    // ------------------------------------------------------------------ Pointer

    /**
     * Called in every frame (after drawing the panels): if the pointer is on the line of a shard, {@link HuntingBoxValue} remembers which slot it has; in the next frame
     * it lights up in the box. A delay of one frame is not visible. Without the Hunting Box the call costs one query.
     */
    public static void updateHover() {
        if (!HuntingBoxValue.active()) {
            HuntingBoxValue.setHoverSlot(-1);
            return;
        }
        Minecraft client = Minecraft.getInstance();
        SafariHud.Panel panel = SafariHud.Panel.HUNTING_BOX_VALUE;
        if (client.gui.screen() == null || client.getWindow() == null || !panel.visible() || !panel.showsHere() || !panel.showsNow()) {
            HuntingBoxValue.setHoverSlot(-1);
            return;
        }
        double mouseX = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / client.getWindow().getScreenWidth();
        double mouseY = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / client.getWindow().getScreenHeight();
        HudPanel content = panel.build();
        int row = content.rowAt(client.font, SafariHud.originX(panel), SafariHud.originY(panel), SafariHud.scaleNow(panel, effectiveScale(panel)), mouseX, mouseY);
        List<Integer> slots = slotAt;
        HuntingBoxValue.setHoverSlot(row >= 0 && row < slots.size() ? slots.get(row) : -1);
    }

    // ------------------------------------------------------------------ Placement

    /** The window next to which the panel stands, or null if the set position applies (setting, HUD editor, no Hunting Box open) */
    private static AbstractContainerScreen<?> windowToAnchor() {
        if (ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.position != ModConfig.ShopValuePosition.LEFT_OF_WINDOW || HudEditorScreen.isOpen()) return null;
        Screen screen = Minecraft.getInstance().gui.screen();
        return screen instanceof AbstractContainerScreen<?> container && HuntingBoxValue.active() ? container : null;
    }

    /**
     * Pure: the size of the panel at {@code naturalWidth} points of width and {@code naturalHeight} of height (with the chosen size) and {@code roomWidth} points of space to the left of the
     * window and {@code roomHeight} points below its upper edge: the smaller of the two sizes with which it fits in width and height ({@link ShopValueHud#fitted}), never
     * larger than chosen.
     */
    static float fitted(float chosen, int naturalWidth, int naturalHeight, int roomWidth, int roomHeight) {
        return Math.min(ShopValueHud.fitted(chosen, naturalWidth, roomWidth), ShopValueHud.fitted(chosen, naturalHeight, roomHeight));
    }

    /**
     * The size in which the panel is drawn: the chosen one; if it stands next to the window and is too wide for the space to the left of it or too tall for the screen (a full page
     * has up to thirty lines), smaller - this way it never lies on the window and never extends beyond the edge.
     */
    public static float effectiveScale(SafariHud.Panel panel) {
        float chosen = panel.scale();
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return chosen;
        Minecraft client = Minecraft.getInstance();
        HudPanel content = panel.build();
        int naturalWidth = Math.round(content.width(client.font) * chosen);
        int naturalHeight = Math.round(content.height() * chosen);
        AbstractContainerScreenAccessor accessor = (AbstractContainerScreenAccessor) window;
        int roomWidth = accessor.shokimod$leftPos() - ShopValueHud.GAP - ShopValueHud.MARGIN;
        int roomHeight = client.getWindow().getGuiScaledHeight() - Math.max(ShopValueHud.MARGIN, accessor.shokimod$topPos()) - ShopValueHud.MARGIN;
        return fitted(chosen, naturalWidth, naturalHeight, roomWidth, roomHeight);
    }

    /** The left edge of the panel next to the window, or null if the set position applies */
    public static Integer anchoredX(SafariHud.Panel panel) {
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return null;
        int width = Math.round(panel.build().width(Minecraft.getInstance().font) * effectiveScale(panel));
        return Math.max(ShopValueHud.MARGIN, ((AbstractContainerScreenAccessor) window).shokimod$leftPos() - width - ShopValueHud.GAP);
    }

    /** The upper edge of the panel next to the window (the same as that of the window), or null if the set position applies */
    public static Integer anchoredY() {
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return null;
        return Math.max(ShopValueHud.MARGIN, ((AbstractContainerScreenAccessor) window).shokimod$topPos());
    }
}
