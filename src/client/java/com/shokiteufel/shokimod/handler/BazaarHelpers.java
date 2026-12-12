package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.render.hud.HudNumbers;
import com.shokiteufel.shokimod.util.BazaarIds;
import com.shokiteufel.shokimod.util.BazaarLive;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ItemValue.BazaarPrice;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The helpers for trading in the bazaar: Purchase helper, Order helper, Best sell method and the clipboard after a cancelled buy order.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code BazaarApi}, {@code BazaarOrderHelper}, {@code BazaarBestSellMethod},
 * {@code BazaarCancelledBuyOrderClipboard}, {@code BazaarOrderApi}). The rules from there:
 * <ul>
 * <li><b>Purchase helper:</b> The item searched for is marked green in the bazaar lists (slots 9 to 44); it is the name that was searched for. It
 * turns off once you have bought it or placed an order for it ("[Bazaar] Bought ...", "Buy Order Setup! ...").</li>
 * <li><b>Order helper:</b> In "Your Bazaar Orders" (and the list with the group) every order is called "BUY Name" or "SELL Name"; the description states
 * the amount, "Filled: x/y (z%)", "You have n items to claim!" and "Price per unit: p coins". An order with "100%!" is done (green); a buy order below
 * the best buy order or a sell offer above the cheapest offer is outbid (gold). Since 2.6.10 the fields are filled evenly and opaquely, as
 * in SkyHanni ({@code Slot.highlight}), no longer translucent with a hard border.</li>
 * <li><b>Order icons</b> (idea from Skyblocker, LGPL-3.0-or-later, {@code BazaarHelper}): a small symbol at the top left of an order's field - yellow percent sign
 * if something has already been bought and is ready to claim, green check mark at one hundred percent, yellow alarm clock for "Expires in ...", red one for "Expired!"
 * ({@link #iconFor}).</li>
 * <li><b>Best sell method:</b> In a product's window (slot 10 "Buy Instantly", slot 13 the item) it shows how much you lose by selling instantly compared with an
 * offer of your own: (cheapest offer - best buy order) times the amount in the inventory.</li>
 * <li><b>Cancelled buy order clipboard:</b> In "Order options" slot 11 ("Cancel Order") names the missing items ("... from 50x missing items."). After
 * "[Bazaar] Cancelled! Refunded N coins from cancelling Buy Order!" a clickable line appears; the click searches for the item in the bazaar again, the amount is in the
 * clipboard.</li>
 * </ul>
 * The implementation is our own work: Java, the markings via {@link WindowHighlights} (injection before the item), the prices from the bazaar prices of the
 * profit tracker, which order is meant is remembered by the pointer (instead of a click event), the line's click goes through {@code /shoki bzreorder}, own wording.
 */
public final class BazaarHelpers {

    private static final int TICKS_BETWEEN_READS = 5;

    private static final Pattern ORDER_NAME = Pattern.compile("^(BUY|SELL) (.+)$");
    private static final Pattern ORDER_AMOUNT = Pattern.compile("^(?:Order|Offer) amount: ([\\d,]+)x$");
    private static final Pattern FILLED = Pattern.compile("^Filled: ([\\d,.kKmMbB]+)/[\\d,.kKmMbB]+ (\\S+)$");
    private static final Pattern CLAIMABLE = Pattern.compile("^You have ([\\d,]+) items? to claim!$");
    /** The percentage from the "Filled:" line - with and without brackets and exclamation mark ("12/64 18%", "1,200/2,000 (62%)", "64/64 100%!"), as in Skyblocker */
    private static final Pattern FILLED_PERCENT = Pattern.compile("^Filled: \\S+ \\(?([\\d.]+)%\\)?!?$");
    /** The last line of an order for which something is ready to claim */
    private static final String CLAIM_LINE = "Click to claim!";
    private static final Pattern PRICE_PER_UNIT = Pattern.compile("^Price per unit: ([\\d,.]+) coins$");
    /**
     * The number before "x missing items." at the end of a line, no matter what precedes it: The description wraps differently depending on the width
     * ("from 50x missing items.", "22x missing items.", "coins from 2,000x missing items.").
     */
    private static final Pattern MISSING = Pattern.compile("(?:^|\\s)([\\d,]+)x missing items\\.$");
    private static final Pattern CANCELLED = Pattern.compile("^\\[Bazaar] Cancelled! Refunded ([\\d,.]+) coins from cancelling Buy Order!$");
    private static final Pattern TRANSACTION = Pattern.compile(
            "^\\[Bazaar] (?:Bought|Buy Order Setup!|Sold|Sell Offer Setup!|Order Flipped!) [\\d,]+x (.+) for [\\d,.]+ coins.*$");
    private static final Pattern SEARCH_COMMAND = Pattern.compile("^(?:bz|bazaar)\\s+(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ORDERS_TITLE = Pattern.compile("Your Bazaar Orders|Co-op Bazaar Orders");
    private static final Pattern BAZAAR_TITLE = Pattern.compile(
            "Bazaar ➜ .*|How many do you want\\?|How much do you want to pay\\?|Confirm Buy Order|Confirm Instant Buy|At what price are you selling\\?|Confirm Sell Offer|Order options");

    /** The slots in which the bazaar lists show their items (SkyHanni: 9 to 44) */
    static final int LIST_FIRST = 9;
    static final int LIST_LAST = 44;
    private static final int BUY_INSTANTLY_SLOT = 10;
    private static final int PRODUCT_SLOT = 13;
    private static final int CANCEL_SLOT = 11;

    /** An order from "Your Bazaar Orders" */
    record Order(boolean buy, String product, int amount, boolean full, int claimable, double pricePerUnit) {
    }

    /** What the "Cancel Order" window named and what is needed afterwards when re-ordering */
    record Reorder(String product, int amount, String refunded) {
    }

    private static String searched = null;
    private static int ticks = 0;
    private static String lastTitle = null;
    /** The order of the list last seen under the pointer: it is the one meant by the next click */
    private static String hoveredOrderProduct = null;
    /** The order whose "Order options" window is currently open, and what it lists as missing */
    private static String optionProduct = null;
    private static int latestAmount = -1;
    private static Reorder pending = null;
    private static String sellDifference = null;

    private BazaarHelpers() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(BazaarHelpers::tick);
        // Remember a search with /bz or /bazaar: the Purchase helper goes by it
        ClientSendMessageEvents.COMMAND.register(BazaarHelpers::onCommand);
        // Order prices: the price lines below an order
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> addOrderPrices(stack, lines));
    }

    private static ModConfig.BazaarHelpersCategory cfg() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.bazaar;
    }

    // ------------------------------------------------------------------ pure parts

    static String clean(String text) {
        return text == null ? "" : TextCodes.strip(text).trim();
    }

    private static int number(String text) {
        try {
            return Integer.parseInt(text.replace(",", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** An order from name ("BUY Wheat") and the lines below it, all without colour codes; null if it is not an order or amount or price are missing */
    static Order parseOrder(String name, List<String> lore) {
        Matcher n = ORDER_NAME.matcher(name == null ? "" : name.trim());
        if (!n.matches()) return null;
        int amount = -1;
        double price = -1;
        boolean full = false;
        int claimable = 0;
        for (String raw : lore) {
            String line = raw.trim();
            Matcher a = ORDER_AMOUNT.matcher(line);
            if (a.matches()) {
                amount = number(a.group(1));
                continue;
            }
            Matcher p = PRICE_PER_UNIT.matcher(line);
            if (p.matches()) {
                try {
                    price = Double.parseDouble(p.group(1).replace(",", ""));
                } catch (NumberFormatException e) {
                    // stays -1
                }
                continue;
            }
            Matcher f = FILLED.matcher(line);
            if (f.matches()) {
                full = f.group(2).equals("100%!");
                continue;
            }
            Matcher c = CLAIMABLE.matcher(line);
            if (c.matches()) claimable = number(c.group(1));
        }
        if (amount < 0 || price < 0) return null;
        return new Order(n.group(1).equals("BUY"), n.group(2), amount, full, claimable, price);
    }

    /** The last line that says something (the description may have empty lines at the end), or null */
    private static String lastLine(List<String> lore) {
        for (int i = lore.size() - 1; i >= 0; i--) {
            String line = lore.get(i) == null ? "" : lore.get(i).trim();
            if (!line.isEmpty()) return line;
        }
        return null;
    }

    /**
     * Which small symbol an order gets (Order icons) - the rules of Skyblocker's {@code BazaarHelper}: If something is ready to claim (the last line is
     * "Click to claim!") and it says "Filled: ... n%", it is a percent sign below one hundred percent and a check mark at one hundred. Otherwise: "Expired!" is a
     * red alarm clock, "Expires in ..." a yellow one. All without colour codes.
     *
     * @return {@link WindowHighlights#ICON_PART}, {@link WindowHighlights#ICON_FULL}, {@link WindowHighlights#ICON_EXPIRING}, {@link WindowHighlights#ICON_EXPIRED}
     *         or 0
     */
    static int iconFor(List<String> lore) {
        if (lore == null || lore.isEmpty()) return 0;
        if (CLAIM_LINE.equals(lastLine(lore))) {
            for (String raw : lore) {
                Matcher m = FILLED_PERCENT.matcher(raw == null ? "" : raw.trim());
                if (!m.matches()) continue;
                try {
                    return Double.parseDouble(m.group(1)) < 100 ? WindowHighlights.ICON_PART : WindowHighlights.ICON_FULL;
                } catch (NumberFormatException e) {
                    break;
                }
            }
        }
        for (String raw : lore) {
            if (raw != null && raw.trim().equals("Expired!")) return WindowHighlights.ICON_EXPIRED;
        }
        for (String raw : lore) {
            if (raw != null && raw.trim().startsWith("Expires in")) return WindowHighlights.ICON_EXPIRING;
        }
        return 0;
    }

    /** Is this slot named ("BUY Name", "SELL Name") such that it is an order? The glass panes and buttons in the window are not */
    static boolean isOrderName(String name) {
        return name != null && ORDER_NAME.matcher(name.trim()).matches();
    }

    /** How an order is marked: done green, outbid gold, otherwise not at all (0) */
    static int colourFor(Order order, BazaarPrice price) {
        if (order.full()) return WindowHighlights.GREEN;
        if (price == null) return 0;
        boolean outbid = order.buy()
                ? price.highestBid() > 0 && order.pricePerUnit() < price.highestBid()
                : price.cheapestOffer() > 0 && order.pricePerUnit() > price.cheapestOffer();
        return outbid ? WindowHighlights.GOLD : 0;
    }

    /** How many items are listed as missing when cancelling, or -1 */
    static int missingAmount(List<String> lore) {
        for (String raw : lore) {
            Matcher m = MISSING.matcher(raw.trim());
            if (m.find()) return number(m.group(1));
        }
        return -1;
    }

    /** The search from a command ("bz coal", "bazaar Enchanted Coal"), otherwise null */
    static String searchIn(String command) {
        if (command == null) return null;
        Matcher m = SEARCH_COMMAND.matcher(command.trim());
        if (!m.matches()) return null;
        String text = m.group(1).trim();
        return text.isEmpty() ? null : text;
    }

    /** The name carried by a line of the list is the one searched for (ignoring case) */
    static boolean matchesSearch(String slotName, String search) {
        return search != null && !search.isEmpty() && clean(slotName).equalsIgnoreCase(search.trim());
    }

    /** The item named by a buy or sell line in chat, otherwise null */
    static String transactionItem(String plain) {
        if (plain == null) return null;
        Matcher m = TRANSACTION.matcher(plain.trim());
        return m.matches() ? m.group(1).trim() : null;
    }

    /** The refund from Hypixel's cancel line ("12,345"), otherwise null */
    static String refundedIn(String plain) {
        if (plain == null) return null;
        Matcher m = CANCELLED.matcher(plain.trim());
        return m.matches() ? m.group(1) : null;
    }

    /** The text of the box: "Name sell difference: 1.2m coins" */
    static String sellDifferenceText(String name, double cheapestOffer, double highestBid, int having) {
        if (having <= 0) return null;
        double diff = (cheapestOffer - highestBid) * having;
        return "§f" + name + "§7 sell difference: §6" + ItemValue.format(diff) + " coins";
    }

    /** Is the window named such that it is a bazaar window? */
    static boolean isBazaarTitle(String title) {
        return title != null && (BAZAAR_TITLE.matcher(title).matches() || ORDERS_TITLE.matcher(title).matches());
    }

    static boolean isOrdersTitle(String title) {
        return title != null && ORDERS_TITLE.matcher(title).matches();
    }

    /** A price in coins: whole from a thousand, below that with one decimal - without ".0" ('550', '4.5', '12,346') */
    static String coins(double value) {
        if (value >= 1000) return String.format(Locale.US, "%,.0f", value);
        String text = String.format(Locale.US, "%.1f", value);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }

    /**
     * The lines below an order: the highest buy order ("Bazaar Buy"), the cheapest offer ("Bazaar Sell") and what an NPC pays. A line
     * is omitted if the number does not exist.
     */
    static List<String> priceLines(BazaarPrice price, double npc) {
        return priceLines(price, npc, false);
    }

    /**
     * Like {@link #priceLines(BazaarPrice, double)}; with {@code bold} the number is bold ("§6Bazaar Buy: §6§l550", HUD > Bold numbers). The text without
     * {@code bold} is the same as always: bold exists only in the display (tooltip), not in {@link #coins}.
     */
    static List<String> priceLines(BazaarPrice price, double npc, boolean bold) {
        String style = bold ? "§l" : "";
        List<String> out = new ArrayList<>(3);
        if (price != null && price.highestBid() > 0) out.add("§6Bazaar Buy: §6" + style + coins(price.highestBid()));
        if (price != null && price.cheapestOffer() > 0) out.add("§6Bazaar Sell: §6" + style + coins(price.cheapestOffer()));
        if (npc > 0) out.add("§6NPC Sell: §6" + style + coins(npc));
        return out;
    }

    /** Are there already bazaar prices below the item (from another mod)? Lines without colour codes */
    static boolean hasPriceLines(List<String> plain) {
        for (String line : plain) {
            if (line == null) continue;
            String t = line.trim();
            if (t.startsWith("Bazaar Buy") || t.startsWith("Bazaar Sell")) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ State

    public static String searched() {
        return searched;
    }

    /** The text of the "Best sell method" box, or null if there is nothing to say right now */
    public static String sellDifference() {
        return sellDifference;
    }

    static void resetForTest() {
        searched = null;
        ticks = 0;
        lastTitle = null;
        hoveredOrderProduct = null;
        optionProduct = null;
        latestAmount = -1;
        pending = null;
        sellDifference = null;
        WindowHighlights.clear();
    }

    private static void onCommand(String command) {
        if (!FeatureGate.bazaarHelpers() || !cfg().purchaseHelper) return;
        String search = searchIn(command);
        if (search != null) searched = search;
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        if (!FeatureGate.bazaarHelpers() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            leaveWindow();
            return;
        }
        String title = clean(screen.getTitle().getString());
        boolean changed = !title.equals(lastTitle);
        if (changed) {
            // From the list of orders to "Order options": the order under the pointer is the one meant
            if ("Order options".equals(title) && isOrdersTitle(lastTitle) && hoveredOrderProduct != null) {
                optionProduct = hoveredOrderProduct;
            }
            lastTitle = title;
            ticks = 0;
            WindowHighlights.clear();
            sellDifference = null;
            latestAmount = "Order options".equals(title) ? -1 : latestAmount;
        }
        if (!isBazaarTitle(title)) {
            WindowHighlights.clear();
            sellDifference = null;
            return;
        }
        if (isOrdersTitle(title)) rememberHoveredOrder(screen);
        if (!changed && ++ticks < TICKS_BETWEEN_READS) return;
        ticks = 0;
        read(client, screen, title);
    }

    private static void leaveWindow() {
        if (lastTitle != null || WindowHighlights.count() > 0 || WindowHighlights.iconCount() > 0 || sellDifference != null) {
            lastTitle = null;
            WindowHighlights.clear();
            sellDifference = null;
        }
    }

    private static void rememberHoveredOrder(AbstractContainerScreen<?> screen) {
        Slot slot = ((AbstractContainerScreenAccessor) screen).shokimod$hoveredSlot();
        if (slot == null || slot.container instanceof Inventory) return;
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return;
        Matcher m = ORDER_NAME.matcher(clean(stack.getHoverName().getString()));
        if (m.matches()) hoveredOrderProduct = m.group(2);
    }

    /** Read the window: set markings, fill the box, remember the missing amount */
    private static void read(Minecraft client, AbstractContainerScreen<?> screen, String title) {
        List<Slot> slots = screen.getMenu().slots;
        ModConfig.BazaarHelpersCategory c = cfg();
        WindowHighlights.clear();

        if (c.purchaseHelper && searched != null) {
            for (Slot slot : slots) {
                if (slot.container instanceof Inventory || slot.index < LIST_FIRST || slot.index > LIST_LAST) continue;
                ItemStack stack = slot.getItem();
                if (!stack.isEmpty() && matchesSearch(stack.getHoverName().getString(), searched)) {
                    WindowHighlights.mark(slot.index, WindowHighlights.GREEN);
                }
            }
        }
        // As long as an order list is open, the bazaar is fetched fresh - otherwise prices up to ten minutes old would be shown here
        boolean orders = isOrdersTitle(title);
        if ((c.orderHelper || c.orderPrices) && orders) BazaarLive.wanted();
        if ((c.orderHelper || c.orderIcons) && orders) {
            for (Slot slot : slots) {
                if (slot.container instanceof Inventory) continue;
                ItemStack stack = slot.getItem();
                if (stack.isEmpty()) continue;
                String name = clean(stack.getHoverName().getString());
                List<String> lore = SkyBlockItems.loreOf(stack);
                if (c.orderHelper) {
                    Order order = parseOrder(name, lore);
                    if (order != null) {
                        int colour = colourFor(order, priceOf(stack, order.product()));
                        if (colour != 0) WindowHighlights.mark(slot.index, colour);
                    }
                }
                if (c.orderIcons && isOrderName(name)) {
                    int icon = iconFor(lore);
                    if (icon != 0) WindowHighlights.markIcon(slot.index, icon);
                }
            }
        }
        if (c.bestSellMethod) readProduct(client, slots);
        if (c.cancelledBuyOrderClipboard && "Order options".equals(title)) readCancel(slots);
    }

    /** The bazaar price for an order: from the item's ID, otherwise from the name */
    private static BazaarPrice priceOf(ItemStack stack, String product) {
        String id = SkyBlockItems.idOf(stack);
        if (id != null) {
            BazaarPrice p = ItemValue.bazaarPrice(id);
            if (p != null) return p;
        }
        for (String candidate : BazaarIds.candidates(product)) {
            BazaarPrice p = ItemValue.bazaarPrice(candidate);
            if (p != null) return p;
        }
        return null;
    }

    private static String idOfProduct(ItemStack stack, String name) {
        String id = SkyBlockItems.idOf(stack);
        if (id != null && ItemValue.bazaarPrice(id) != null) return id;
        for (String candidate : BazaarIds.candidates(name)) {
            if (ItemValue.bazaarPrice(candidate) != null) return candidate;
        }
        return null;
    }

    /** Order prices: write below an order of the list what its item costs in the bazaar - also for shards, essences and books */
    private static void addOrderPrices(ItemStack stack, List<Component> lines) {
        if (lines == null || !FeatureGate.bazaarHelpers() || !cfg().orderPrices || !isOrdersTitle(lastTitle)) return;
        Matcher m = ORDER_NAME.matcher(clean(stack.getHoverName().getString()));
        if (!m.matches()) return;
        List<String> plain = new ArrayList<>(lines.size());
        for (Component line : lines) plain.add(clean(line.getString()));
        if (hasPriceLines(plain)) return;
        String id = idOfProduct(stack, m.group(2));
        if (id == null) return;
        BazaarPrice price = ItemValue.bazaarPrice(id);
        if (price == null) return;
        for (String line : priceLines(price, ItemNames.npcSellPrice(id), HudNumbers.bold())) lines.add(Component.literal(line));
    }

    /** A product's window: slot 10 "Buy Instantly", slot 13 the item - then the difference between instant selling and an offer */
    private static void readProduct(Minecraft client, List<Slot> slots) {
        sellDifference = null;
        if (slots.size() <= PRODUCT_SLOT) return;
        if (!clean(slots.get(BUY_INSTANTLY_SLOT).getItem().getHoverName().getString()).equals("Buy Instantly")) return;
        ItemStack product = slots.get(PRODUCT_SLOT).getItem();
        if (product.isEmpty()) return;
        BazaarLive.wanted();
        String name = clean(product.getHoverName().getString());
        String id = idOfProduct(product, name);
        int having = amountOf(client, id, name);
        if (having <= 0) return;
        BazaarPrice price = id == null ? null : ItemValue.bazaarPrice(id);
        if (price == null) {
            sellDifference = "§cUnknown Bazaar item!";
            return;
        }
        sellDifference = sellDifferenceText(name, price.cheapestOffer(), price.highestBid(), having);
    }

    /** How many of them are in your own inventory - and held by the mouse, because an item just clicked is there */
    private static int amountOf(Minecraft client, String id, String name) {
        if (client.player == null) return 0;
        int total = 0;
        Inventory inv = client.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) total += countIf(inv.getItem(i), id, name);
        if (client.player.containerMenu != null) total += countIf(client.player.containerMenu.getCarried(), id, name);
        return total;
    }

    private static int countIf(ItemStack stack, String id, String name) {
        if (stack.isEmpty()) return 0;
        String stackId = SkyBlockItems.idOf(stack);
        if (id != null && id.equals(stackId)) return stack.getCount();
        if (id == null && clean(stack.getHoverName().getString()).equalsIgnoreCase(name)) return stack.getCount();
        return 0;
    }

    /** "Order options": slot 11 "Cancel Order" names how many items are still missing */
    private static void readCancel(List<Slot> slots) {
        if (slots.size() <= CANCEL_SLOT) return;
        ItemStack cancel = slots.get(CANCEL_SLOT).getItem();
        if (cancel.isEmpty() || !clean(cancel.getHoverName().getString()).contains("Cancel Order")) return;
        int missing = missingAmount(SkyBlockItems.loreOf(cancel));
        if (missing >= 0) latestAmount = missing;
    }

    // ------------------------------------------------------------------ Chat

    /**
     * A chat line. Returns true if it was Hypixel's cancel line and this mod replaced it with its own - then
     * the original line is left out.
     */
    public static boolean onChatMessage(String plain) {
        if (!FeatureGate.bazaarHelpers() || plain == null || !GameState.Server.isSkyblock()) return false;
        if (plain.indexOf('[') < 0) return false;
        // The Purchase helper turns off once the item has been bought or ordered
        String item = transactionItem(plain);
        if (item != null) {
            if (searched != null && searched.equalsIgnoreCase(item)) searched = null;
            return false;
        }
        String refunded = refundedIn(plain);
        if (refunded == null || !cfg().cancelledBuyOrderClipboard) return false;
        if (latestAmount < 0 || optionProduct == null) return false;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return false;
        pending = new Reorder(optionProduct, latestAmount, refunded);
        client.keyboardHandler.setClipboard(Integer.toString(latestAmount));
        client.player.sendSystemMessage(reorderLine(pending));
        ShokiMod.LOGGER.info("[Bazaar] buy order cancelled: {}x {} - re-order offered", latestAmount, optionProduct);
        latestAmount = -1;
        return true;
    }

    /** The line with the click: "Bazaar buy order cancelled. Click to order it again." and below it the amount */
    static Component reorderLine(Reorder reorder) {
        // Chat (part 2) > Hide Clickable Hints: with the switch on, the button is missing, click and hover are on the whole line
        Component hint = Component.literal("[Click to order again]").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent.RunCommand("/shoki bzreorder"))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(
                                "Searches the bazaar for " + reorder.product() + " and keeps " + reorder.amount() + " in your clipboard"))));
        MutableComponent head = com.shokiteufel.shokimod.chat.ClickableHints.attach(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("Bazaar buy order cancelled. ").withStyle(ChatFormatting.GOLD)), hint);
        return head.append(Component.literal("\n  " + String.format(Locale.US, "%,d", reorder.amount()) + "x " + reorder.product()
                + " for " + reorder.refunded() + " coins").withStyle(ChatFormatting.GRAY));
    }

    /** The click: search for the item in the bazaar, the amount is already in the clipboard */
    public static void reorder() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.getConnection() == null) return;
        Reorder reorder = pending;
        if (reorder == null) {
            client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal("Nothing to order - that line was used already.").withStyle(ChatFormatting.GRAY)));
            return;
        }
        client.keyboardHandler.setClipboard(Integer.toString(reorder.amount()));
        searched = reorder.product();
        client.getConnection().sendCommand("bazaar " + reorder.product());
        ShokiMod.LOGGER.info("[Bazaar] re-ordering {}x {}", reorder.amount(), reorder.product());
    }
}
