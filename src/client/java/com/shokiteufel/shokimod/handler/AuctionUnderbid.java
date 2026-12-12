package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The price for a bid just below the lowest one, to the clipboard.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code AuctionHouseCopyUnderbidPrice}). The rule from there:
 * <ul>
 * <li>In the "Create BIN Auction" window, the item being listed is in slot 13. Its price (lowest BIN times stack size) minus one coin
 * goes to the clipboard, once per item; if no price is known, the clipboard is cleared.</li>
 * <li>In "Auctions Browser", "Manage Auctions" and "Auctions: ..." a key copies the price of the auction under the pointer minus one coin: the line
 * "Buy it now", "Starting bid" or "Top bid" from the description.</li>
 * </ul>
 * The implementation is our own work: Java, the prices are the profit tracker's lowest BINs ({@link ItemValue#LOWEST_BIN}), the key is a key of this
 * mod (rising edge), own wording. One thing differs: the window copies again when reopened with the same item: SkyHanni
 * remembers the last item until a different one.
 */
public final class AuctionUnderbid {

    static final String CREATE_TITLE = "Create BIN Auction";
    /** The slot of the item in the window for listing */
    static final int ITEM_SLOT = 13;
    private static final Pattern PRICE_LINE = Pattern.compile("^(?:Buy it now|Starting bid|Top bid): ([0-9,]+) coins$");
    private static final Pattern BROWSE_TITLE = Pattern.compile("Auctions Browser|Manage Auctions|Auctions: \".*\"?");

    /** Which item was copied last (ID and count), as long as the window is open */
    private static String lastCopied = null;
    private static boolean keyWasDown = false;
    private static boolean fetched = false;

    private AuctionUnderbid() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(AuctionUnderbid::tick);
    }

    private static ModConfig.AuctionHouseHelpersCategory cfg() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.auctions;
    }

    /** One coin below - never below zero */
    static long underbid(long price) {
        return Math.max(0L, price - 1L);
    }

    /** The price from an auction's description ("Buy it now: 1,000,000 coins"), or null. The lines are without colour codes */
    static Long priceInLore(List<String> lore) {
        if (lore == null) return null;
        for (String line : lore) {
            Matcher m = PRICE_LINE.matcher(line.trim());
            if (!m.matches()) continue;
            try {
                return Long.parseLong(m.group(1).replace(",", ""));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** Is this a window in which the key applies? */
    static boolean isBrowseTitle(String title) {
        return title != null && BROWSE_TITLE.matcher(title).matches();
    }

    /** The lowest BIN of an item times the count, or -1 if it is not known */
    static long totalPrice(String itemId, int count) {
        if (itemId == null || count <= 0) return -1L;
        for (String candidate : SkyBlockItems.priceCandidates(itemId)) {
            Double bin = ItemValue.LOWEST_BIN.get(candidate);
            if (bin != null && bin > 0) return Math.round(bin * count);
        }
        return -1L;
    }

    private static String cleanTitle(AbstractContainerScreen<?> screen) {
        return TextCodes.strip(screen.getTitle().getString()).trim();
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.auctionUnderbid() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            lastCopied = null;
            keyWasDown = false;
            fetched = false;
            return;
        }
        String title = cleanTitle(screen);
        if (title.equals(CREATE_TITLE)) {
            keyWasDown = false;
            if (cfg().autoCopyUnderbid) copyForCreate(client, screen);
            return;
        }
        lastCopied = null;
        fetched = false;
        if (!cfg().hasCopyKey() || !isBrowseTitle(title)) {
            keyWasDown = false;
            return;
        }
        boolean down = ShortcutHandler.isDown(cfg().copyUnderbidKey);
        if (down && !keyWasDown) copyHovered(client, screen);
        keyWasDown = down;
    }

    /** The item in the window for listing: copy once per item */
    private static void copyForCreate(Minecraft client, AbstractContainerScreen<?> screen) {
        if (!fetched) {
            fetched = true;
            ItemValue.LOWEST_BIN.prefetch();
        }
        if (screen.getMenu().slots.size() <= ITEM_SLOT) return;
        ItemStack stack = screen.getMenu().slots.get(ITEM_SLOT).getItem();
        if (stack.isEmpty()) return;
        String id = SkyBlockItems.idOf(stack);
        if (id == null) return;
        String key = id + "x" + stack.getCount();
        if (key.equals(lastCopied)) return;
        long total = totalPrice(id, stack.getCount());
        // Without a price the list may just not be there yet: then try again on the next tick, do not clear right away
        if (total <= 0 && !ItemValue.LOWEST_BIN.ready()) return;
        lastCopied = key;
        if (total <= 0) {
            client.keyboardHandler.setClipboard("");
            tell(client, Component.literal("No lowest BIN price is known for " + TextCodes.strip(stack.getHoverName().getString())
                    + " - your clipboard is empty.").withStyle(ChatFormatting.GRAY));
            return;
        }
        copy(client, underbid(total));
    }

    /** The auction under the pointer: its price minus one coin */
    private static void copyHovered(Minecraft client, AbstractContainerScreen<?> screen) {
        Slot slot = ((AbstractContainerScreenAccessor) screen).shokimod$hoveredSlot();
        if (slot == null) return;
        Long price = priceInLore(SkyBlockItems.loreOf(slot.getItem()));
        if (price == null) return;
        copy(client, underbid(price));
    }

    private static void copy(Minecraft client, long price) {
        client.keyboardHandler.setClipboard(Long.toString(price));
        tell(client, Component.literal("Copied " + String.format(Locale.US, "%,d", price) + " to your clipboard (one coin below the price).")
                .withStyle(ChatFormatting.WHITE));
        ShokiMod.LOGGER.info("[Auction] copied underbid price {}", price);
    }

    private static void tell(Minecraft client, Component text) {
        if (client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA).append(text));
    }
}
