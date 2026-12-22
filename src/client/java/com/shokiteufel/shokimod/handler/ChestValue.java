package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.EivCalculator;
import com.shokiteufel.shokimod.util.EivLive;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Chest value: reads the page of an ender chest (or backpack) that is currently open and works out what is in it - the most valuable items and the total
 * of this one page; the box to the left of the window is drawn by {@code ChestValueHud}.
 *
 * <p>Request from the user (3.12.): "when you have an ender chest open, you should see the Total Value of the chest, such that only the active chest page is shown, on the left side
 * of the chest overlay". SkyHanni knows this as "Chest Value" (shows the items of the open container with their estimated value and the total; there it also applies to the pages
 * of the ender chest and the backpacks). Calculation uses the calculator of Estimated Item Value ({@link EivCalculator}): it also knows what enchantments, reforges, stars and
 * upgrades cost, not just the price of the base item. A page is a window of its own - the total applies to what you are currently seeing, not to all pages.
 *
 * <p>Which window counts: the title "Ender Chest (3/9)" and the backpacks ("... Backpack (Slot #3)") - as in SkyHanni; there is no list of particular items. Items
 * that are not SkyBlock items (glass panes, buttons) do not count; one with an ID but without a price is neither in the list nor in the total, but is counted - the
 * box says so, so that a total that is too small is not taken as the whole. Identical items of the same value in several slots appear as one line with the combined amount.
 *
 * <p>A feature of its own, not one of the 26.3 transition: only its own switch is checked ({@link FeatureGate#chestValue()}). On opening, reading happens every tick until the slots
 * are filled, after that every ten ticks; the calculator only recalculates an item's value when a different item is in the slot or the prices are old (ten seconds, without
 * a price two) - so reading with unchanged contents costs hardly anything.
 */
public final class ChestValue {

    private static final int TICKS_BETWEEN_READS = 10;
    private static final int TICKS_BETWEEN_PRICE_LOADS = 200;
    /** How long the calculated value of an item is valid; shorter without a price, because then perhaps only the lists that are still loading are missing */
    private static final long PRICED_MILLIS = 10_000L;
    private static final long UNPRICED_MILLIS = 2_000L;
    /** No container window has more slots; anything beyond is not read */
    private static final int MAX_SLOTS = 128;
    /**
     * "Ender Chest (3/9)" - and "Ender Chest ✦ (3/9)": Hypixel puts a symbol before the bracket for some players (this is how Skysoft's storage overview reads it, {@code enderChestTitlePattern}).
     * Up to 2.9.9 the mod required "Ender Chest (" with nothing in between and never recognised such pages. As in Skyblocker ({@code BackpackPreview}), something may stand
     * between the name and the bracket, and case does not matter.
     */
    private static final Pattern ENDER_TITLE = Pattern.compile("^Ender Chest.*\\(\\d+/\\d+\\)", Pattern.CASE_INSENSITIVE);
    /** "Greater Backpack (Slot #3)" and "Greater Backpack ✦ (Slot #3)" */
    private static final Pattern BACKPACK_TITLE = Pattern.compile("Backpack.*\\(Slot #\\d+\\)", Pattern.CASE_INSENSITIVE);

    /** An item in a slot: name, colour code of the name, amount and value per unit (0 or less: no price) */
    record Item(int slot, String name, String colour, long amount, double unit) {
    }

    private static Object openScreen = null;
    private static String openTitle = null;
    private static boolean storage = false;
    private static volatile List<Item> items = List.of();
    private static volatile String pageTitle = "";
    private static int ticks = TICKS_BETWEEN_READS;
    private static int priceTicks = 0;
    private static boolean sawItems = false;
    private static boolean logged = false;
    private static boolean failedOnce = false;

    private static final ItemStack[] cachedStack = new ItemStack[MAX_SLOTS];
    private static final double[] cachedUnit = new double[MAX_SLOTS];
    private static final long[] cachedAt = new long[MAX_SLOTS];

    private ChestValue() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ChestValue::tick);
    }

    // ------------------------------------------------------------------ Questions about the state

    /** Is the page of an ender chest or backpack with at least one item open right now? */
    public static boolean active() {
        return storage && !items.isEmpty();
    }

    /** The title of the open page ("Ender Chest (3/9)"); empty without a window */
    public static String pageTitle() {
        return pageTitle;
    }

    // ------------------------------------------------------------------ Calculating

    /**
     * Pure: Is this the title of a page of the ender chest or of a backpack? The ender chest is called "Ender Chest (3/9)", a backpack "... Backpack (Slot #3)" - the patterns of
     * Skyblocker ({@code BackpackPreview.getStorageIndexFromTitle}); SkyHanni checks the same a bit more narrowly. The "Storage" window with all pages to choose from and "Ender Chest" without
     * a bracket are not pages.
     */
    static boolean isStorageTitle(String title) {
        if (title == null) return false;
        String trimmed = title.trim();
        return ENDER_TITLE.matcher(trimmed).find() || BACKPACK_TITLE.matcher(trimmed).find();
    }

    /** Pure: Could this title belong to a storage even if it is not a page? Then a line is written to the log on opening, so that you can see how the game writes it */
    static boolean looksLikeStorage(String title) {
        if (title == null) return false;
        String lower = title.toLowerCase(Locale.ROOT);
        return lower.contains("ender") || lower.contains("backpack") || lower.contains("storage");
    }

    /**
     * Pure: The list and the total. Identical items (the same name at the same value) in several slots become one line with the combined amount. Without a price: not in the
     * list and not in the total, but counted ({@code unpriced}). Sorted by the value of the line, the largest first, for equal value by name; the list has at most
     * {@code limit} lines, the total counts all.
     */
    static SackValue.Result rank(List<Item> items, int limit) {
        Map<String, Item> grouped = new LinkedHashMap<>();
        for (Item item : items) {
            if (item.amount() <= 0) continue;
            String key = item.name() + "|" + Math.round(item.unit() * 100.0);
            grouped.merge(key, item, (a, b) -> new Item(a.slot(), a.name(), a.colour(), a.amount() + b.amount(), a.unit()));
        }
        List<SackValue.Row> priced = new ArrayList<>(grouped.size());
        long total = 0L;
        int unpriced = 0;
        for (Item item : grouped.values()) {
            if (item.unit() <= 0) {
                unpriced++;
                continue;
            }
            long value = Math.round(item.unit() * item.amount());
            total += value;
            priced.add(new SackValue.Row(new SackValue.Stack(item.slot(), item.name(), item.colour(), item.amount(), List.of()), item.unit(), value));
        }
        priced.sort(Comparator.comparingLong(SackValue.Row::value).reversed().thenComparing(row -> row.stack().name()));
        int shown = Math.min(Math.max(limit, 0), priced.size());
        return new SackValue.Result(List.copyOf(priced.subList(0, shown)), total, unpriced, grouped.size());
    }

    /** The calculation for the open page, or null without a window */
    public static SackValue.Result result() {
        if (!active()) return null;
        return rank(items, ModConfig.INSTANCE.inventory.sacks.chestValue.entries);
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        // Also the page behind a storage overview that is a window of its own
        AbstractContainerScreen<?> screen = !FeatureGate.chestValue() || client.player == null || !GameState.Server.isSkyblock()
                ? null : com.shokiteufel.shokimod.util.WrappedScreens.containerOf(client.gui.screen());
        if (screen == null) {
            leave();
            return;
        }
        String title = TextCodes.strip(screen.getTitle().getString()).trim();
        if (screen != openScreen || !title.equals(openTitle)) {
            openScreen = screen;
            openTitle = title;
            storage = isStorageTitle(title);
            pageTitle = storage ? title : "";
            // A window that looks like storage but is not a page: once into the log with the title and the window's class (third-party windows such as Skyblocker's overview are named differently)
            if (!storage && looksLikeStorage(title)) {
                ShokiMod.LOGGER.info("[ChestValue] no storage page: \"{}\" ({}) - a page is titled like \"Ender Chest (3/9)\" or \"... Backpack (Slot #3)\"", title, screen.getClass().getName());
            }
            items = List.of();
            sawItems = false;
            logged = false;
            ticks = TICKS_BETWEEN_READS;
            Arrays.fill(cachedStack, null);
            if (storage) {
                ItemValue.prefetch();
                priceTicks = 0;
            }
        }
        if (!storage) return;
        // The price lists refresh themselves when they are old; here we only make sure that they are requested
        if (++priceTicks >= TICKS_BETWEEN_PRICE_LOADS) {
            priceTicks = 0;
            ItemValue.prefetch();
        }
        if (sawItems && ++ticks < TICKS_BETWEEN_READS) return;
        ticks = 0;
        try {
            read(screen);
        } catch (RuntimeException e) {
            if (!failedOnce) {
                failedOnce = true;
                ShokiMod.LOGGER.warn("[ChestValue] reading the window failed: {}", e.toString());
            }
        }
    }

    private static void leave() {
        if (openScreen == null && !storage) return;
        openScreen = null;
        openTitle = null;
        storage = false;
        pageTitle = "";
        items = List.of();
        sawItems = false;
        Arrays.fill(cachedStack, null);
    }

    // ------------------------------------------------------------------ Reading

    private static void read(AbstractContainerScreen<?> screen) {
        EivCalculator calculator = new EivCalculator(EivLive.INSTANCE, EstimatedItemValue.options(ModConfig.INSTANCE.inventory.itemValue));
        long now = System.currentTimeMillis();
        List<Item> out = new ArrayList<>();
        int seen = 0;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            seen++;
            Item item = itemOf(calculator, stack, slot.index, now);
            if (item != null) out.add(item);
        }
        // The slots only fill after opening: nothing there yet, nothing to read
        if (seen == 0) return;
        sawItems = true;
        items = List.copyOf(out);
        // Once per window into the log: how much was read and how much of it was a SkyBlock item. If it says "0 items", the ID does not match
        if (!logged) {
            logged = true;
            ShokiMod.LOGGER.info("[ChestValue] {}: {} slots with an item, {} of them with an item id", openTitle, seen, out.size());
        }
    }

    /** The item behind a stack in the slot, or null if it is not a SkyBlock item; the value is only recalculated when it is no longer valid */
    private static Item itemOf(EivCalculator calculator, ItemStack stack, int slotIndex, long now) {
        EivCalculator.Subject subject = EivLive.subjectOf(stack);
        if (subject == null) return null;
        double unit;
        boolean cacheable = slotIndex >= 0 && slotIndex < MAX_SLOTS;
        if (cacheable && cachedStack[slotIndex] == stack
                && now - cachedAt[slotIndex] < (cachedUnit[slotIndex] > 0 ? PRICED_MILLIS : UNPRICED_MILLIS)) {
            unit = cachedUnit[slotIndex];
        } else {
            unit = unitOf(calculator, subject);
            if (cacheable) {
                cachedStack[slotIndex] = stack;
                cachedUnit[slotIndex] = unit;
                cachedAt[slotIndex] = now;
            }
        }
        String name = BazaarHelpers.clean(stack.getHoverName().getString());
        return new Item(slotIndex, name, ShopValues.legacyColour(SkyBlockItems.nameColour(stack)), Math.max(1, stack.getCount()), unit);
    }

    private static double unitOf(EivCalculator calculator, EivCalculator.Subject subject) {
        try {
            return calculator.calculate(subject).total();
        } catch (RuntimeException e) {
            // An item with strange data must not break reading the page: it then counts as without a price
            return 0.0;
        }
    }
}
