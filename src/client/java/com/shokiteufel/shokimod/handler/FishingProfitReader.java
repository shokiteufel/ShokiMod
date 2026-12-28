package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.BazaarTax;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.core.component.DataComponents;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.fishingprofit.FishingProfit;
import com.shokiteufel.shokimod.fishingprofit.GameData;
import com.shokiteufel.shokimod.fishingprofit.Inputs;
import com.shokiteufel.shokimod.fishingprofit.MenuGuide;
import com.shokiteufel.shokimod.fishingprofit.Profile;
import com.shokiteufel.shokimod.fishingprofit.Temple;
import com.shokiteufel.shokimod.fishingprofit.View;
import com.shokiteufel.shokimod.gui.FishingProfitScreen;
import com.shokiteufel.shokimod.scanner.CalcExport;
import com.shokiteufel.shokimod.scanner.PetState;
import com.shokiteufel.shokimod.scanner.TabListScanner;
import com.shokiteufel.shokimod.util.BazaarLive;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import com.shokiteufel.shokimod.util.SkyBlockYear;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The way from the window of {@code /shoki fishingprofit} into one of the game's menus and back.
 *
 * <p>A click there sends one command ("/stats"), the way the player would type it. The player turns the pages; {@link CalcExport} only reads what is shown. A line above the menu
 * says what is still missing, the slots to click light up ({@link MenuGuide}), and once the menu is closed the window comes back on the same page.
 */
public final class FishingProfitReader {

    /** A menu that has not opened by then will not open any more */
    private static final long PATIENCE_MILLIS = 5_000L;
    /** Between two pages the menu can be gone for a moment */
    private static final long CLOSED_MILLIS = 400L;
    /** Fishing for less time than this says nothing about an hour */
    private static final long ENOUGH_FISHING_MILLIS = 5 * 60_000L;
    private static final int BAIT_SLOT = 8;

    private static View.Menu menu;
    private static long since, closedAt;
    private static boolean opened;

    private static final int GUIDE_TICKS = 4;
    /** From when a page counts as read, see {@link MenuGuide} */
    private static long from;
    /** The line above the menu, the menu it was made for, and the slots that light up in it */
    private static String hint = "", guided = "";
    private static boolean complete;
    private static Map<Integer, MenuGuide.Mark> marks = Map.of();
    private static int guideTicks, readRevision;
    private static Profile read;

