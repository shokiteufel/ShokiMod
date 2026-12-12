package com.shokiteufel.shokimod.handler;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * Colored squares behind individual slots of an open container - for the helpers in the Bazaar (Purchase helper, Order helper) and in the Auction House
 * (Highlight Auctions, Highlight Underbid Auctions).
 *
 * Whoever wants to mark something sets the slots (number in the window) with {@link #mark} and deletes them with {@link #clear} as soon as the window is closed. These are the two
 * fixed colors {@link #GREEN} and {@link #GOLD}. Besides that, a slot can carry a free color ({@link #markColour}, ARGB; deleted with {@link #clearColours}): the
 * colors chosen in the color picker of the settings. The two lists are separate, so that one helper does not delete the markings of the other when it
 * leaves its window (the Bazaar deletes its own in every tick in which it sees no Bazaar window). If a slot carries both, the free color applies.
 *
 * Drawing is done from the hook in {@code AbstractContainerScreen.extractSlot} ({@code SlotBackgroundMixin}) before the item, so that the item lies on top; only slots
 * of the container, not those of your own inventory. Without a marking the call costs one number comparison per slot.
 *
 * <p>The fixed colors fill the field evenly and opaquely (since 2.6.10; before that a translucent field with a hard border that looked like a glow). The free
 * colors have done so too since 2.7.14 (user's request, 28 Nov, with two screenshots: Bazaar "turned out very well, please do it like that in the AH too"): until then the Auction House had
 * the old form, one third opacity with a fully opaque border. In addition there are small symbols at the top left of the slot ({@link #markIcon}), which are drawn after the item:
 * the order icons in the Bazaar.
 */
public final class WindowHighlights {

    /** Green: done, or the item you are looking for */
    public static final int GREEN = 1;
    /** Gold: outbid */
    public static final int GOLD = 2;

    /**
     * The two fixed colors fill the whole field evenly and opaquely, without a border - as with SkyHanni ({@code Slot.highlight}: a 16 by 16 rectangle in
     * {@code LorenzColor.GREEN} (85, 255, 85) and {@code GOLD} (255, 170, 0)). Until 2.6.9 it was one third opacity with a fully opaque border, and that looked
     * like a glow around the field (user's report 28 Nov: "I don't like the glow yet, the box should be filled evenly with the color").
     */
    private static final int FILL_GREEN = 0xFF55FF55;
    private static final int FILL_GOLD = 0xFFFFAA00;
    /** Even the largest chest has no more slots (six rows and the inventory) */
    private static final int MAX_SLOTS = 128;

    private static final byte[] kinds = new byte[MAX_SLOTS];
    private static int count = 0;
    /** The free colors per slot (ARGB), 0 = none */
    private static final int[] colours = new int[MAX_SLOTS];
    private static int colourCount = 0;

    private WindowHighlights() {
    }

    /** Mark a slot in one of the fixed colors; numbers outside the window are skipped */
    public static void mark(int slotIndex, int kind) {
        if (slotIndex < 0 || slotIndex >= MAX_SLOTS || (kind != GREEN && kind != GOLD)) return;
        if (kinds[slotIndex] == 0) count++;
        kinds[slotIndex] = (byte) kind;
    }

    /** Delete all markings in the fixed colors, including the symbols (the free colors stay) */
    public static void clear() {
        clearIcons();
        if (count == 0) return;
        java.util.Arrays.fill(kinds, (byte) 0);
        count = 0;
    }

    /** The color in which a field of the fixed color is filled (ARGB, opaque): {@link #GREEN} or {@link #GOLD}; otherwise 0 */
    static int fillOfKind(int kind) {
        return kind == GREEN ? FILL_GREEN : kind == GOLD ? FILL_GOLD : 0;
    }

    /** How many slots are currently marked in one of the fixed colors */
    public static int count() {
        return count;
    }

    /** How a slot is marked: {@link #GREEN}, {@link #GOLD} or 0 */
    public static int kindOf(int slotIndex) {
        return slotIndex >= 0 && slotIndex < MAX_SLOTS ? kinds[slotIndex] : 0;
    }

    // ------------------------------------------------------------------ free colors

    /**
     * Mark a slot in a free color. {@code argb} is the color including opacity ({@code 0xFF55FF55}); the field is filled evenly with it, without a border
     * (as with the fixed colors, see {@link #fillOfColour}). A color without opacity (alpha 0) and numbers outside the window are skipped.
     */
    public static void markColour(int slotIndex, int argb) {
        if (slotIndex < 0 || slotIndex >= MAX_SLOTS || (argb >>> 24) == 0) return;
        if (colours[slotIndex] == 0) colourCount++;
        colours[slotIndex] = argb;
    }

    /** Delete all markings in free colors (the fixed ones stay) */
    public static void clearColours() {
        if (colourCount == 0) return;
        java.util.Arrays.fill(colours, 0);
        colourCount = 0;
    }

    /** How many slots are currently marked in a free color */
    public static int colourCount() {
        return colourCount;
    }

    /** The free color of a slot (ARGB) or 0 */
    public static int colourOf(int slotIndex) {
        return slotIndex >= 0 && slotIndex < MAX_SLOTS ? colours[slotIndex] : 0;
    }

    /**
     * The fill for a free color: the color itself, just as it is chosen - the field filled evenly, without a border, as with green and gold. The auctions
     * give their colors fully opaque ({@code 0xFF000000 | rgb}); whoever sets a translucent color gets it the way they set it.
     */
    static int fillOfColour(int argb) {
        return argb;
    }

    // ------------------------------------------------------------------ Drawing

    /** Called from the hook shortly before the item in the slot is drawn: the whole field filled evenly, without a border - the free color takes precedence over the fixed one */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if ((count == 0 && colourCount == 0) || slot.container instanceof Inventory) return;
        int colour = colourOf(slot.index);
        int fill = colour != 0 ? fillOfColour(colour) : fillOfKind(kindOf(slot.index));
        if (fill != 0) graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, fill);
    }

    // ------------------------------------------------------------------ Symbols (order icons)

    /** Partially bought, and something is ready to be picked up: a yellow percent sign */
    public static final int ICON_PART = 1;
    /** Completely filled, ready to be picked up: a green check mark */
    public static final int ICON_FULL = 2;
    /** Expires soon: a yellow alarm clock */
    public static final int ICON_EXPIRING = 3;
    /** Expired: a red alarm clock */
    public static final int ICON_EXPIRED = 4;

    private static final byte[] icons = new byte[MAX_SLOTS];
    private static int iconCount = 0;

    /** Put a small symbol into the top left corner of a slot; numbers outside the window and unknown symbols are skipped */
    public static void markIcon(int slotIndex, int icon) {
        if (slotIndex < 0 || slotIndex >= MAX_SLOTS || icon < ICON_PART || icon > ICON_EXPIRED) return;
        if (icons[slotIndex] == 0) iconCount++;
        icons[slotIndex] = (byte) icon;
    }

    /** Delete all symbols */
    public static void clearIcons() {
        if (iconCount == 0) return;
        java.util.Arrays.fill(icons, (byte) 0);
        iconCount = 0;
    }

    /** How many slots currently carry a symbol */
    public static int iconCount() {
        return iconCount;
    }

    /** The symbol of a slot ({@link #ICON_PART} ... {@link #ICON_EXPIRED}) or 0 */
    public static int iconOf(int slotIndex) {
        return slotIndex >= 0 && slotIndex < MAX_SLOTS ? icons[slotIndex] : 0;
    }

    /** The text for a symbol, bold and in the color of Skyblocker's Bazaar helper; built once, not per frame */
    private static final class Icons {
        private static final int RED = 0xE60B1E;
        private static final int YELLOW = 0xE6BA0B;
        private static final int GREEN_TEXT = 0x1EE60B;

        static final net.minecraft.network.chat.Component PART = text("%", YELLOW);
        static final net.minecraft.network.chat.Component FULL = text("✅", GREEN_TEXT);
        static final net.minecraft.network.chat.Component EXPIRING = text("⏰", YELLOW);
        static final net.minecraft.network.chat.Component EXPIRED = text("⏰", RED);

        private static net.minecraft.network.chat.Component text(String glyph, int rgb) {
            return net.minecraft.network.chat.Component.literal(glyph).withColor(rgb).withStyle(net.minecraft.ChatFormatting.BOLD);
        }

        static net.minecraft.network.chat.Component of(int icon) {
            return switch (icon) {
                case ICON_PART -> PART;
                case ICON_FULL -> FULL;
                case ICON_EXPIRING -> EXPIRING;
                case ICON_EXPIRED -> EXPIRED;
                default -> null;
            };
        }
    }

    /** Called from the hook after the item has been drawn: the symbol lies at the top left of the slot, smaller than the font otherwise, and above the item */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        if (iconCount == 0 || slot.container instanceof Inventory) return;
        net.minecraft.network.chat.Component text = Icons.of(iconOf(slot.index));
        if (text == null) return;
        net.minecraft.client.gui.Font font = net.minecraft.client.Minecraft.getInstance().font;
        graphics.pose().pushMatrix();
        graphics.pose().translate(slot.x, slot.y);
        graphics.pose().scale(0.75f, 0.75f);
        graphics.text(font, text, 0, 0, 0xFFFFFFFF, true);
        graphics.pose().popMatrix();
    }
}
