package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.BookMark;
import com.shokiteufel.shokimod.data.ModConfig.TrashBooksCategory;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Colors the enchanted books in the inventory: red for what you want to get rid of, green for what is good.
 *
 * <p>Rebuilt from Feesh (Apache 2.0, Sleepy-Panda/Feesh, {@code TrashBooksHighlighter}): while fishing,
 * books flood the inventory, and you want to quickly find the ones that can go - to throw away or
 * sell. The slot gets a red background, in Feesh's color.
 *
 * <p>Differences from Feesh: there you type the names, separated by commas, into a text field, and there is only
 * red. Here there is a window with a list of the books that have already been in the inventory, and for each one three
 * states: neutral, red, green - with green you highlight the good books so that you do not
 * throw them away by accident. A field takes a name you have not seen yet. A book is an exact
 * book, with level: "Corruption I" is not "Corruption V".
 *
 * <p>A newly found book is always neutral at first - nothing is decided for you. (Feesh has
 * "Corruption I" in the list by default; not here.)
 *
 * <p>Only what is in your own inventory is colored - and only while a window with the inventory is open
 * (in the world there is nothing to put a background on). Only books from your
 * own inventory are remembered, not from every window: the Bazaar and Auction House menus contain hundreds, and
 * the list should show those that actually end up in your pockets.
 */
public final class TrashBooks {

    /**
     * Bright red and bright green: the area with a good two thirds opacity, plus a fully opaque border.
     *
     * Feesh's color is 0x90FF0000 - red with a little more than half opacity. On a light or colorful slot
     * that got lost; feedback: "should glow a really bright red". The border carries the marking there too.
     */
    private static final int RED = 0xB0FF0000;
    private static final int RED_EDGE = 0xFFFF0000;
    private static final int GREEN = 0xB000FF00;
    private static final int GREEN_EDGE = 0xFF00FF00;
    private static final int SCAN_TICKS = 20;
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");

    private static int ticks = 0;
    /** Counts every change of the list - this determines when the lowercase version is rebuilt */
    private static int version = 0;
    private static int builtVersion = -1;
    private static Map<String, BookMark> builtFor = null;
    private static Set<String> redLower = Set.of();
    private static Set<String> greenLower = Set.of();
    private static Set<String> knownLower = Set.of();