    private FishingProfitReader() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FishingProfitReader::tick);
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (shop != null && !overlay && message.getString().replaceAll("§.", "").startsWith("[Bazaar] Buy Order Setup!")) ordered = true;
            return true;
        });
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (menu != null && screen instanceof AbstractContainerScreen<?>) ScreenEvents.afterExtract(screen).register(FishingProfitReader::drawHint);
        });
    }

    /** Closes the window and asks the server for the menu */
    public static void start(View.Menu wanted) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !GameState.Server.isSkyblock()) {
            client.setScreenAndShow(new FishingProfitScreen("Your menus can only be read on Hypixel SkyBlock."));
            return;
        }
        menu = wanted;
        since = System.currentTimeMillis();
        closedAt = 0;
        opened = false;
        hint = "";
        guided = "";
        marks = Map.of();
        read = null;
        CalcExport.Export export = CalcExport.current(client);
        boolean again = wanted == View.Menu.STATS || MenuGuide.progress(wanted, export, Profile.of(export, GameData.get()), 0L).complete();
        from = again ? since : 0L;
        client.setScreenAndShow(null);
        client.player.connection.sendCommand(wanted.command);
    }

    /** A buy order the player is about to set: the window to come back to, since when, and whether it stands */
    private static Screen shop;
    private static long shopSince, shopGone;
    private static boolean ordered;
    /** Typing the amount and the price takes a while, but not this long */
    private static final long SHOPPING_MILLIS = 3 * 60_000L, LEFT_MILLIS = 3_000L;

    /** Searches the Bazaar for a product; the amount goes into the clipboard, to be pasted into the order */
    public static void buy(Screen back, String product, int amount) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !GameState.Server.isSkyblock()) return;
        client.keyboardHandler.setClipboard(String.valueOf(amount));
        shop = back;
        shopSince = System.currentTimeMillis();
        shopGone = 0;
        ordered = false;
        client.setScreenAndShow(null);
        client.player.connection.sendCommand("bz " + product);
    }

    private static void shopping(Minecraft client) {
        if (shop == null) return;
        long now = System.currentTimeMillis();
        if (client.player == null || now - shopSince > SHOPPING_MILLIS) {
            shop = null;
        } else if (ordered) {
            Screen back = shop;
            shop = null;
            client.player.closeContainer();
            client.setScreenAndShow(back);
        } else if (client.gui.screen() != null) {
            shopGone = 0;
        } else if (shopGone == 0) {
            shopGone = now;
        } else if (now - shopGone > LEFT_MILLIS) {
            // Closed without an order
            shop = null;
        }
    }

    private static int ownTicks;

    /** Rods and gear in the inventory and in the player's storages are remembered for the loadouts */
    private static void remember(Minecraft client) {
        if (++ownTicks % 20 != 0 || client.player == null || !FishingProfit.inUse() || !GameState.Server.isSkyblock()) return;
        var own = client.player.getInventory();
        for (int i = 0; i < own.getContainerSize(); i++) remember(own.getItem(i));
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> open)) return;
        String title = open.getTitle().getString();
        // Only windows that hold the player's own things: a shop or the Auction House shows other people's
        if (!(title.contains("Ender Chest") || title.contains("Backpack") || title.contains("Wardrobe") || title.contains("Equipment") || title.matches("(\\(\\d+/\\d+\\) )?Pets.*"))) return;
        for (Slot slot : open.getMenu().slots) {
            if (slot.container != own) remember(slot.getItem());
        }
    }

    private static void remember(ItemStack stack) {
        if (stack.isEmpty()) return;
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return;
        List<String> lines = new java.util.ArrayList<>();
        for (Component line : lore.lines()) lines.add(line.getString().replaceAll("§.", ""));
        FishingProfit.remember(stack.getHoverName().getString().replaceAll("§.", "").trim(), lines);
    }

    /** The Bazaar's product page names the player's tax on "Sell Instantly" and on a sell offer */
    private static void readTax(Minecraft client) {
        if (client.player == null || client.player.tickCount % 10 != 0 || !(client.gui.screen() instanceof AbstractContainerScreen<?> open)) return;
        for (Slot slot : open.getMenu().slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty() || slot.container == client.player.getInventory()) continue;
            String name = stack.getHoverName().getString().replaceAll("§.", "").trim();
            if (!name.equals("Sell Instantly") && !name.equals("Sell Offer")) continue;
            ItemLore lore = stack.get(DataComponents.LORE);
            if (lore != null) BazaarTax.seen(lore.lines().stream().map(line -> line.getString().replaceAll("§.", "")).toList());
        }
    }

    private static void tick(Minecraft client) {
        readTax(client);
        remember(client);
        shopping(client);
        PvProfile.tick(client);
        if (menu == null) return;
        if (client.player == null) {
            menu = null;
            return;
        }
        long now = System.currentTimeMillis();
        Screen screen = client.gui.screen();
        if (menu == View.Menu.VIEWER && PvProfile.isWindow(screen)) {
            opened = true;
            closedAt = 0;
            CalcExport.Export export = CalcExport.current(client);
            // Still loading; the player can also close it and is back as well
            if (export.viewer == null || export.viewer.time < since) return;
            menu = null;
            client.setScreenAndShow(new FishingProfitScreen(found(export.viewer)));
        } else if (menu != View.Menu.VIEWER && screen instanceof AbstractContainerScreen<?> open) {
            opened = true;
            closedAt = 0;
            guide(client, open);
        } else if (screen != null) {
            // The player went on to something else
            menu = null;
        } else if (!opened) {
            if (now - since < PATIENCE_MILLIS) return;
            String command = menu.command;
            menu = null;
            client.setScreenAndShow(new FishingProfitScreen("/" + command + " did not open a menu. Open it yourself once, it is read all the same."));
        } else if (closedAt == 0) {
            closedAt = now;
        } else if (now - closedAt >= CLOSED_MILLIS) {
            menu = null;
            client.setScreenAndShow(new FishingProfitScreen(""));
        }
    }

    private static String found(CalcExport.Viewer viewer) {
        List<String> parts = viewer.parts();
        return "Read from /pv: " + String.join(", ", parts) + "." + (parts.size() < CalcExport.VIEWER_PARTS ? " The rest was not there: it may be switched off in your API settings." : "");
    }

    // ------------------------------------------------------------------ the guide through the menu

    /** Looks a few times per second at what the menu shows and what is still missing */
    private static void guide(Minecraft client, AbstractContainerScreen<?> open) {
        String title = CalcExport.titleOf(open);
        boolean turned = !title.equals(guided);
        if (turned) marks = Map.of();
        if (!turned && guideTicks++ % GUIDE_TICKS != 0 || CalcExport.clicking(open)) return;
        guided = title;
        CalcExport.Export export = CalcExport.current(client);
        if (read == null || readRevision != CalcExport.revision()) {
            readRevision = CalcExport.revision();
            read = Profile.of(export, GameData.get());
        }
        MenuGuide.Progress progress = MenuGuide.progress(menu, export, read, from);
        complete = progress.complete();
        hint = MenuGuide.hint(menu, progress);
        marks = MenuGuide.marks(menu, title, CalcExport.slotsOf(client, open), export, read, from);
    }

    private static MenuGuide.Mark markOf(Slot slot) {
        return menu == null || marks.isEmpty() || slot.container instanceof Inventory ? null : marks.get(slot.index);
    }

    /** Brighter and darker in turns, once per second */
    private static int glow() {
        double wave = (Math.sin(System.currentTimeMillis() % 1000L / 1000.0 * 2 * Math.PI) + 1) / 2;
        return (int) (0x70 + (0xFF - 0x70) * wave) << 24;
    }

    /** Behind the item: gold and glowing = click here, green = read, light green and glowing = all done, close the menu */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        MenuGuide.Mark mark = markOf(slot);
        if (mark == null) return;
        int colour = switch (mark) {
            case OPEN -> glow() | 0xFFC400;
            case DONE -> 0xFF1C7A40;
            case LEAVE -> glow() | 0x55FF55;
        };
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, colour);
    }

    /** Over the item: a frame, because other mods and texture packs paint over the field behind it */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        MenuGuide.Mark mark = markOf(slot);
        if (mark == null) return;
        int colour = mark == MenuGuide.Mark.OPEN ? 0xFFFFD83D : mark == MenuGuide.Mark.LEAVE ? 0xFF8CFF8C : 0xFF4ADE80, x = slot.x, y = slot.y;
        graphics.fill(x - 1, y - 1, x + 17, y, colour);
        graphics.fill(x - 1, y + 16, x + 17, y + 17, colour);
        graphics.fill(x - 1, y, x, y + 16, colour);
        graphics.fill(x + 16, y, x + 17, y + 16, colour);
    }

    private static void drawHint(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (menu == null || hint.isEmpty()) return;
        Minecraft client = Minecraft.getInstance();
        int width = client.font.width(hint), x = Math.max(4, (screen.width - width) / 2);
        graphics.fill(x - 4, 2, x + width + 4, 15, 0xE011141A);
        graphics.fill(x - 4, 14, x + width + 4, 15, complete ? 0xFF4ADE80 : 0xFF38BDF8);
        graphics.text(client.font, hint, x, 4, complete ? 0xFF4ADE80 : 0xFFE6EAF0, false);
    }

    // ------------------------------------------------------------------ what the calculation asks the game

    public static final FishingProfit.World WORLD = new FishingProfit.World() {
        @Override
        public CalcExport.Export export() {
            return CalcExport.current(Minecraft.getInstance());
        }

        @Override
        public int revision() {
            return CalcExport.revision();
        }

        @Override
        public Inputs.Live live() {
            long now = System.currentTimeMillis();
            Set<String> effects = new HashSet<>();
            for (ModConfig.EffectEntry effect : EffectsTracker.entries()) {
                if (effect.expiry == 0L || effect.expiry > now) effects.add(effect.name);
            }
            boolean enough = SeaCreatureTracker.sessionMillis() >= ENOUGH_FISHING_MILLIS && SeaCreatureTracker.sessionHooks() > 0;
            // Rounded to tens: the clock runs on, and the list must not jump with every second
            double hooks = enough ? Math.round(SeaCreatureTracker.hooksPerHour() / 10) * 10 : -1;
            return new Inputs.Live(hooks, bait(), PetState.known() ? PetState.name() : "", PetState.rarity() == null ? "" : PetState.rarity(), effects.isEmpty() ? null : effects,
                    Temple.read(TabListScanner.lastLines(), now), mayorPerks());
        }

        /** From Hypixel's election data, which the mod loads anyway */
        private Set<String> mayorPerks() {
            if (!SkyBlockYear.ready()) return null;
            Set<String> perks = new HashSet<>();
            for (String perk : (SkyBlockYear.perks() + "," + SkyBlockYear.ministerPerk()).split(",")) {
                if (!perk.isBlank()) perks.add(perk.trim().toLowerCase(java.util.Locale.ROOT));
            }
            return perks;
        }

        /** The bait lies in the last slot of the hotbar; asked only with the rod in hand, because other tools keep other things there */
        private String bait() {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || !GameState.Server.isSkyblock() || !client.player.getMainHandItem().is(Items.FISHING_ROD)) return "";
            ItemStack stack = client.player.getInventory().getItem(BAIT_SLOT);
            if (stack.isEmpty()) return "None";
            boolean isBait = SkyBlockItems.loreOf(stack).stream().anyMatch(line -> line.contains("Bait Remaining"));
            return isBait ? stack.getHoverName().getString().replaceAll("§.", "").trim() : "None";
        }

        @Override
        public boolean profileViewer() {
            return PvProfile.installed();
        }

        @Override
        public void wantPrices() {
            BazaarLive.wanted();
            ItemValue.prefetch();
        }

        @Override
        public double sellOrder(String id) {
            ItemValue.BazaarPrice price = ItemValue.bazaarPrice(id);
            return price == null ? -1 : price.sellOrder();
        }

        @Override
        public double instantSell(String id) {
            ItemValue.BazaarPrice price = ItemValue.bazaarPrice(id);
            return price == null ? -1 : price.instantSell();
        }

        @Override
        public double lowestBin(String id) {
            Double price = ItemValue.LOWEST_BIN.get(id);
            return price == null ? -1 : price;
        }
    };
}
