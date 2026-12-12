package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ColourText;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.EivCalculator;
import com.shokiteufel.shokimod.util.EivData;
import com.shokiteufel.shokimod.util.EivLive;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Inventory > Auction house > Highlight Auctions and Highlight Underbid Auctions: In the "Manage Auctions" window your own auctions are coloured.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code AuctionsHighlighter}). The rule comes from there: In the window titled "Manage Auctions" every one of your own
 * entries gets a colour based on its description - "Status: Sold!" the colour for sold, "Status: Expired!" the one for expired; otherwise, with
 * Underbid switched on, the line "Buy it now: N coins": if N is greater than the estimated value of the item (the total of Estimated Item Value), the auction is underbid
 * (SkyHanni: "underbid own lowest BIN auctions that are outbid"). An item without a known value is not coloured.
 *
 * The implementation is our own work: Java, the decision per slot is a pure value ({@link #markOf}) derived from the description without colour codes, drawing is done
 * via {@link WindowHighlights} (free colours, injection before the item), the value comes from the calculator of Estimated Item Value ({@link EivCalculator}) and is
 * only calculated where the description names a Buy It Now price. Three deviations from SkyHanni: "Highlight Underbid Auctions" also applies without "Highlight
 * Auctions" (in SkyHanni it sits inside it), the estimated value is multiplied by the stack size (the Buy It Now price applies to the whole stack),
 * and a value of zero or less (no price known) counts as not determinable.
 */
public final class AuctionHighlights {

    /** The title of the window with your own auctions */
    static final String TITLE = "Manage Auctions";
    static final String STATUS_SOLD = "Status: Sold!";
    static final String STATUS_EXPIRED = "Status: Expired!";
    private static final Pattern BUY_IT_NOW = Pattern.compile("^Buy it now: ([\\d,]+) coins$");
    /** Re-read every ten ticks: The slots arrive gradually after opening, and prices move slowly */
    private static final int TICKS_BETWEEN_READS = 10;

    /** How a slot is marked */
    enum Mark {
        NONE,
        SOLD,
        EXPIRED,
        UNDERBID
    }

    private static boolean open = false;
    private static int ticks = 0;
    private static boolean failedOnce = false;

    private AuctionHighlights() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(AuctionHighlights::tick);
    }

    private static ModConfig.AuctionHouseHelpersCategory cfg() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.auctions;
    }

    // ------------------------------------------------------------------ pure parts

    /** The Buy It Now price from the description ("Buy it now: 1,000,000 coins"), or -1. The lines are without colour codes */
    static long buyItNowIn(List<String> lore) {
        if (lore == null) return -1L;
        for (String line : lore) {
            if (line == null) continue;
            Matcher m = BUY_IT_NOW.matcher(line.trim());
            if (!m.matches()) continue;
            try {
                return Long.parseLong(m.group(1).replace(",", ""));
            } catch (NumberFormatException e) {
                return -1L;
            }
        }
        return -1L;
    }

    /**
     * How the auction with this description is marked. First the status (sold before expired), and only if the corresponding colour is on; a sold
     * or expired auction is never "underbid". Otherwise, with Underbid switched on, the Buy It Now price against the estimated value.
     *
     * @param lore      the description, line by line without colour codes
     * @param statuses  whether sold and expired are coloured (Highlight Auctions)
     * @param underbid  whether underbid ones are coloured (Highlight Underbid Auctions)
     * @param estimate  the estimated value of the item in coins, or null if it cannot be determined; only asked for if the description names a
     *                  Buy It Now price and Underbid is on
     */
    static Mark markOf(List<String> lore, boolean statuses, boolean underbid, Supplier<Double> estimate) {
        if (lore == null || lore.isEmpty() || (!statuses && !underbid)) return Mark.NONE;
        boolean sold = false;
        boolean expired = false;
        for (String line : lore) {
            if (line == null) continue;
            String t = line.trim();
            if (t.equals(STATUS_SOLD)) sold = true;
            else if (t.equals(STATUS_EXPIRED)) expired = true;
        }
        if (sold) return statuses ? Mark.SOLD : Mark.NONE;
        if (expired) return statuses ? Mark.EXPIRED : Mark.NONE;
        if (!underbid) return Mark.NONE;
        long price = buyItNowIn(lore);
        if (price < 0L) return Mark.NONE;
        Double value = estimate == null ? null : estimate.get();
        // Equal is not underbid; without a value nothing is coloured
        return value != null && price > value ? Mark.UNDERBID : Mark.NONE;
    }

    /** The colour (RGB) for a marking from the settings; -1 for {@link Mark#NONE} */
    static int rgbOf(Mark mark, ModConfig.AuctionHouseHelpersCategory c) {
        return switch (mark) {
            case SOLD -> ColourText.rgb(c.soldColour, 0x55FF55);
            case EXPIRED -> ColourText.rgb(c.expiredColour, 0xFF5555);
            case UNDERBID -> ColourText.rgb(c.underbidColour, 0xFFAA00);
            case NONE -> -1;
        };
    }

    static boolean isManageTitle(String title) {
        return TITLE.equals(title);
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        if (!FeatureGate.auctionHighlights() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            leave();
            return;
        }
        String title = TextCodes.strip(screen.getTitle().getString()).trim();
        if (!isManageTitle(title)) {
            leave();
            return;
        }
        if (open && ++ticks < TICKS_BETWEEN_READS) return;
        open = true;
        ticks = 0;
        read(screen);
    }

    /** The window is closed (or the feature off): the markings are removed */
    private static void leave() {
        if (open || WindowHighlights.colourCount() > 0) {
            open = false;
            ticks = 0;
            WindowHighlights.clearColours();
        }
    }

    /** Read the window and mark every slot anew */
    private static void read(AbstractContainerScreen<?> screen) {
        ModConfig.AuctionHouseHelpersCategory c = cfg();
        WindowHighlights.clearColours();
        if (c.highlightUnderbid) {
            // The calculator and the price lists refresh themselves when they are old
            EivData.prefetch();
            ItemValue.prefetch();
        }
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            Mark mark = markOf(SkyBlockItems.loreOf(stack), c.highlightAuctions, c.highlightUnderbid, () -> estimatedValue(stack));
            int rgb = rgbOf(mark, c);
            if (rgb >= 0) WindowHighlights.markColour(slot.index, 0xFF000000 | rgb);
        }
    }

    /** The estimated value of the item (total of Estimated Item Value times stack size), or null if it cannot be determined */
    private static Double estimatedValue(ItemStack stack) {
        try {
            EivCalculator.Subject subject = EivLive.subjectOf(stack);
            if (subject == null) return null;
            EivCalculator calculator = new EivCalculator(EivLive.INSTANCE, EstimatedItemValue.options(ModConfig.INSTANCE.inventory.itemValue));
            double total = calculator.calculate(subject).total();
            return total > 0.0 ? total * Math.max(1, stack.getCount()) : null;
        } catch (RuntimeException e) {
            // An item with strange data must not break the tick; once into the log
            if (!failedOnce) {
                failedOnce = true;
                ShokiMod.LOGGER.warn("[ShokiMod] Highlight Underbid Auctions failed for {}: {}", stack.getHoverName().getString(), e.toString());
            }
            return null;
        }
    }
}
