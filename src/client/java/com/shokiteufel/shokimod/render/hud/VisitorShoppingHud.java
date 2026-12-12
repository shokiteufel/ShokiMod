package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.garden.ShoppingListText;
import com.shokiteufel.shokimod.garden.VisitorBook;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.VisitorPrices;
import com.shokiteufel.shokimod.handler.VisitorWindow;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * The box of the visitors' shopping list (Garden > Visitor Shopping List).
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, "Visitor Shopping List"). What is in the list and where it is shown is handled by {@link ShoppingListText}; here is the box of the
 * HUD editor ({@code /shoki hud}) for it - always shown in the editor, with an example, so that it can be placed. It is clickable as long as a window with a free pointer
 * is open in front of which the list is shown: your own inventory, the chat, a visitor's window and the Bazaar (up to 2.5.10 only the inventory - in the visitor's
 * window and in the Bazaar, where one waits for the items, the click went nowhere). A click on a visitor's name takes it out of the total
 * (struck through) and back in again, a click on an item searches for it in the Bazaar ({@code /bazaar <Gegenstand>}, the search opens right away).
 */
public final class VisitorShoppingHud {

    /** The example in the HUD editor as long as no visitor is there */
    static final List<String> SAMPLE = sample(UnaryOperator.identity());

    /** The example; {@code number} formats every number (amount, price) for display - plain or bold */
    static List<String> sample(UnaryOperator<String> number) {
        return List.of(
                "§7Visitor Shopping List: §7(§6" + number.apply("125k") + "§7)",
                " §7- §fEnchanted Carrot §ex" + number.apply("160") + " §7(§6" + number.apply("100k") + "§7)",
                " §7- §fEnchanted Cocoa Bean §ex" + number.apply("48") + " §7(§6" + number.apply("25k") + "§7)",
                "",
                "§e2 §7New Visitors:",
                " §7- §fSpaceman",
                " §7- §fJacob");
    }

    /** The distance to the window: to its left there are often buttons of other mods (as with NPC Shop Values) */
    static final int GAP = 42;
    static final int MARGIN = 2;
    /** The width of every window with an inventory (as with Recipe cost) */
    static final int WINDOW_WIDTH = 176;
    /** The space below the last slot of the window (hotbar) down to its bottom edge */
    static final int WINDOW_BELOW_LAST_SLOT = 24;
    /** The list does not get smaller than this share of the chosen size in order to fit next to the window - the text would no longer be readable */
    static final float MIN_FIT = 0.5f;

    /** Where and how large the list is drawn: the left edge and the size */
    record Placement(int x, float scale) {
    }

    private VisitorShoppingHud() {
    }

    /**
     * Pure: the placement of the list with a window open. If it overlaps the window (user's screenshot, 09.12.: the list lay over the inventory), it moves to the left of the window,
     * with a distance of {@link #GAP} and made small enough to have room there - not below {@link #MIN_FIT} of the chosen size. If it does not lie on the window, everything stays as
     * it is set. The height always remains the set one.
     *
     * @param ownX          the set left edge, ownY the top one
     * @param chosen        the chosen size
     * @param naturalWidth  the width of the list without size, naturalHeight the height
     * @param windowLeft    the left edge of the window; windowTop and windowBottom its top and bottom ones
     */
    static Placement place(int ownX, int ownY, float chosen, int naturalWidth, int naturalHeight, int windowLeft, int windowTop, int windowBottom) {
        int width = Math.round(naturalWidth * chosen);
        int height = Math.round(naturalHeight * chosen);
        boolean onWindow = ownX < windowLeft + WINDOW_WIDTH && ownX + width > windowLeft && ownY < windowBottom && ownY + height > windowTop;
        if (!onWindow) return new Placement(ownX, chosen);

        int room = windowLeft - GAP - MARGIN;
        float scale = width <= room ? chosen : Math.max(Math.min(chosen, MIN_FIT), chosen * Math.max(room, 0) / width);
        return new Placement(Math.max(MARGIN, windowLeft - Math.round(naturalWidth * scale) - GAP), scale);
    }

    /** The placement of the list now: with a window open (not in the HUD editor) according to {@link #place}, otherwise the set one */
    static Placement placement(HudPanel content, Font font) {
        SafariHud.Panel panel = SafariHud.Panel.VISITOR_LIST;
        int ownX = SafariHud.originX(panel);
        float chosen = panel.scale();
        if (HudEditorScreen.isOpen() || !(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> window)) return new Placement(ownX, chosen);
        AbstractContainerScreenAccessor geometry = (AbstractContainerScreenAccessor) window;
        int top = geometry.shokimod$topPos();
        int lowestSlot = 0;
        for (Slot slot : window.getMenu().slots) lowestSlot = Math.max(lowestSlot, slot.y);
        return place(ownX, SafariHud.originY(panel), chosen, content.width(font), content.height(), geometry.shokimod$leftPos(), top, top + lowestSlot + WINDOW_BELOW_LAST_SLOT);
    }

    /** Should the box be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.garden.shoppingList.enabled) return false;
        return HudEditorScreen.isOpen() || VisitorWindow.listShownHere();
    }

    /** The list as it looks now */
    static ShoppingListText.Built built() {
        boolean showPrice = ModConfig.INSTANCE.garden.shoppingList.showPrice;
        // HUD > Bold numbers: amount and prices bold, only in this display. ItemValue.format itself stays plain (it also goes into chat and
        // commands); the bold print is put around the result here. "§l" after the color code: "§6" + "§l100k", the next "§7" ends it.
        if (!HudNumbers.bold()) {
            return ShoppingListText.build(VisitorBook.INSTANCE, showPrice, VisitorPrices::buyPrice, ItemValue::format);
        }
        return ShoppingListText.build(VisitorBook.INSTANCE, showPrice, VisitorPrices::buyPrice,
                coins -> HudNumbers.bolden(ItemValue.format(coins)), HudNumbers::bolden);
    }

    public static HudPanel build() {
        ShoppingListText.Built built = built();
        List<String> lines = built.isEmpty() && HudEditorScreen.isOpen()
                ? (HudNumbers.bold() ? sample(HudNumbers::bolden) : SAMPLE)
                : built.lines();
        HudPanel panel = new HudPanel();
        for (String line : lines) {
            if (line.isEmpty()) panel.blank();
            else panel.line(line, HudColours.WHITE);
        }
        return panel;
    }

    /** A click with the inventory open: on a name or an item of the list? Then act and swallow the click */
    public static boolean handleClick(double mouseX, double mouseY) {
        SafariHud.Panel panel = SafariHud.Panel.VISITOR_LIST;
        if (HudEditorScreen.isOpen() || !panel.visible() || !panel.showsHere() || !panel.showsNow()) return false;
        Minecraft client = Minecraft.getInstance();
        ShoppingListText.Built built = built();
        if (built.isEmpty()) return false;
        HudPanel content = panel.build();
        Placement placed = placement(content, client.font);
        int row = content.rowAt(client.font, placed.x(), SafariHud.originY(panel), placed.scale(), mouseX, mouseY);
        if (row < 0 || row >= built.lines().size()) return false;

        String visitor = built.visitorAt().get(row);
        if (visitor != null) {
            VisitorBook.INSTANCE.toggleIgnored(visitor);
            SafariHud.invalidate(panel);
            return true;
        }
        String item = built.itemAt().get(row);
        if (item != null && client.getConnection() != null) {
            client.getConnection().sendCommand("bazaar " + item);
            return true;
        }
        return false;
    }
}
