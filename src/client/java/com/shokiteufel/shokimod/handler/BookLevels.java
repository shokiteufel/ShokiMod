package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import com.shokiteufel.shokimod.util.TextCache;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Book level: on every enchanted book a small number with the level, in the colour of the book's rarity.
 *
 * <p>Request from the user (28.11.): "for books there should be a small number on the icon showing the level they have, in the colour of the book's rarity; I think it was
 * in SkyHanni before too" - there it is called "Item Number". The number is in the bottom right corner of the slot, smaller than a stack's count, and in every window with
 * slots: inventory, chests, bazaar (also the list of a search, "Bazaar > sunset"), auction house, sack ...
 *
 * <p>Where the level comes from, in order: (1) the book's ID - a book with exactly one enchantment carries it ({@code ENCHANTMENT_SHARPNESS_5}, see {@link
 * SkyBlockItems#idOf}); (2) the item's name, if it ends in a level ("Sunset V" or "Sunset 5"); (3) the first line of the description, where a book states the
 * enchantment ("Sharpness VII"). A book with several enchantments has no single level and gets no number. The colour is that of the name, as the game
 * writes it - the rarity.
 *
 * <p>A feature of its own, not one of the 26.3 transition ({@link FeatureGate#bookLevel()}), off by default. Drawing happens in every frame per slot, calculation only when a different
 * item is there than last time: per slot the item (by identity) and its result are remembered. Without a book in the slot the call costs one query of the item.
 */
public final class BookLevels {

    /** No window including inventory has more slots; anything beyond gets no number */
    private static final int MAX_SLOTS = 256;
    /** The largest level that gets a number; the texts for them are ready */
    static final int MAX_LEVEL = 99;
    /** Smaller than a stack's count (font height 8), so that it hides hardly any of the image */
    private static final float SCALE = 0.75f;
    /** The right edge of the number: as with a stack's count, one point beyond the 16 field */
    private static final float RIGHT_EDGE = 17.0f;
    /** The top edge of the number in the field; at the bottom it is flush with the field */
    private static final float TOP = 10.5f;

    private static final Pattern ROMAN = Pattern.compile("^X{0,3}(IX|IV|V?I{0,3})$");
    private static final Pattern ARABIC = Pattern.compile("^\\d{1,2}$");

    /** The ready texts "1" to "99", so that no text is created while drawing */
    private static final String[] TEXT = buildText();

    private static final ItemStack[] stackAt = new ItemStack[MAX_SLOTS];
    private static final int[] levelAt = new int[MAX_SLOTS];
    private static final int[] colourAt = new int[MAX_SLOTS];

    private BookLevels() {
    }

    private static String[] buildText() {
        String[] out = new String[MAX_LEVEL + 1];
        for (int i = 0; i <= MAX_LEVEL; i++) out[i] = Integer.toString(i);
        return out;
    }

    // ------------------------------------------------------------------ pure

    /**
     * The level from a book's ID ({@code ENCHANTMENT_SHARPNESS_5} -> 5, {@code ENCHANTMENT_ULTIMATE_WISE_5} -> 5), or 0 - for an ID that is not a book,
     * without a number at the end or with a level above {@link #MAX_LEVEL}.
     */
    static int levelOfId(String id) {
        if (id == null || !id.startsWith("ENCHANTMENT_")) return 0;
        int underscore = id.lastIndexOf('_');
        if (underscore < 0 || underscore + 1 >= id.length()) return 0;
        String tail = id.substring(underscore + 1);
        if (!ARABIC.matcher(tail).matches()) return 0;
        return Integer.parseInt(tail);
    }

    /** The level from the last word of a name: Roman ("Sunset V" -> 5) or Arabic ("Sunset 5" -> 5); otherwise 0. Only capital letters count as Roman */
    static int levelOfName(String name) {
        if (name == null) return 0;
        String trimmed = name.trim();
        int space = trimmed.lastIndexOf(' ');
        // A single word is a name, not a level ("V" alone says nothing)
        if (space < 0) return 0;
        String last = trimmed.substring(space + 1);
        if (ARABIC.matcher(last).matches()) {
            int value = Integer.parseInt(last);
            return value >= 1 ? value : 0;
        }
        return romanValue(last);
    }

    /** The value of a Roman numeral up to 39 ("IV" -> 4, "XIX" -> 19), or 0 if it is not one (empty, lowercase letters, nonsense like "IIII") */
    static int romanValue(String token) {
        if (token == null || token.isEmpty() || !ROMAN.matcher(token).matches()) return 0;
        int total = 0;
        for (int i = 0; i < token.length(); i++) {
            int value = symbol(token.charAt(i));
            int next = i + 1 < token.length() ? symbol(token.charAt(i + 1)) : 0;
            total += value < next ? -value : value;
        }
        return total;
    }

    private static int symbol(char c) {
        return switch (c) {
            case 'I' -> 1;
            case 'V' -> 5;
            case 'X' -> 10;
            default -> 0;
        };
    }

    /**
     * Pure: The level of a book - first from the ID, then from the name, then from the first line of the description; 0 if none of them says anything.
     *
     * @param id        the SkyBlock ID of the item, or null
     * @param hoverName the item's name without colour codes ("Enchanted Book" says nothing, then the description counts)
     * @param firstLine the first line of the description that says something (without the hint "Combinable in Anvil"), or null; only asked for if ID and name have said
     *                  nothing - reading the description costs more. For a book with several enchantments (ID {@code ENCHANTED_BOOK}) it is not asked for
     *                  at all: it has no single level, and the first line would be only one of several.
     */
    static int levelOf(String id, String hoverName, Supplier<String> firstLine) {
        int level = levelOfId(id);
        if (level > 0) return level;
        level = levelOfName(hoverName);
        if (level > 0) return level;
        if ("ENCHANTED_BOOK".equals(id)) return 0;
        return levelOfName(firstLine.get());
    }

    /** The text for a level ("5"), or null outside 1 to {@link #MAX_LEVEL} */
    static String textOf(int level) {
        return level >= 1 && level <= MAX_LEVEL ? TEXT[level] : null;
    }

    // ------------------------------------------------------------------ Reading

    /** The result for an item: level (0: none) and colour of the name (ARGB, 0: none) */
    private record Read(int level, int colour) {
    }

    private static Read read(ItemStack stack) {
        String id = SkyBlockItems.idOf(stack);
        String hover = BazaarHelpers.clean(stack.getHoverName().getString());
        int level = levelOf(id, hover, () -> TrashBooks.nameFromLore(SkyBlockItems.loreOf(stack)));
        return new Read(level, level > 0 ? SkyBlockItems.nameColour(stack) : 0);
    }

    // ------------------------------------------------------------------ Drawing

    /**
     * Called by the injection after the item in the slot has been drawn ({@code SlotBackgroundMixin}): If there is an enchanted book with a level, the number is at the bottom
     * right of the slot, above the item. Per slot the result is remembered with the item; it is read anew when a different item is there.
     */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        if (!FeatureGate.bookLevel()) return;
        ItemStack stack = slot.getItem();
        if (stack.isEmpty() || !stack.is(Items.ENCHANTED_BOOK)) return;
        int index = slot.index;
        if (index < 0 || index >= MAX_SLOTS || !GameState.Server.isSkyblock()) return;

        if (stackAt[index] != stack) {
            Read read = read(stack);
            stackAt[index] = stack;
            levelAt[index] = read.level();
            colourAt[index] = read.colour();
        }
        String text = textOf(levelAt[index]);
        if (text == null) return;

        Font font = Minecraft.getInstance().font;
        int colour = colourAt[index] != 0 ? colourAt[index] : 0xFFFFFFFF;
        graphics.pose().pushMatrix();
        graphics.pose().translate(slot.x + RIGHT_EDGE - TextCache.breite(font, text) * SCALE, slot.y + TOP);
        graphics.pose().scale(SCALE, SCALE);
        graphics.text(font, text, 0, 0, colour, true);
        graphics.pose().popMatrix();
    }
}
