package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.SackValue;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The panel for Sack value: to the left of the window of a sack the most valuable items, below them the total (see {@link SackValue}).
 *
 * <p>The user's request (28.11.): "on the left side a list with the items that are in the sack, from expensive to cheaper (Top 10), with a button where you set Insta Sell
 * or Sell Order, below that Total Value; hovering over an item should make it light up in the sack". The button is the underlined price type in the heading, as with Recipe
 * cost and the Profit Tracker: one click switches between Insta Sell and Sell Order ({@link ModConfig.SackValueMode#other()}); the choice is also in the settings.
 * If the pointer points at the line of an item, it lights up in the sack ({@link #updateHover}).
 *
 * <p>A feature of its own, not one of the 26.3 migration. It stands - depending on the "Position" setting - close to the left of the window (right edge of the panel at the left edge of the
 * window, at the top level with the upper edge), no matter how large the GUI is, or where it was placed in the HUD editor ({@code /shoki hud}). In the HUD editor it is always there, with
 * an example, so that it can be placed.
 */
public final class SackValueHud {

    private static final String TITLE = "Sack value";
    /** Two spaces between the title and the button; the click measures exactly this text */
    private static final String TITLE_GAP = "  ";

    private SackValueHud() {
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.sacks.sackValue.enabled) return false;
        return SackValue.active() || HudEditorScreen.isOpen();
    }

    // ------------------------------------------------------------------ Lines

    /** A line of the panel: on the left the label, on the right the value in this colour; {@code slot} is the slot of the item in the sack (-1: none) */
    record Entry(String label, String value, int valueColour, int slot) {
    }

    /** Amount and name of an item, as they stand on the left in its line: the amount grey, the name in its colour */
    static String labelOf(SackValue.Row row) {
        return "§7" + amount(row.stack().amount()) + "x §r" + row.stack().colour() + row.stack().name();
    }

    /** Pure: the amount with thousands separator, as the sack shows it ("31,441") */
    static String amount(long amount) {
        return String.format(Locale.ROOT, "%,d", amount);
    }

    /** The heading: "Sack value" and after it the price type, underlined, because you can click it */
    static String titleText(ModConfig.SackValueMode mode) {
        return TITLE + TITLE_GAP + "§n" + mode + "§r";
    }

    /**
     * The lines below the heading, pure: one per item (with its slot in the sack), then the total; after that, if something is missing, a hint - items without a price are
     * not in the total, that has to be stated, otherwise a number that is too small passes for the whole.
     */
    static List<Entry> entries(SackValue.Result result, boolean loading) {
        List<Entry> out = new ArrayList<>(result.rows().size() + 3);
        for (SackValue.Row row : result.rows()) {
            out.add(new Entry(labelOf(row), ItemValue.format(row.value()), HudColours.GOLD, row.stack().slot()));
        }
        if (result.stored() == 0) out.add(new Entry("Nothing stored", "", HudColours.GRAY, -1));
        out.add(new Entry("Total value:", ItemValue.format(result.total()) + (result.unpriced() > 0 ? "+?" : ""),
                result.unpriced() > 0 ? HudColours.YELLOW : HudColours.GOLD, -1));
        if (result.unpriced() > 0) out.add(new Entry(result.unpriced() + " without a price", "", HudColours.GRAY, -1));
        // As long as the Bazaar is not loaded, "no price" does not stand for "no price"
        if (loading) out.add(new Entry("Loading prices...", "", HudColours.GRAY, -1));
        return out;
    }

    /** The example in the HUD editor */
    static SackValue.Result sample() {
        SackValue.Stack tongue = new SackValue.Stack(10, "Agarimoo Tongue", "§a", 31_441, List.of());
        SackValue.Stack sponge = new SackValue.Stack(11, "Sponge", "§a", 12_800, List.of());
        SackValue.Stack flesh = new SackValue.Stack(12, "Raw Salmon", "§f", 4_096, List.of());
        return new SackValue.Result(List.of(
                new SackValue.Row(tongue, 6.7, 210_655),
                new SackValue.Row(sponge, 4.0, 51_200),
                new SackValue.Row(flesh, 3.0, 12_288)), 274_143, 0, 3);
    }

    /** The slots for the lines of the panel as it was last built (index 0 is the heading) - through them the pointer finds its item */
    private static volatile List<Integer> slotAt = List.of();

    public static HudPanel build() {
        ModConfig.SackValueCategory cfg = ModConfig.INSTANCE.inventory.sacks.sackValue;
        SackValue.Result result = SackValue.result();
        boolean editor = HudEditorScreen.isOpen();
        if (result == null) {
            if (!editor) {
                slotAt = List.of();
                return new HudPanel();
            }
            result = sample();
        }
        HudPanel panel = new HudPanel();
        panel.title(titleText(cfg.mode), HudColours.AQUA);
        List<Integer> slots = new ArrayList<>(result.rows().size() + 4);
        slots.add(-1);
        boolean loading = !editor && !ItemValue.BAZAAR.ready();
        for (Entry entry : entries(result, loading)) {
            if (entry.value().isEmpty()) panel.line(entry.label(), HudColours.GRAY);
            else panel.pair(entry.label(), entry.value(), HudColours.WHITE, entry.valueColour()).boldValue();
            slots.add(entry.slot());
        }
        slotAt = slots;
        return panel;
    }

    // ------------------------------------------------------------------ Button

    /**
     * A click: if it is on the price type in the heading, it switches between Insta Sell and Sell Order, and the click is consumed. Otherwise it stays with the window -
     * the panel stands next to the sack and swallows no click that is not on its button.
     */
    public static boolean handleClick(double mouseX, double mouseY) {
        SafariHud.Panel panel = SafariHud.Panel.SACK_VALUE;
        if (HudEditorScreen.isOpen() || !panel.visible() || !panel.showsHere() || !panel.showsNow() || !SackValue.active()) return false;
        Minecraft client = Minecraft.getInstance();
        HudPanel content = panel.build();
        float scale = SafariHud.scaleNow(panel, effectiveScale(panel));
        int left = SafariHud.originX(panel);
        int row = content.rowAt(client.font, left, SafariHud.originY(panel), scale, mouseX, mouseY);
        if (row != 0 || scale <= 0) return false;

        double localX = (mouseX - left) / scale - HudPanel.padding();
        Font font = client.font;
        ModConfig.SackValueCategory cfg = ModConfig.INSTANCE.inventory.sacks.sackValue;
        if (!RecipeCostHud.onButton(localX, font.width(TITLE + TITLE_GAP), font.width(cfg.mode.toString()))) return false;
        cfg.mode = cfg.mode.other();
        ModConfig.INSTANCE.saveNow();
        SafariHud.invalidate(panel);
        return true;
    }

    // ------------------------------------------------------------------ Pointer

    /**
     * Called in every frame (after drawing the panels): if the pointer is on the line of an item, {@link SackValue} remembers which slot it has; in the next
     * frame it lights up in the sack. A delay of one frame is not visible. Without a sack window the call costs one query.
     */
    public static void updateHover() {
        if (!SackValue.active()) {
            SackValue.setHoverSlot(-1);
            return;
        }
        Minecraft client = Minecraft.getInstance();
        SafariHud.Panel panel = SafariHud.Panel.SACK_VALUE;
        if (client.gui.screen() == null || client.getWindow() == null || !panel.visible() || !panel.showsHere() || !panel.showsNow()) {
            SackValue.setHoverSlot(-1);
            return;
        }
        double mouseX = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / client.getWindow().getScreenWidth();
        double mouseY = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / client.getWindow().getScreenHeight();
        HudPanel content = panel.build();
        int row = content.rowAt(client.font, SafariHud.originX(panel), SafariHud.originY(panel), SafariHud.scaleNow(panel, effectiveScale(panel)), mouseX, mouseY);
        List<Integer> slots = slotAt;
        SackValue.setHoverSlot(row >= 0 && row < slots.size() ? slots.get(row) : -1);
    }

    // ------------------------------------------------------------------ Placement

    /** The window next to which the panel stands, or null if the set position applies (setting, HUD editor, no sack open) */
    private static AbstractContainerScreen<?> windowToAnchor() {
        if (ModConfig.INSTANCE.inventory.sacks.sackValue.position != ModConfig.ShopValuePosition.LEFT_OF_WINDOW || HudEditorScreen.isOpen()) return null;
        Screen screen = Minecraft.getInstance().gui.screen();
        return screen instanceof AbstractContainerScreen<?> container && SackValue.active() ? container : null;
    }

    /**
     * The size in which the panel is drawn: the chosen one; if it stands next to the window and is too wide for the space to the left of it, smaller - this way it never lies on the
     * window. The same calculation as with NPC Shop Values ({@link ShopValueHud#fitted}).
     */
    public static float effectiveScale(SafariHud.Panel panel) {
        float chosen = panel.scale();
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return chosen;
        int natural = Math.round(panel.build().width(Minecraft.getInstance().font) * chosen);
        int room = ((AbstractContainerScreenAccessor) window).shokimod$leftPos() - ShopValueHud.GAP - ShopValueHud.MARGIN;
        return ShopValueHud.fitted(chosen, natural, room);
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
