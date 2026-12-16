package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.fishingprofit.FishingProfit;
import com.shokiteufel.shokimod.fishingprofit.GameData;
import com.shokiteufel.shokimod.fishingprofit.Inputs;
import com.shokiteufel.shokimod.fishingprofit.Profile;
import com.shokiteufel.shokimod.fishingprofit.Stat;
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
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashSet;
import java.util.Set;

/**
 * The way from the window of {@code /shoki fishingprofit} into one of the game's menus and back.
 *
 * <p>A click there sends one command ("/stats"), the way the player would type it. The player turns the pages; {@link CalcExport} only reads what is shown. A line above the menu
 * says what is still missing, and once the menu is closed the window comes back on the same page.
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

    /** The line above the menu, put together again only when something new was read */
    private static int hintRevision = -1;
    private static String hint = "";
    private static boolean complete;

    private FishingProfitReader() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FishingProfitReader::tick);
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
        hintRevision = -1;
        client.setScreenAndShow(null);
        client.player.connection.sendCommand(wanted.command);
    }

    private static void tick(Minecraft client) {
        if (menu == null) return;
        if (client.player == null) {
            menu = null;
            return;
        }
        long now = System.currentTimeMillis();
        Screen screen = client.gui.screen();
        if (screen instanceof AbstractContainerScreen<?>) {
            opened = true;
            closedAt = 0;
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

    private static void drawHint(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (menu == null) return;
        Minecraft client = Minecraft.getInstance();
        if (hintRevision != CalcExport.revision()) {
            hintRevision = CalcExport.revision();
            buildHint(client);
        }
        int width = client.font.width(hint), x = Math.max(4, (screen.width - width) / 2);
        graphics.fill(x - 4, 2, x + width + 4, 15, 0xE011141A);
        graphics.fill(x - 4, 14, x + width + 4, 15, complete ? 0xFF4ADE80 : 0xFF38BDF8);
        graphics.text(client.font, hint, x, 4, complete ? 0xFF4ADE80 : 0xFFE6EAF0, false);
    }

    private static void buildHint(Minecraft client) {
        CalcExport.Export export = CalcExport.current(client);
        complete = false;
        String title = switch (menu) {
            case STATS -> "";
            case ATTRIBUTES -> "Attribute Menu";
            case ACCESSORIES -> "Accessory Bag";
            case BESTIARY, SOURCES, PERKS, MOUNTAIN, FOREST -> "";
        };
        if (menu == View.Menu.STATS) {
            complete = export.screens.entrySet().stream().anyMatch(e -> e.getValue().time >= since && e.getKey().contains("Stats"));
            hint = complete ? menu.hint : "Reading your stats...";
        } else if (menu == View.Menu.SOURCES) {
            StringBuilder done = new StringBuilder();
            for (String stat : Stat.NAMES) {
                if (Profile.pages(export, stat + " ➜ Flat Bonuses", since).complete()) done.append(done.isEmpty() ? "" : ", ").append(stat);
            }
            complete = !done.isEmpty();
            hint = complete ? "Read: " + done + ". Go on with the next stat or close the menu." : menu.hint;
        } else if (menu == View.Menu.PERKS) {
            boolean event = readSince(export, "Tasks ➜ Event"), ice = readSince(export, "Ice Essence Shop");
            complete = event && ice;
            hint = complete ? "Your perks are read. Close the menu to go back." : event ? "Event perks are read. Drake Piper: Essence Shop Tasks > Ice Essence Shop, or close the menu."
                    : ice ? "Drake Piper is read. Now Ways to Level Up > Event Tasks, or close the menu." : menu.hint;
        } else if (menu == View.Menu.MOUNTAIN || menu == View.Menu.FOREST) {
            boolean mountain = menu == View.Menu.MOUNTAIN;
            Profile tree = Profile.of(export, GameData.get());
            boolean found = tree.tree.containsKey(mountain ? "subterranean fisher" : "hunter's luck") && (mountain || tree.tree.containsKey(Profile.FOREST_FISHER));
            complete = found && readSince(export, mountain ? "Heart of the Mountain" : "Heart of the Forest");
            hint = complete ? "Everything for fishing is read. Close the menu to go back." : menu.hint;
        } else if (menu == View.Menu.BESTIARY) {
            long pages = export.screens.entrySet().stream().filter(e -> e.getValue().time >= since && e.getKey().indexOf('➜') >= 0).count();
            hint = pages == 0 ? menu.hint : pages + (pages == 1 ? " page" : " pages") + " read. " + menu.hint;
        } else {
            Profile.Pages pages = Profile.pages(export, title, since);
            complete = pages.complete();
            hint = complete ? "All " + pages.total() + " pages read. Close the menu to go back."
                    : pages.total() > 0 ? pages.read() + " of " + pages.total() + " pages read. " + menu.hint : menu.hint;
        }
    }

    private static boolean readSince(CalcExport.Export export, String title) {
        return export.screens.entrySet().stream().anyMatch(e -> e.getValue().time >= since && e.getKey().contains(title));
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
