package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.ChestValue;
import com.shokiteufel.shokimod.handler.SackValue;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.List;

/**
 * The panel for Chest value: to the left of the open page of an Ender Chest (or a backpack) the most valuable items, below them the sum of this one page (see
 * {@link ChestValue}).
 *
 * <p>User request (3.12.): "when you have an ender chest open, you should see the total value of the chest, such that only the active chest page is shown, on the left side of the
 * chest overlay". The lines are those of Sack value ({@link SackValueHud#entries}); above them is which page is meant ("Ender Chest (3/9)"). There is no button in the
 * headline: the value of an item comes from the calculator of Estimated Item Value, whose price type is set there.
 *
 * <p>A feature of its own, not one of the 26.3 migration. Depending on the "Position" setting, it sits closely to the left of the window (right edge of the panel at the left edge of the window, top at
 * its top edge), no matter how large the GUI is, or where you placed it in the HUD editor ({@code /shoki hud}). In the HUD editor it is always there, with an example.
 */
public final class ChestValueHud {

    private static final String TITLE = "Chest value";
    /** This is the size of the ordinary window of a chest: 176 pixels wide, 222 high with six rows; the chest's slots lie inside it */
    private static final int WINDOW_WIDTH = 176;
    private static final int WINDOW_HEIGHT = 222;
    /** This far a slot may lie beyond the edge without it mattering */
    private static final int SLACK = 8;

    /** For a panel that would leave the screen: it gets smaller down to this part of its size, past that it moves to the left */
    private static final float SMALLEST_ON_SCREEN = 0.7f;

    private ChestValueHud() {
    }

    /**
     * Pure: keeps the panel inside the right edge of the screen - the long item names would otherwise run out of the picture.
     *
     * @param wide the width of the panel at size 1
     */
    static WindowRoom.Spot onScreen(WindowRoom.Spot own, float wide, int screenWidth) {
        float room = screenWidth - ShopValueHud.MARGIN - own.x();
        if (wide <= 0 || wide * own.scale() <= room) return own;
        float scale = Math.max(room / wide, own.scale() * SMALLEST_ON_SCREEN);
        float x = Math.min(own.x(), screenWidth - ShopValueHud.MARGIN - wide * scale);
        return new WindowRoom.Spot((float) Math.floor(Math.max(ShopValueHud.MARGIN, x)), own.y(), scale);
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.sacks.chestValue.enabled) return false;
        return ChestValue.active() || HudEditorScreen.isOpen();
    }

    /** The example in the HUD editor */
    static SackValue.Result sample() {
        SackValue.Stack sword = new SackValue.Stack(10, "Hyperion", "§6", 1, List.of());
        SackValue.Stack bows = new SackValue.Stack(11, "Terminator", "§6", 1, List.of());
        SackValue.Stack books = new SackValue.Stack(12, "Wither Shield", "§6", 2, List.of());
        return new SackValue.Result(List.of(
                new SackValue.Row(sword, 880_000_000.0, 880_000_000L),
                new SackValue.Row(bows, 350_000_000.0, 350_000_000L),
                new SackValue.Row(books, 24_000_000.0, 48_000_000L)), 1_278_000_000L, 0, 3);
    }

    public static HudPanel build() {
        SackValue.Result result = ChestValue.result();
        String page = ChestValue.pageTitle();
        boolean editor = HudEditorScreen.isOpen();
        if (result == null) {
            if (!editor) return new HudPanel();
            result = sample();
            page = "Ender Chest (3/9)";
        }
        HudPanel panel = new HudPanel();
        panel.title(TITLE, HudColours.AQUA);
        if (!page.isEmpty()) panel.line(page, HudColours.GRAY);
        boolean loading = !editor && !ItemValue.BAZAAR.ready();
        for (SackValueHud.Entry entry : SackValueHud.entries(result, loading)) {
            if (entry.value().isEmpty()) panel.line(entry.label(), HudColours.GRAY);
            else panel.pair(entry.label(), entry.value(), HudColours.WHITE, entry.valueColour()).boldValue();
        }
        return panel;
    }

    // ------------------------------------------------------------------ Position

    /**
     * Pure: does a slot (position in the window) lie outside of what an ordinary chest window has? A storage overview that spreads the pages of an ender chest across the whole
     * screen (Skysoft, Skyblocker) pushes the slots far out - to far outside the screen when a slot is not currently shown.
     */
    static boolean slotOutside(int x, int y) {
        return x < -SLACK || x > WINDOW_WIDTH + SLACK || y < -SLACK || y > WINDOW_HEIGHT + SLACK;
    }

    /**
     * Has an overview moved the slots of this window? Then the edge of the window (176 pixels in the middle) is not that of the overview: the panel would sit in the middle of it
     * and get lost. It then sits at the left edge of the screen. No particular mod is asked for - only the slots of the chest itself, not those of the inventory.
     */
    private static boolean rearranged(AbstractContainerScreen<?> window) {
        // An overview that draws instead of the window without moving its slots (NoammAddons): the window's edge means nothing there either
        if (NearbyOverlay.behindOverlay(window) || NearbyOverlay.fillsScreen(window)) return true;
        for (Slot slot : window.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            if (slotOutside(slot.x, slot.y)) return true;
        }
        return false;
    }

    /** The window next to which the panel sits, or null if the set position applies (setting, HUD editor, no page open) */
    private static AbstractContainerScreen<?> windowToAnchor() {
        if (ModConfig.INSTANCE.inventory.sacks.chestValue.position != ModConfig.ShopValuePosition.LEFT_OF_WINDOW || HudEditorScreen.isOpen()) return null;
        Screen screen = Minecraft.getInstance().gui.screen();
        return screen instanceof AbstractContainerScreen<?> container && ChestValue.active() ? container : null;
    }

    /**
     * The size at which the panel is drawn: the chosen one; if it sits next to the window and is too wide for the space to the left of it, smaller - this way it never lies on the
     * window. The same calculation as for NPC Shop Values ({@link ShopValueHud#fitted}).
     */
    public static float effectiveScale(SafariHud.Panel panel) {
        float chosen = panel.scale();
        AbstractContainerScreen<?> window = windowToAnchor();
        // At the left edge of the screen (next to an overview) the chosen size applies: the mod does not know how wide the overview is
        if (window == null || rearranged(window)) return chosen;
        int natural = Math.round(panel.build().width(Minecraft.getInstance().font) * chosen);
        int room = ((AbstractContainerScreenAccessor) window).shokimod$leftPos() - ShopValueHud.GAP - ShopValueHud.MARGIN;
        return ShopValueHud.fitted(chosen, natural, room);
    }

    /** The left edge of the panel next to the window, or null if the set position applies */
    public static Integer anchoredX(SafariHud.Panel panel) {
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return null;
        // An overview has moved the slots: the panel sits at the left edge of the screen, not at the edge of the window in the middle
        if (rearranged(window)) return ShopValueHud.MARGIN;
        int width = Math.round(panel.build().width(Minecraft.getInstance().font) * effectiveScale(panel));
        return Math.max(ShopValueHud.MARGIN, ((AbstractContainerScreenAccessor) window).shokimod$leftPos() - width - ShopValueHud.GAP);
    }

    /** The top edge of the panel next to the window (equal to that of the window), or null if the set position applies */
    public static Integer anchoredY() {
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return null;
        return Math.max(ShopValueHud.MARGIN, ((AbstractContainerScreenAccessor) window).shokimod$topPos());
    }
}
