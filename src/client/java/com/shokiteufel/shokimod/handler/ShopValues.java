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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * NPC Shop Values: reads the window of a merchant (SkyMart, Pesthunter's Wares, Fear Mongerer, Agatha's Shop, Miria's Shop, Junker Joel, Grand Bakery, Bits Shop, Moby) and works out the list per currency
 * ({@link ShopValue}); the box next to it is drawn by {@code ShopValueHud}.
 *
 * A feature of its own, not one of the 26.3 transition: only its own switch is asked ({@link FeatureGate#shopValue()}). On opening it is read every tick until the slots
 * are filled, after that every ten ticks - the prices move slowly, the descriptions not at all. One page of the window is its own window: "(1/2)" and
 * "(2/2)" are each calculated separately, the list applies to what you are currently seeing.
 */
public final class ShopValues {

    private static final int TICKS_BETWEEN_READS = 10;
    private static final int TICKS_BETWEEN_PRICE_LOADS = 200;
    /** "Enchanted Seeds x16": the amount is sometimes in the name */
    private static final Pattern NAME_AMOUNT = Pattern.compile("^(.+?)\\s+x(\\d[\\d,]*)$");

    private static Object openScreen = null;
    private static String openTitle = null;
    private static ShopValue.Shop shop = null;
    private static volatile List<ShopValue.Section> sections = List.of();
    private static int ticks = TICKS_BETWEEN_READS;
    private static int priceTicks = 0;
    private static boolean sawItems = false;
    private static boolean logged = false;
    private static boolean failedOnce = false;

    private ShopValues() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ShopValues::tick);
    }

    // ------------------------------------------------------------------ Questions about the state

    /** Is the window of a merchant with a list open right now? */
    public static boolean active() {
        return shop != null;
    }

    /** The lists for the open window, one per currency; empty as long as nothing has been read yet */
    public static List<ShopValue.Section> sections() {
        return sections;
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        if (!FeatureGate.shopValue() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            leave();
            return;
        }
        String title = screen.getTitle().getString();
        if (screen != openScreen || !title.equals(openTitle)) {
            openScreen = screen;
            openTitle = title;
            shop = ShopValue.shopOf(title);
            sections = List.of();
            sawItems = false;
            logged = false;
            ticks = TICKS_BETWEEN_READS;
            if (shop != null) {
                ItemValue.prefetch();
                priceTicks = 0;
            }
        }
        if (shop == null) return;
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
                ShokiMod.LOGGER.warn("[ShopValue] reading the shop window failed: {}", e.toString());
            }
        }
    }

    private static void leave() {
        hoverSlot = -1;
        if (openScreen == null && shop == null) return;
        openScreen = null;
        openTitle = null;
        shop = null;
        sections = List.of();
        sawItems = false;
    }

    // ------------------------------------------------------------------ Highlighting

    /** The colour in which the item you point at in the list lights up: the same green as in the Order helper, the field filled evenly */
    private static final int HIGHLIGHT = 0xFF55FF55;

    /** The slot in the window whose line in the list the pointer is currently on, or -1 */
    private static volatile int hoverSlot = -1;

    /** Set by the box, in every frame: which item the line under the pointer refers to (-1: none) */
    public static void setHoverSlot(int slot) {
        hoverSlot = slot;
    }

    public static int hoverSlot() {
        return hoverSlot;
    }

    /**
     * Called from the injection in {@code extractSlot}, just before the item in the slot is drawn ({@code SlotBackgroundMixin}): the item whose line you point at in the
     * list gets an evenly filled field behind it. Without a pointer on a line the call costs one number comparison per slot. Only slots of the merchant's
     * window, not those of your own inventory.
     */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        int wanted = hoverSlot;
        if (wanted < 0 || slot.index != wanted || slot.container instanceof Inventory || shop == null) return;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, HIGHLIGHT);
    }

    // ------------------------------------------------------------------ Reading

    private static void read(AbstractContainerScreen<?> screen) {
        List<ShopValue.Offer> offers = new ArrayList<>();
        int items = 0;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            items++;
            ShopValue.Offer offer = offerOf(stack, slot.index);
            if (offer != null) offers.add(offer);
        }
        // The slots only fill up after opening: nothing there yet, nothing to calculate
        if (items == 0) return;
        sawItems = true;

        ModConfig.ShopValueCategory c = ModConfig.INSTANCE.inventory.shopValue;
        ShopPrices prices = new ShopPrices(c.source == ModConfig.ShopValueSource.SELL_OFFER);
        List<ShopValue.Section> out = new ArrayList<>(shop.currencies().size());
        int ranked = 0;
        for (ShopValue.Currency currency : shop.currencies()) {
            List<ShopValue.Row> rows = ShopValue.rank(currency, offers, prices, c.subtractMaterials, c.entries);
            ranked += rows.size();
            out.add(new ShopValue.Section(currency, rows));
        }
        sections = out;
        // Into the log once per window: how much was read and how much of it was priced. If it says "0 with a cost", the wording of the cost does not match; "0 listed" with
        // many costs means: no prices
        if (!logged) {
            logged = true;
            ShokiMod.LOGGER.info("[ShopValue] {}: {} items, {} with a cost, {} listed", openTitle, items, offers.size(), ranked);
        }
    }

    // ------------------------------------------------------------------ Item -> offer

    /** The offer behind an item in the window (on the slot with this number), or null if it has no cost line (glass panes, buttons, page arrows) */
    static ShopValue.Offer offerOf(ItemStack stack, int slotIndex) {
        List<ShopValue.Cost> costs = ShopValue.readCosts(SkyBlockItems.loreOf(stack));
        if (costs.isEmpty()) return null;

        String raw = BazaarHelpers.clean(stack.getHoverName().getString());
        String name = raw;
        int amount = Math.max(1, stack.getCount());
        Matcher m = NAME_AMOUNT.matcher(raw);
        if (m.matches()) {
            name = m.group(1);
            try {
                amount = Math.max(1, Integer.parseInt(m.group(2).replace(",", "")));
            } catch (NumberFormatException e) {
                // stays with the count of the stack
            }
        }

        // First the item's ID, then whatever the name yields: if the ID has no price, the name may still have one
        Set<String> ids = new LinkedHashSet<>();
        String id = SkyBlockItems.idOf(stack);
        if (id != null) ids.addAll(SkyBlockItems.priceCandidates(id));
        ids.addAll(BazaarIds.candidates(name));
        return new ShopValue.Offer(name, legacyColour(SkyBlockItems.nameColour(stack)), amount, List.copyOf(ids), costs, slotIndex);
    }

    /** The sixteen colours of the colour codes 0 to f, in this order */
    private static final int[] LEGACY_RGB = {
            0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
            0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

    /** The colour code ("§9") for the colour of a name - the closest of the sixteen by colour distance; without a colour "§f" */
    static String legacyColour(int argb) {
        if (argb == 0) return "§f";
        int rgb = argb & 0xFFFFFF;
        int best = 15;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 0; i < LEGACY_RGB.length; i++) {
            long dr = ((rgb >> 16) & 0xFF) - ((LEGACY_RGB[i] >> 16) & 0xFF);
            long dg = ((rgb >> 8) & 0xFF) - ((LEGACY_RGB[i] >> 8) & 0xFF);
            long db = (rgb & 0xFF) - (LEGACY_RGB[i] & 0xFF);
            long distance = dr * dr + dg * dg + db * db;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return "§" + Character.forDigit(best, 16);
    }
}
