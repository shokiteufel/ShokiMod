package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.BazaarIds;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ShopPrices;
import com.shokiteufel.shokimod.util.ShopValue;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sack value: reads the window of a sack (Fishing Sack, Mining Sack ...) and works out what is in it - a list of the most valuable entries and the sum; the box
 * to the left of the window is drawn by {@code SackValueHud}.
 *
 * <p>The user's wish (28.11.): "when you are in the sack, there should be a list on the left side with the items that are in the sack, from expensive to cheap (top 10), with
 * a button to set Insta Sell or Sell Order, below it a Total Value line - and when you hover over an item, it should light up in the sack". SkyHanni
 * knows this as the sack display.
 *
 * <p>What is read is what is in the window: every entry in the sack has a line "Stored: 31,441/155.2k" in its description - the first number is the amount, the second the
 * capacity. There is no list of particular sacks and none of particular items; a window counts if its title contains the word "Sack" and at least one
 * slot has such a line. The prices come, as in NPC Shop Values, from {@link ShopPrices} (Bazaar, otherwise the lowest BIN): for instant selling what you would
 * get now, for a sell order what the order brings. One page of the sack is its own window - the list applies to what you are currently seeing.
 *
 * <p>A feature of its own, not one of the 26.3 transition: only its own switch is asked ({@link FeatureGate#sackValue()}). On opening it is read every tick until the slots
 * are filled, after that every ten ticks (the amount changes when you take something out); the calculation only happens when the box is built, not when reading - so a
 * change of price mode takes effect immediately.
 */
public final class SackValue {

    private static final int TICKS_BETWEEN_READS = 10;
    private static final int TICKS_BETWEEN_PRICE_LOADS = 200;
    /** "Stored: 31,441/155.2k": the first number is the amount in the sack */
    private static final Pattern STORED = Pattern.compile("Stored:\\s*([\\d,]+)\\s*/");
    /** The word "Sack" in the title - also "Enchanted Fishing Sack" and "Fishing Sack (Page 1/2)" */
    private static final Pattern SACK_WORD = Pattern.compile("\\bSack\\b");

    /** An entry in the sack: slot in the window, name, colour code of the name, amount and the IDs under which its price is looked up */
    public record Stack(int slot, String name, String colour, long amount, List<String> ids) {
    }

    /** An entry with a price: the price per piece and the value of the whole entry */
    public record Row(Stack stack, double unit, long value) {
    }

    /** The result: the most valuable entries (at most as many as desired), the sum of all priced ones, how many remained without a price and how many entries contained something */
    public record Result(List<Row> rows, long total, int unpriced, int stored) {
    }

    /** Where the price per piece comes from - for swapping out in tests; 0 or less: no price */
    @FunctionalInterface
    interface Prices {
        double unit(List<String> ids);

        /** Per piece on average when selling {@code amount} pieces; without its own calculation the same as for one */
        default double unit(List<String> ids, long amount) {
            return unit(ids);
        }
    }

    /** The real prices: with the amount, because for instant selling the highest order only covers its own */
    static Prices pricesFrom(ShopValue.Prices shop) {
        return new Prices() {
            @Override
            public double unit(List<String> ids) {
                return shop.valueOfItem(ids);
            }

            @Override
            public double unit(List<String> ids, long amount) {
                return shop.valueOfStack(ids, amount);
            }
        };
    }

    private static Object openScreen = null;
    private static String openTitle = null;
    private static boolean sack = false;
    private static volatile List<Stack> stacks = List.of();
    private static int ticks = TICKS_BETWEEN_READS;
    private static int priceTicks = 0;
    private static boolean sawItems = false;
    private static boolean logged = false;
    private static boolean failedOnce = false;

    private SackValue() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SackValue::tick);
    }

    // ------------------------------------------------------------------ Questions about the state

    /** Is the window of a sack with at least one entry open right now? */
    public static boolean active() {
        return sack && !stacks.isEmpty();
    }

    /** The entries of the open sack as last read; empty as long as nothing has been read yet */
    public static List<Stack> stacks() {
        return stacks;
    }

    // ------------------------------------------------------------------ Calculating

    /**
     * Pure: is this the title of a sack window? The word "Sack" in the title; "Sack of Sacks" (the menu from which you choose a sack) is not one. Whether there really are
     * entries in it is only decided by reading the slots.
     */
    static boolean isSackTitle(String title) {
        if (title == null) return false;
        String trimmed = title.trim();
        if (trimmed.isEmpty() || trimmed.toLowerCase(Locale.ROOT).contains("sacks")) return false;
        return SACK_WORD.matcher(trimmed).find();
    }

    /** Pure: the amount from the lines of the description ("Stored: 31,441/155.2k" -> 31441), or -1 if there is no "Stored:" line */
    static long storedOf(List<String> lore) {
        if (lore == null) return -1;
        for (String line : lore) {
            Matcher m = STORED.matcher(line);
            if (!m.find()) continue;
            try {
                return Long.parseLong(m.group(1).replace(",", ""));
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    /**
     * Pure: the list and the sum. Entries without contents (amount 0) do not count; one with contents but without a price does not go into the list or the sum, but is
     * counted ({@code unpriced}) - the box says so, so that a sum that is too small is not taken as the whole one. Sorted by the value of the entry, the largest first; for equal
     * value by name, so that the order does not change from frame to frame. The list has at most {@code limit} lines, the sum counts all.
     */
    static Result rank(List<Stack> stacks, Prices prices, int limit) {
        List<Row> priced = new ArrayList<>(stacks.size());
        long total = 0L;
        int unpriced = 0;
        int stored = 0;
        for (Stack stack : stacks) {
            if (stack.amount() <= 0) continue;
            stored++;
            double unit = prices.unit(stack.ids(), stack.amount());
            if (unit <= 0) {
                unpriced++;
                continue;
            }
            long value = Math.round(unit * stack.amount());
            total += value;
            priced.add(new Row(stack, unit, value));
        }
        priced.sort(Comparator.comparingLong(Row::value).reversed().thenComparing(row -> row.stack().name()));
        int shown = Math.min(Math.max(limit, 0), priced.size());
        return new Result(List.copyOf(priced.subList(0, shown)), total, unpriced, stored);
    }

    /** The calculation for the open sack in the chosen price mode, or null without a window */
    public static Result result() {
        if (!active()) return null;
        ModConfig.SackValueCategory c = ModConfig.INSTANCE.inventory.sacks.sackValue;
        ShopPrices prices = ShopPrices.forSacks(c.mode == ModConfig.SackValueMode.SELL_ORDER);
        return rank(stacks, pricesFrom(prices), c.entries);
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        if (!(FeatureGate.sackValue() || FeatureGate.sackOverview()) || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            leave();
            return;
        }
        String title = screen.getTitle().getString();
        if (screen != openScreen || !title.equals(openTitle)) {
            openScreen = screen;
            openTitle = title;
            sack = isSackTitle(title);
            stacks = List.of();
            sawItems = false;
            logged = false;
            ticks = TICKS_BETWEEN_READS;
            if (sack) {
                ItemValue.prefetch();
                priceTicks = 0;
            }
        }
        if (!sack) return;
        // The price lists refresh themselves when they are old; here we only make sure they are requested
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
                ShokiMod.LOGGER.warn("[SackValue] reading the sack window failed: {}", e.toString());
            }
        }
    }

    private static void leave() {
        hoverSlot = -1;
        if (openScreen == null && !sack) return;
        openScreen = null;
        openTitle = null;
        sack = false;
        stacks = List.of();
        sawItems = false;
    }

    // ------------------------------------------------------------------ Highlighting

    /** The colour in which the entry you point at in the list lights up: the same green as in NPC Shop Values, the field filled evenly */
    private static final int HIGHLIGHT = 0xFF55FF55;

    /** The slot in the sack whose line in the list the pointer is currently on, or -1 */
    private static volatile int hoverSlot = -1;

    /** Set by the box, in every frame: which entry the line under the pointer refers to (-1: none) */
    public static void setHoverSlot(int slot) {
        hoverSlot = slot;
    }

    public static int hoverSlot() {
        return hoverSlot;
    }

    /**
     * Called from the injection in {@code extractSlot}, just before the item in the slot is drawn ({@code SlotBackgroundMixin}): the entry whose line you point at
     * in the list gets an evenly filled field behind it - that way you find it in the sack. Without a pointer on a line the call costs one number comparison per slot. Only
     * slots of the sack, not those of your own inventory.
     */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        int wanted = hoverSlot;
        if (wanted < 0 || slot.index != wanted || slot.container instanceof Inventory || !sack) return;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, HIGHLIGHT);
    }

    // ------------------------------------------------------------------ Reading

    private static void read(AbstractContainerScreen<?> screen) {
        List<Stack> out = new ArrayList<>();
        int items = 0;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            items++;
            Stack read = stackOf(stack, slot.index);
            if (read != null) out.add(read);
        }
        // The slots only fill up after opening: nothing there yet, nothing to read
        if (items == 0) return;
        sawItems = true;
        stacks = List.copyOf(out);
        // Sack overview remembers the contents of this sack (this page) for the list in the tooltip of "Sell Sacks Now"
        if (sack) SackOverview.update(openTitle, stacks);
        // Into the log once per window: how much was read and how much of it had a "Stored:" line. If it says "0 with a Stored line", the wording does not match
        if (!logged) {
            logged = true;
            ShokiMod.LOGGER.info("[SackValue] {}: {} items, {} with a Stored line", openTitle, items, out.size());
            // Plus the first ID of each entry by which the price is looked up: if an item in the sack carries another item's ID (Whale Bait as COMMON_HOOK), you can see it here
            StringBuilder firstIds = new StringBuilder();
            for (Stack s : out) {
                if (firstIds.length() > 0) firstIds.append(", ");
                firstIds.append(s.name()).append('=').append(s.ids().isEmpty() ? "?" : s.ids().get(0));
                if (firstIds.length() > 700) break;
            }
            ShokiMod.LOGGER.info("[SackValue] {}: first price ids: {}", openTitle, firstIds);
        }
    }

    // ------------------------------------------------------------------ Item -> entry

    /**
     * Pure: a gemstone in the gemstone sack as an entry in Fine, or null if the item is none of the tiers Rough, Flawed and Fine. In the gemstone sack the "Stored:" line gives the total Rough count
     * of a type, and the same one for every filter (None, Rough, Flawed, Fine) - only the icon changes. Up to 2.9.18 the number with filter "Fine" was multiplied by the Fine price: 128 million
     * "Fine Aquamarine" for 4914 billion (the user's report 4.12.). Now the entry counts in whole Fine, as Hypixel names it when selling ("20,040x Fine Aquamarine Gemstone"): amount divided by 6.400,
     * name and ID of the Fine tier, colour blue. Less than one Fine gives the amount 0 (the entry is then not in the list).
     */
    static Stack fineGem(int slotIndex, String itemId, String name, long storedRough) {
        String fineId = ItemValue.fineGemId(itemId, name);
        if (fineId == null) return null;
        return new Stack(slotIndex, ItemValue.fineGemName(fineId), "§9", ItemValue.fineCountOfRough(storedRough), List.of(fineId));
    }

    /** The entry behind an item in the window (on the slot with this number), or null if it has no "Stored:" line (buttons, glass panes, page arrows) */
    static Stack stackOf(ItemStack stack, int slotIndex) {
        long amount = storedOf(SkyBlockItems.loreOf(stack));
        if (amount < 0) return null;
        String name = BazaarHelpers.clean(stack.getHoverName().getString());
        // In the gemstone sack "Stored:" gives the total Rough count, whichever filter is selected: the entry counts in whole Fine
        Stack gem = fineGem(slotIndex, SkyBlockItems.idOf(stack), name, amount);
        if (gem != null) return gem;
        // First the item's ID, then whatever the name yields: if the ID has no price, the name may still have one
        Set<String> ids = new LinkedHashSet<>();
        String id = SkyBlockItems.idOf(stack);
        if (id != null) ids.addAll(SkyBlockItems.priceCandidates(id));
        ids.addAll(BazaarIds.candidates(name));
        return new Stack(slotIndex, name, ShopValues.legacyColour(SkyBlockItems.nameColour(stack)), amount, List.copyOf(ids));
    }
}
