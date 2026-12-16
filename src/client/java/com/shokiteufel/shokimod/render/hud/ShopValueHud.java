package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.ShopValues;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.ShopValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.ArrayList;
import java.util.List;

/**
 * The box for NPC Shop Values: next to a merchant's window a list per currency, the best items at the top (see {@link ShopValue}, {@link ShopValues}).
 *
 * A feature of its own, not part of the 26.3 migration. Depending on the "Position" setting, it sits either close to the left of the window (right edge of the box at the left edge of the
 * window, at the top level with its top edge), no matter how large the GUI is, or wherever it was placed in the HUD editor ({@code /shoki hud}). In the HUD editor it is always shown,
 * with an example, so that it can be placed.
 */
public final class ShopValueHud {

    /**
     * The distance to the window: at the left edge of a window there are often buttons of other mods (quick access, 32 points wide, a few points away from the window); with
     * a distance of four points they covered the end of the lines and cut off numbers (user's screenshot, Fear Mongerer, 28.11.).
     */
    static final int GAP = 42;
    static final int MARGIN = 2;
    /** The box is not made smaller than this in order to fit it next to the window */
    private static final float MIN_FIT = 0.35f;

    private ShopValueHud() {
    }

    /** Should the box be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.shopValue.enabled) return false;
        return ShopValues.active() || HudEditorScreen.isOpen();
    }

    /** The example in the HUD editor */
    static List<String> sample(boolean bold) {
        ShopValue.Currency copper = ShopValue.Currency.COPPER;
        return List.of(
                ShopValue.heading(copper),
                ShopValue.line(copper, new ShopValue.Row("Mutant Nether Wart", "§9", 1, 1500, 420), 1, bold),
                ShopValue.line(copper, new ShopValue.Row("Enchanted Seeds", "§a", 16, 300, 310), 2, bold),
                ShopValue.line(copper, new ShopValue.Row("Compost", "§a", 1, 120, 95), 3, bold));
    }

    /** The lines of the box and, of the same length, the slot in the window for each (-1: heading, blank line, hint) */
    record Built(List<String> lines, List<Integer> slots) {
    }

    /** The lines for the lists of the open window: per currency a heading and the items, with a blank line in between - with the slot of each item in the window */
    static Built built(List<ShopValue.Section> sections, boolean bold) {
        List<String> out = new ArrayList<>();
        List<Integer> slots = new ArrayList<>();
        for (ShopValue.Section section : sections) {
            if (!out.isEmpty()) {
                out.add("");
                slots.add(-1);
            }
            out.add(ShopValue.heading(section.currency()));
            slots.add(-1);
            if (section.rows().isEmpty()) {
                out.add(ShopValue.NOTHING);
                slots.add(-1);
                continue;
            }
            int rank = 1;
            for (ShopValue.Row row : section.rows()) {
                out.add(ShopValue.line(section.currency(), row, rank++, bold));
                slots.add(row.slot());
            }
        }
        return new Built(out, slots);
    }

    static List<String> lines(List<ShopValue.Section> sections, boolean bold) {
        return built(sections, bold).lines();
    }

    /** The slots for the lines of the box as it was last built - through them the pointer finds its item */
    private static volatile List<Integer> slotAt = List.of();

    public static HudPanel build() {
        boolean bold = HudNumbers.bold();
        List<ShopValue.Section> sections = ShopValues.sections();
        List<String> lines;
        if (!sections.isEmpty()) {
            Built built = built(sections, bold);
            lines = built.lines();
            slotAt = built.slots();
        } else {
            lines = HudEditorScreen.isOpen() ? sample(bold) : List.of();
            slotAt = List.of();
        }
        HudPanel panel = new HudPanel();
        for (String line : lines) {
            if (line.isEmpty()) panel.blank();
            else panel.line(line, HudColours.WHITE);
        }
        return panel;
    }

    // ------------------------------------------------------------------ Pointer

    /**
     * Called in every frame (after the boxes are drawn): if the pointer is on the line of an item, {@link ShopValues} remembers which slot it has; in the next
     * frame it lights up in the window. A delay of one frame is not visible. Without a merchant's window the call costs one query.
     */
    public static void updateHover() {
        if (!ShopValues.active()) {
            ShopValues.setHoverSlot(-1);
            return;
        }
        Minecraft client = Minecraft.getInstance();
        SafariHud.Panel panel = SafariHud.Panel.SHOP_VALUE;
        if (client.gui.screen() == null || client.getWindow() == null || !panel.visible() || !panel.showsHere() || !panel.showsNow()) {
            ShopValues.setHoverSlot(-1);
            return;
        }
        double mouseX = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / client.getWindow().getScreenWidth();
        double mouseY = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / client.getWindow().getScreenHeight();
        HudPanel content = panel.build();
        int row = content.rowAt(client.font, SafariHud.originX(panel), SafariHud.originY(panel), SafariHud.scaleNow(panel, effectiveScale(panel)), mouseX, mouseY);
        List<Integer> slots = slotAt;
        ShopValues.setHoverSlot(row >= 0 && row < slots.size() ? slots.get(row) : -1);
    }

    // ------------------------------------------------------------------ Placement

    /** Is the box currently next to the window instead of at its set position? */
    private static AbstractContainerScreen<?> windowToAnchor() {
        if (ModConfig.INSTANCE.inventory.shopValue.position != ModConfig.ShopValuePosition.LEFT_OF_WINDOW || HudEditorScreen.isOpen()) return null;
        Screen screen = Minecraft.getInstance().gui.screen();
        return screen instanceof AbstractContainerScreen<?> container && ShopValues.active() ? container : null;
    }

    /**
     * Pure: the size of the box with {@code natural} points of width (at the chosen size) and {@code room} points of space left of the window. If it fits, it stays at the
     * chosen size; otherwise it is made small enough to fit - but not below {@link #MIN_FIT} (and never larger than chosen).
     */
    static float fitted(float chosen, int natural, int room) {
        if (natural <= 0 || natural <= room) return chosen;
        float fit = chosen * Math.max(room, 0) / natural;
        return Math.max(Math.min(chosen, MIN_FIT), fit);
    }

    /**
     * The size at which the box is drawn: the chosen one; if it is next to the window and too wide for the space to its left (this happens with the longer lines and
     * a large GUI), smaller - so it never lies on top of the window.
     */
    public static float effectiveScale(SafariHud.Panel panel) {
        float chosen = panel.scale();
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return chosen;
        int natural = Math.round(panel.build().width(Minecraft.getInstance().font) * chosen);
        int room = ((AbstractContainerScreenAccessor) window).shokimod$leftPos() - GAP - MARGIN;
        return fitted(chosen, natural, room);
    }

    /** The left edge of the box next to the window, or null if the set position applies */
    public static Integer anchoredX(SafariHud.Panel panel) {
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return null;
        int width = Math.round(panel.build().width(Minecraft.getInstance().font) * effectiveScale(panel));
        return Math.max(MARGIN, ((AbstractContainerScreenAccessor) window).shokimod$leftPos() - width - GAP);
    }

    /** The top edge of the box next to the window (same as that of the window), or null if the set position applies */
    public static Integer anchoredY() {
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return null;
        return Math.max(MARGIN, ((AbstractContainerScreenAccessor) window).shokimod$topPos());
    }
}