    private TrashBooks() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(TrashBooks::tick);
    }

    private static TrashBooksCategory cfg() {
        return ModConfig.INSTANCE.fishing.books;
    }

    // ---- Reading the book ----

    /**
     * The name of an enchanted book as it appears in the game ("Corruption I") - or null.
     *
     * As with Feesh: the item is called "Enchanted Book", and the first line of the description (without the
     * "Combinable in Anvil" note) is the enchantment.
     */
    public static String bookName(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.ENCHANTED_BOOK)) return null;
        if (!isBookTitle(stack.getHoverName().getString())) return null;
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return null;
        List<String> lines = new ArrayList<>(lore.lines().size());
        for (Component line : lore.lines()) lines.add(line.getString());
        return nameFromLore(lines);
    }

    /**
     * Is the item called "Enchanted Book"?
     *
     * Hypixel sometimes writes color codes as characters into the name ("§9Enchanted Book"). Without removing them
     * the comparison never matched - and no book was ever recognized, neither for marking nor for the list.
     * Feesh removes them beforehand.
     */
    static boolean isBookTitle(String hoverName) {
        return "Enchanted Book".equals(clean(hoverName));
    }

    /** The first line that says something - not empty and not the "Combinable in Anvil" note */
    static String nameFromLore(List<String> lines) {
        for (String line : lines) {
            String text = clean(line);
            if (text.isEmpty() || text.contains("Combinable in Anvil")) continue;
            return text;
        }
        return null;
    }

    private static String clean(String text) {
        if (text == null) return "";
        return (text.indexOf('§') >= 0 ? COLOUR_CODE.matcher(text).replaceAll("") : text).trim();
    }

    // ---- The list ----

    /** How a book is set: neutral, red or green. An unknown one is neutral */
    public static BookMark markOf(String name) {
        BookMark mark = cfg().marks.get(name);
        return mark == null ? BookMark.NEUTRAL : mark;
    }

    /** All known names, in alphabetical order */
    public static List<String> known() {
        List<String> out = new ArrayList<>(cfg().marks.keySet());
        out.sort(Comparator.comparing((String s) -> s.toLowerCase(Locale.ROOT)).thenComparing(Comparator.naturalOrder()));
        return out;
    }

    /** How many books have this color */
    public static int count(BookMark which) {
        int n = 0;
        for (BookMark mark : cfg().marks.values()) {
            if (mark == which) n++;
        }
        return n;
    }

    /** Set a book to neutral, red or green */
    public static void set(String name, BookMark mark) {
        if (name == null || name.isBlank() || mark == null) return;
        cfg().marks.put(name, mark);
        changed();
    }

    /**
     * The "Red" or "Green" button: if the book is already like that, it becomes neutral again, otherwise it gets this color.
     * So a second click takes the color back.
     */
    public static void pick(String name, BookMark mark) {
        set(name, markOf(name) == mark ? BookMark.NEUTRAL : mark);
    }

    /** A click on the name: neutral, red, green, neutral again */
    public static void cycle(String name) {
        BookMark next = switch (markOf(name)) {
            case NEUTRAL -> BookMark.RED;
            case RED -> BookMark.GREEN;
            case GREEN -> BookMark.NEUTRAL;
        };
        set(name, next);
    }

    /**
     * Enter a book by hand - red, because whoever types a name wants it marked. (Found books
     * are always neutral at first; a typed one is a decision.) If it is already there, nothing changes.
     *
     * @return the name under which it is listed (an already known book keeps its spelling)
     */
    public static String add(String typed) {
        if (typed == null) return null;
        String name = typed.trim();
        if (name.isEmpty()) return null;
        String existing = existing(name);
        if (existing != null) {
            // A known book only gets red if it was still neutral: a green choice should not be
            // overwritten by an attempt with a typo
            if (markOf(existing) == BookMark.NEUTRAL) set(existing, BookMark.RED);
            return existing;
        }
        cfg().marks.put(name, BookMark.RED);
        changed();
        return name;
    }

    /** Remove a book from the list. If it shows up in the inventory again, it is listed again - neutral */
    public static void forget(String name) {
        if (name == null) return;
        cfg().marks.remove(name);
        changed();
    }

    private static String existing(String name) {
        for (String key : cfg().marks.keySet()) {
            if (key.equalsIgnoreCase(name)) return key;
        }
        return null;
    }

    private static void changed() {
        version++;
        ModConfig.INSTANCE.saveNow();
    }

    /** Rebuild the lowercase sets when something has changed or the config has been reloaded */
    private static void sync() {
        Map<String, BookMark> map = cfg().marks;
        if (builtFor == map && builtVersion == version) return;
        Set<String> red = new HashSet<>();
        Set<String> green = new HashSet<>();
        Set<String> known = new HashSet<>();
        for (Map.Entry<String, BookMark> e : map.entrySet()) {
            String lower = e.getKey().toLowerCase(Locale.ROOT);
            known.add(lower);
            if (e.getValue() == BookMark.RED) red.add(lower);
            else if (e.getValue() == BookMark.GREEN) green.add(lower);
        }
        redLower = red;
        greenLower = green;
        knownLower = known;
        builtFor = map;
        builtVersion = version;
    }

    /** Which color should a book of this name get? Upper and lower case does not matter */
    public static BookMark wanted(String name) {
        if (name == null) return BookMark.NEUTRAL;
        sync();
        String lower = name.toLowerCase(Locale.ROOT);
        if (redLower.contains(lower)) return BookMark.RED;
        if (greenLower.contains(lower)) return BookMark.GREEN;
        return BookMark.NEUTRAL;
    }

    // ---- Remembering what is in the inventory ----

    private static void tick(Minecraft client) {
        if (!FeatureGate.trashBooks()) return;
        if (++ticks < SCAN_TICKS) return;
        ticks = 0;
        scan(client);
    }

    /** Remember the books in your own inventory - also for the selection window when it opens */
    public static void scan(Minecraft client) {
        if (client == null || client.player == null || !GameState.Server.isSkyblock()) return;
        Inventory inventory = client.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            remember(bookName(inventory.getItem(i)));
        }
    }

    /**
     * How many enchanted books are in your own inventory and how many of them could be read.
     * The selection window shows it: if three are there and none is readable, the problem is the reading, not the selection.
     *
     * @return {books, readable}
     */
    public static int[] inventoryBooks(Minecraft client) {
        int total = 0;
        int readable = 0;
        if (client == null || client.player == null) return new int[]{0, 0};
        Inventory inventory = client.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty() || !stack.is(Items.ENCHANTED_BOOK)) continue;
            total++;
            if (bookName(stack) != null) readable++;
        }
        return new int[]{total, readable};
    }

    /** A book that is not in the list yet gets added - always neutral at first */
    static void remember(String name) {
        if (name == null) return;
        sync();
        if (knownLower.contains(name.toLowerCase(Locale.ROOT))) return;
        cfg().marks.put(name, BookMark.NEUTRAL);
        changed();
    }

    // ---- Drawing ----

    /**
     * The background of a slot - called by the mixin shortly before the item is drawn.
     *
     * Only for slots of your own inventory: what is in a chest or in the Bazaar does not belong to you yet.
     */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if (!FeatureGate.trashBooks() || !GameState.Server.isSkyblock()) return;
        if (!(slot.container instanceof Inventory)) return;
        ItemStack stack = slot.getItem();
        if (stack.isEmpty() || !stack.is(Items.ENCHANTED_BOOK)) return;
        // The name and color of a book do not change as long as it is the same item and the list is the same: read once per item, not in
        // every frame (get name, read description, remove color codes, lowercase)
        Map<String, BookMark> liste = cfg().marks;
        if (slotListe != liste || slotVersion != version) {
            SLOT_MARKEN.clear();
            slotListe = liste;
            slotVersion = version;
        }
        BookMark mark = SLOT_MARKEN.get(stack);
        if (mark == null) {
            String name = bookName(stack);
            mark = name == null ? BookMark.NEUTRAL : wanted(name);
            if (SLOT_MARKEN.size() >= SLOT_GRENZE) SLOT_MARKEN.clear();
            SLOT_MARKEN.put(stack, mark);
        }
        paintMark(graphics, slot, mark);
    }

    /** How an item in the inventory was last classified (by item, not by name) - valid until the next change of the list */
    private static final java.util.IdentityHashMap<ItemStack, BookMark> SLOT_MARKEN = new java.util.IdentityHashMap<>();
    private static final int SLOT_GRENZE = 64;
    private static Map<String, BookMark> slotListe;
    private static int slotVersion = -1;

    /** The background itself: only in your own inventory and only for a book that should be red or green */
    static void paint(GuiGraphicsExtractor graphics, Slot slot, String name) {
        if (name == null || !(slot.container instanceof Inventory)) return;
        paintMark(graphics, slot, wanted(name));
    }

    private static void paintMark(GuiGraphicsExtractor graphics, Slot slot, BookMark mark) {
        if (mark == BookMark.NEUTRAL) return;
        int fill = mark == BookMark.RED ? RED : GREEN;
        int edge = mark == BookMark.RED ? RED_EDGE : GREEN_EDGE;
        int x = slot.x;
        int y = slot.y;
        graphics.fill(x, y, x + 16, y + 16, fill);
        // The border, one pixel wide, fully opaque
        graphics.fill(x, y, x + 16, y + 1, edge);
        graphics.fill(x, y + 15, x + 16, y + 16, edge);
        graphics.fill(x, y + 1, x + 1, y + 15, edge);
        graphics.fill(x + 15, y + 1, x + 16, y + 15, edge);
    }

}
