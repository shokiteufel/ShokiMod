package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.garden.PlotGrid;
import com.shokiteufel.shokimod.garden.ShoppingListText;
import com.shokiteufel.shokimod.garden.VisitorBook;
import com.shokiteufel.shokimod.garden.VisitorDecision;
import com.shokiteufel.shokimod.garden.VisitorOffer;
import com.shokiteufel.shokimod.garden.VisitorReward;
import com.shokiteufel.shokimod.garden.VisitorTab;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The window of a visitor in the Garden: here the shopping list and the reward warning learn what a visitor wants and offers.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code VisitorListener}, {@code VisitorRewardWarning}, {@code GardenVisitorTooltip}). The rules come from there: a visitor's
 * window is recognized by the sign in slot 13 ("Offers Accepted: N") and the "Accept Offer" button in slot 29; "Refuse Offer" is in slot 33. On opening,
 * the offer is read; if a chosen reward is in it, a chat line comes once ("Found Visitor Reward ...!"). If a button is locked, a click on it
 * is swallowed as long as the bypass key is not held; the locked button is darkened, the better one has a green or red border, and the description
 * of the locked one states the reason. The implementation is own work: Java, the decision is pure ({@link VisitorDecision}), the window is read every five ticks
 * instead of on an event, the click comes from the Fabric API event ({@code ScreenMouseEvents.allowMouseClick}) and the keys for hotbar, throwing and swapping
 * from {@code ScreenKeyboardEvents.allowKeyPress} (mixins: access to the position and to the slot under the pointer and, since 2.5.16, the hook after drawing a slot in
 * {@code SlotBackgroundMixin}); drawing happens at the slot, after the item and before the description ({@link #onSlotDrawn}) - until 2.5.15 it was after the whole window, and then
 * the gray square of the locked button lay over the text of its description. Which visitor is meant is said by the name on the sign, not by the entity that was clicked.
 */
public final class VisitorWindow {

    private static final int TICKS_BETWEEN_READS = 5;
    private static final int TICKS_BETWEEN_ZONE_READS = 20;
    private static final int TICKS_BETWEEN_PRICE_LOADS = 200;
    /** The opacity of the border around the better button (SkyHanni: 200) */
    private static final int OUTLINE_ALPHA = 200;
    private static final int DARK_GREY = 0x555555;
    private static final int GREEN = 0x55FF55;
    private static final int RED = 0xFF5555;

    private static Screen openScreen = null;
    private static String openName = null;
    private static int ticks = 0;
    private static int zoneTicks = 0;
    private static int priceTicks = TICKS_BETWEEN_PRICE_LOADS;
    private static String zone = null;
    private static boolean failedOnce = false;

    private VisitorWindow() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(VisitorWindow::tick);
        // The events of a window are created anew on every rebuild: register again every time
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> onScreenInit(screen));
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> addBlockedLines(stack, lines));
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> addCopperRate(stack, lines));
    }

    private static ModConfig.GardenRewardWarningCategory cfg() {
        return ModConfig.INSTANCE.garden.rewardWarning;
    }

    private static void onScreenInit(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?>)) return;
        ScreenMouseEvents.allowMouseClick(screen).register(VisitorWindow::allowClick);
        ScreenKeyboardEvents.allowKeyPress(screen).register(VisitorWindow::allowKey);
        // Drawing no longer happens after the window (there it would lie over the description) but at the slot: see onSlotDrawn and SlotBackgroundMixin
    }

    // ------------------------------------------------------------------ Tab list

    /** The lines of the tab list (without color codes): the names of the visitors go into the book - only in the Garden and only if the "Visitors" widget is in the list */
    public static void onTabList(List<String> lines) {
        if (!ShoppingListText.isGarden(GameState.Server.map)) return;
        VisitorTab.Result read = VisitorTab.read(lines);
        if (!read.found()) return;
        VisitorBook.INSTANCE.sync(read.names(), read.complete());
        logIncomplete(read);
    }

    /** The last reported incomplete reading - the list changes often, only what is new is reported */
    private static String lastIncomplete = null;

    /**
     * If the header line says more than there are names below it, that goes into the log once per state: number, names read and the line that ended the reading. From this you can see
     * what Hypixel really writes there when a visitor is missing or one too many.
     */
    private static void logIncomplete(VisitorTab.Result read) {
        if (read.complete()) {
            lastIncomplete = null;
            return;
        }
        String now = read.count() + "|" + read.names() + "|" + read.stop();
        if (now.equals(lastIncomplete)) return;
        lastIncomplete = now;
        ShokiMod.LOGGER.info("[Visitors] The tab widget says {} but {} names were read {}; reading ended at \"{}\"",
                read.count(), read.names().size(), read.names(), read.stop() == null ? "(end of the list)" : read.stop());
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        if (!FeatureGate.visitorBook() || client.player == null || !GameState.Server.isSkyblock()) {
            leave();
            zone = null;
            return;
        }
        // The price lists refresh themselves when they are old; here it is only made sure that they are requested
        if (++priceTicks >= TICKS_BETWEEN_PRICE_LOADS) {
            priceTicks = 0;
            ItemValue.prefetch();
        }
        updateZone(client);
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            leave();
            return;
        }
        if (screen != openScreen) {
            openScreen = screen;
            openName = null;
            ticks = TICKS_BETWEEN_READS;
        }
        // As long as it is not clear whether it is a visitor's window, every tick: the slots only fill after opening, and the first click should not
        // happen before the first reading. If it is one, every five ticks is enough (the offer hardly changes)
        if (openName != null && ++ticks < TICKS_BETWEEN_READS) return;
        ticks = 0;
        try {
            read(client, screen);
        } catch (RuntimeException e) {
            openName = null;
            if (!failedOnce) {
                failedOnce = true;
                ShokiMod.LOGGER.warn("[Visitors] reading the visitor window failed: {}", e.toString());
            }
        }
    }

    private static void leave() {
        openScreen = null;
        openName = null;
        ticks = 0;
    }

    /** The zone from the sidebar, once per second - only in the Hub and only if the list should be shown there */
    private static void updateZone(Minecraft client) {
        ModConfig.GardenShoppingListCategory c = ModConfig.INSTANCE.garden.shoppingList;
        if (!c.enabled || !ShoppingListText.needsZone(c.inBazaarAlley, c.inFarmingAreas, GameState.Server.map)) {
            zone = null;
            zoneTicks = TICKS_BETWEEN_ZONE_READS;
            return;
        }
        if (++zoneTicks < TICKS_BETWEEN_ZONE_READS) return;
        zoneTicks = 0;
        zone = SoundMute.zoneOf(ScoreboardUtils.getSidebarLines(client));
    }

    /** Read the window: if it is a visitor's, their offer goes into the book */
    private static void read(Minecraft client, AbstractContainerScreen<?> screen) {
        List<Slot> slots = screen.getMenu().slots;
        if (slots.size() <= VisitorOffer.REFUSE_SLOT) {
            openName = null;
            return;
        }
        ItemStack info = slots.get(VisitorOffer.INFO_SLOT).getItem();
        ItemStack accept = slots.get(VisitorOffer.ACCEPT_SLOT).getItem();
        // First the cheap part: the name of the button. That way every chest is dismissed with just one comparison per tick
        if (info.isEmpty() || accept.isEmpty() || VisitorDecision.Button.of(accept.getHoverName().getString()) != VisitorDecision.Button.ACCEPT) {
            openName = null;
            return;
        }
        List<String> infoLore = SkyBlockItems.loreOf(info);
        if (!VisitorOffer.isInfoLore(infoLore)) {
            openName = null;
            return;
        }
        String name = BazaarHelpers.clean(info.getHoverName().getString());
        if (name.isEmpty()) {
            openName = null;
            return;
        }

        ModConfig.GardenRewardWarningCategory c = cfg();
        VisitorBook.Entry entry = VisitorBook.INSTANCE.getOrCreate(name);
        entry.offersAccepted(VisitorOffer.offersAccepted(infoLore));
        List<String> offerLore = SkyBlockItems.loreOf(accept);
        List<String> namesBefore = entry.rewardNames();
        VisitorOffer.Parsed offer = VisitorOffer.parse(offerLore);
        // Garden > Visitor chat: what the visitor demands and which Copper they offer is in the tooltip of "Accept Offer" - the chat remembers it for "OFFER ACCEPTED"
        VisitorChat.offerSeen(name, offer);
        List<VisitorReward> fresh = entry.applyOffer(offerLore, offer, VisitorPrices::buyPrice, VisitorPrices.copperValue(), c);
        entry.decide(VisitorDecision.rulesOf(c));
        // Once per offer into the log: what was read as reward and which of them are chosen. If it says "Visitors' Gratitude" there and nothing under warned, the
        // name does not match the selection (or the switch is off) - the line you need when a reward does not lock
        if (!entry.rewardNames().equals(namesBefore)) {
            ShokiMod.LOGGER.info("[Visitors] {}: rewards read {} - warned {}, block {}", name, entry.rewardNames(), entry.warned(), entry.block());
        }
        openName = name;
        if (c.notifyInChat && !fresh.isEmpty()) announce(client, fresh);
    }

    /** "Found Visitor Reward X!" - one line per reward you have chosen */
    private static void announce(Minecraft client, List<VisitorReward> rewards) {
        for (VisitorReward reward : rewards) {
            client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal("Found Visitor Reward ").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(reward.displayName()).withStyle(ChatFormatting.GOLD))
                    .append(Component.literal("!").withStyle(ChatFormatting.GRAY)));
        }
    }

    // ------------------------------------------------------------------ Questions about the state

    /** Is a visitor's window currently open? */
    public static boolean isOpen() {
        return openName != null;
    }

    /** The zone from the sidebar (only read in the Hub), otherwise null */
    static String zone() {
        return zone;
    }

    /** Is the shopping list shown at this location, in front of this window? (Without the switch nobody asks) */
    public static boolean listShownHere() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return false;
        if (!screenAllowsList(client.gui.screen())) return false;
        ModConfig.GardenShoppingListCategory c = ModConfig.INSTANCE.garden.shoppingList;
        String map = GameState.Server.map;
        boolean onBarn = ShoppingListText.isGarden(map) && PlotGrid.onBarnPlot(client.player.getX(), client.player.getZ());
        return ShoppingListText.locationAllows(c.inBazaarAlley, c.inFarmingAreas, c.onlyWhenClose, map, zone, onBarn);
    }

    /**
     * Behind which window is the list shown? Without a window, with the chat open, in your own inventory, in a visitor's window and in that of the Bazaar (where you buy
     * what is on it); another container - a chest, a menu - does not get it.
     */
    static boolean screenAllowsList(Screen screen) {
        if (screen == null || screen instanceof ChatScreen || screen instanceof InventoryScreen) return true;
        if (screen instanceof AbstractContainerScreen<?>) {
            return screen == openScreen && openName != null || BazaarHelpers.isBazaarTitle(BazaarHelpers.clean(screen.getTitle().getString()));
        }
        return true;
    }

    /** Is the bypass key down? Never without a chosen key */
    static boolean bypassHeld() {
        int key = cfg().bypassKey;
        return key >= 32 && ShortcutHandler.isDown(key);
    }

    private static Slot hoveredSlot(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?>)) return null;
        Slot slot = ((AbstractContainerScreenAccessor) screen).shokimod$hoveredSlot();
        return slot == null || slot.container instanceof Inventory ? null : slot;
    }

    /** The visitor of the open window, if the click happened in exactly this window */
    private static VisitorBook.Entry current(Screen screen) {
        if (screen != openScreen || openName == null) return null;
        return VisitorBook.INSTANCE.get(openName);
    }

    // ------------------------------------------------------------------ Click, keys, drawing

    /** A click in the window: the locked button does not get it; otherwise the book remembers what becomes of the visitor */
    private static boolean allowClick(Screen screen, MouseButtonEvent click) {
        if (!FeatureGate.visitorBook()) return true;
        try {
            VisitorBook.Entry entry = current(screen);
            Slot slot = entry == null ? null : hoveredSlot(screen);
            if (slot == null) return true;
            VisitorDecision.Button button = VisitorDecision.Button.of(slot.getItem().getHoverName().getString());
            if (button == VisitorDecision.Button.OTHER) return true;
            if (VisitorDecision.blocks(entry.block(), button, bypassHeld())) return false;
            // With Shift it is a quick move, not an answer to the visitor (SkyHanni: QUICK_MOVE)
            if (!click.hasShiftDown()) {
                if (button == VisitorDecision.Button.REFUSE) entry.status(VisitorBook.Status.REFUSED);
                else if (entry.status() == VisitorBook.Status.READY) entry.status(VisitorBook.Status.ACCEPTED);
            }
        } catch (RuntimeException e) {
            warnOnce(e);
        }
        return true;
    }

    /**
     * A key in the window: while the mouse is on the locked button, the keys that replace a click on it do nothing either - the hotbar keys, throwing
     * and swapping with the off hand (the server reads them as a click on the slot).
     */
    private static boolean allowKey(Screen screen, KeyEvent key) {
        if (!FeatureGate.visitorBlocking()) return true;
        try {
            VisitorBook.Entry entry = current(screen);
            if (entry == null || entry.block() == null) return true;
            Slot slot = hoveredSlot(screen);
            if (slot == null) return true;
            VisitorDecision.Button button = VisitorDecision.Button.of(slot.getItem().getHoverName().getString());
            if (!VisitorDecision.blocks(entry.block(), button, bypassHeld())) return true;
            Options options = Minecraft.getInstance().options;
            if (options.keySwapOffhand.matches(key) || options.keyDrop.matches(key)) return false;
            for (KeyMapping hotbar : options.keyHotbarSlots) {
                if (hotbar.matches(key)) return false;
            }
        } catch (RuntimeException e) {
            warnOnce(e);
        }
        return true;
    }

    /** What is drawn on a slot: nothing, the darkening of the locked button or the border around the better one */
    enum Paint {
        NONE, DIM, OUTLINE
    }

    /**
     * Pure: what does the slot with this number get? The locked button is darkened - unless the bypass key is held (then it should look like an
     * ordinary one) -, the other one gets the border if the setting wants it (it stays even while the bypass key is held).
     */
    static Paint paintFor(VisitorDecision.BlockReason reason, int slotNumber, boolean bypassHeld, boolean outlineOption) {
        if (reason == null) return Paint.NONE;
        if (slotNumber == VisitorDecision.blockedSlot(reason)) return bypassHeld ? Paint.NONE : Paint.DIM;
        if (slotNumber == VisitorDecision.bestSlot(reason)) return outlineOption ? Paint.OUTLINE : Paint.NONE;
        return Paint.NONE;
    }

    /**
     * A slot has been drawn (from the hook in {@code extractSlot}, after the item): in a visitor's window the locked button is darkened and the better one
     * is framed. It is drawn here and not after the whole window, so that it lies under the description of the button and not on its text.
     * Outside a visitor window the call costs one comparison per slot.
     */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        if (openName == null || slot == null || slot.container instanceof Inventory || !FeatureGate.visitorBlocking()) return;
        try {
            Screen screen = Minecraft.getInstance().gui.screen();
            VisitorBook.Entry entry = current(screen);
            if (entry == null || entry.block() == null || !(screen instanceof AbstractContainerScreen<?> container)) return;
            List<Slot> slots = container.getMenu().slots;
            // For the slots of the container, the number in the window is the one in the container; only if that does not match is it searched for
            int number = slot.index;
            if (number < 0 || number >= slots.size() || slots.get(number) != slot) number = slots.indexOf(slot);
            if (number < 0) return;
            ModConfig.GardenRewardWarningCategory c = cfg();
            // The bypass key is only queried if this slot is the locked one
            boolean isBlockedSlot = number == VisitorDecision.blockedSlot(entry.block());
            switch (paintFor(entry.block(), number, isBlockedSlot && bypassHeld(), c.optionOutline)) {
                case DIM -> graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, (c.transparency << 24) | DARK_GREY);
                case OUTLINE -> border(graphics, slot.x, slot.y, (OUTLINE_ALPHA << 24) | (entry.block().blockRefusing() ? GREEN : RED));
                default -> {
                }
            }
        } catch (RuntimeException e) {
            warnOnce(e);
        }
    }

    /** A border, one pixel wide, around a slot (sixteen by sixteen) */
    private static void border(GuiGraphicsExtractor graphics, int x, int y, int colour) {
        graphics.fill(x, y, x + 16, y + 1, colour);
        graphics.fill(x, y + 15, x + 16, y + 16, colour);
        graphics.fill(x, y + 1, x + 1, y + 15, colour);
        graphics.fill(x + 15, y + 1, x + 16, y + 15, colour);
    }

    /**
     * Garden > Visitor chat > Coins per Copper in Accept Offer: behind the Copper in the tooltip of "Accept Offer" the rate is shown in parentheses - the coins per Copper that the visitor costs, the same
     * number with which the shopping list locks a trade ({@link VisitorBook.Entry#pricePerCopper}: price of the demanded items minus rewards, divided by the Copper). With a price that
     * is not known, nothing is shown (user's request, 4 Dec, screenshot of the window: "behind the Copper in parentheses, what the Copper-coin rate is, which the Shopping List also works with").
     */
    private static void addCopperRate(ItemStack stack, List<Component> lines) {
        if (openName == null || lines == null || stack == null || !FeatureGate.visitorChat()
                || !ModConfig.INSTANCE.garden.visitorChat.copperRateInTooltip) return;
        if (VisitorDecision.Button.of(stack.getHoverName().getString()) != VisitorDecision.Button.ACCEPT) return;
        VisitorBook.Entry entry = VisitorBook.INSTANCE.get(openName);
        if (entry == null || !entry.hasCopper() || !entry.pricesKnown()) return;
        String suffix = VisitorChat.rateSuffix(entry.pricePerCopper());
        if (suffix == null) return;
        List<String> plain = new java.util.ArrayList<>(lines.size());
        for (Component line : lines) plain.add(line.getString());
        int at = VisitorChat.copperLineIndex(plain);
        if (at < 0) return;
        lines.set(at, lines.get(at).copy().append(Component.literal(suffix)));
    }

    /** The description of the locked button: the reason and how to bypass it */
    private static void addBlockedLines(ItemStack stack, List<Component> lines) {
        if (openName == null || lines == null || stack == null || !FeatureGate.visitorBlocking()) return;
        VisitorDecision.Button button = VisitorDecision.Button.of(stack.getHoverName().getString());
        if (button == VisitorDecision.Button.OTHER) return;
        VisitorBook.Entry entry = VisitorBook.INSTANCE.get(openName);
        if (entry == null || !VisitorDecision.blocks(entry.block(), button, bypassHeld())) return;
        lines.add(Component.literal(""));
        lines.add(Component.literal("Blocked: " + VisitorDecision.describe(entry.block(), entry.pricePerCopper(),
                entry.totalPrice() - entry.totalReward(), ItemValue::format)).withStyle(ChatFormatting.RED));
        lines.add(Component.literal("(Bypass by holding " + ShortcutHandler.keyName(cfg().bypassKey) + ")").withStyle(ChatFormatting.GRAY));
    }

    private static void warnOnce(RuntimeException e) {
        if (failedOnce) return;
        failedOnce = true;
        ShokiMod.LOGGER.warn("[Visitors] the visitor window handler failed: {}", e.toString());
    }
}
