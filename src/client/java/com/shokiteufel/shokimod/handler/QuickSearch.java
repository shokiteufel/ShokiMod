package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.QuickSearchButton;
import com.shokiteufel.shokimod.gui.QuickSearchEditScreen;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.ItemIcons;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.QuickSearchRules;
import com.shokiteufel.shokimod.util.QuickSearchRules.Spot;
import com.shokiteufel.shokimod.util.SearchOverlayRules;
import com.shokiteufel.shokimod.util.SearchOverlayRules.Place;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Inventory > Quick search: above the window of the Bazaar and the Auction House up to six buttons with searches that one has saved oneself - one click searches
 * ({@code /bz <Name>} in the Bazaar, {@code /ahs <Name>} in the Auction House), a right click changes or deletes the button, the "+" creates a new one. The button carries the image of the
 * item.
 *
 * <p>The user's wish (5.12.): "above the window up to 6 buttons that one can label oneself, to search quickly, with completion as in the new item search; the
 * button should take on the icon of the item" - and "the default icon should simply be a +".
 *
 * <p>The buttons are real widgets ({@link QuickSearchButton}) that are added when the window is built (event {@code ScreenEvents.AFTER_INIT} of the Fabric API): they draw and
 * take the click themselves, without a hook into the game. The input window ({@link QuickSearchEditScreen}) briefly lays itself over the window of the Bazaar and then returns
 * to it: in doing so {@code AbstractContainerScreen.removed()} does not close the window on the server (only {@code onClose()} does that, checked in 26.3 with javap).
 *
 * <p><b>A click is an action on the server:</b> exactly one command goes out per click, never on its own.
 */
public final class QuickSearch {

    private static boolean failedOnce = false;

    private QuickSearch() {
    }

    private static ModConfig.QuickSearchCategory config() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.quickSearch;
    }

    /** At startup: at every build of a window check whether buttons are added (also after a resize and after returning from the input window) */
    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> onInit(screen));
    }

    // ------------------------------------------------------------------ Setup

    /** Which place is it, based on the title of the window and the switches? null: none (the buttons for this place are off, or it is not a window of the Bazaar or the Auction House) */
    static Place placeOf(String title) {
        ModConfig.QuickSearchCategory c = config();
        return SearchOverlayRules.placeFor(title, c.enableBazaar, c.enableAuctionHouse, false);
    }

    private static void onInit(Screen screen) {
        try {
            if (!(screen instanceof AbstractContainerScreen<?> window) || !FeatureGate.quickSearch() || !GameState.Server.isSkyblock()) return;
            Place place = placeOf(screen.getTitle().getString());
            if (place == null) return;

            List<String> names = names(place);
            AbstractContainerScreenAccessor accessor = (AbstractContainerScreenAccessor) window;
            List<Spot> spots = QuickSearchRules.layout(accessor.shokimod$leftPos(), accessor.shokimod$topPos(), screen.width, screen.height, QuickSearchRules.shown(names.size()));
            List<AbstractWidget> widgets = Screens.getWidgets(screen);
            for (int i = 0; i < spots.size(); i++) {
                Spot spot = spots.get(i);
                int index = i;
                if (i < names.size()) {
                    String name = names.get(i);
                    widgets.add(QuickSearchButton.filled(spot.x(), spot.y(), name, iconFor(name), () -> search(place, name), () -> edit(screen, place, index)));
                } else {
                    widgets.add(QuickSearchButton.empty(spot.x(), spot.y(), () -> edit(screen, place, -1)));
                }
            }
        } catch (RuntimeException e) {
            warnOnce("adding the buttons failed", e);
        }
    }

    /** The image for the name: the first item of the list that has this name; null where the list knows none (then the first letter is on the button) */
    public static ItemStack iconFor(String name) {
        if (name == null || name.isEmpty()) return null;
        List<String> ids = ItemNames.idsFor(name);
        if (ids.isEmpty()) return null;
        ItemStack stack = ItemIcons.stackFor(ids.get(0));
        return stack == null || stack.isEmpty() ? null : stack;
    }

    // ------------------------------------------------------------------ List

    /** The buttons of this place, in the order in which they stand */
    public static List<String> names(Place place) {
        return QuickSearchRules.normalize(place == Place.BAZAAR ? config().bazaarButtons : config().auctionButtons);
    }

    private static void setNames(Place place, List<String> names) {
        if (place == Place.BAZAAR) config().bazaarButtons = names;
        else config().auctionButtons = names;
        ModConfig.INSTANCE.saveNow();
    }

    /** Set the name at this position; {@code index < 0} has no button yet and appends at the end. An empty name deletes the button */
    public static void save(Place place, int index, String name) {
        List<String> old = names(place);
        setNames(place, index < 0 || index >= old.size() ? QuickSearchRules.add(old, name) : QuickSearchRules.replace(old, index, name));
    }

    /** Delete the button at this position */
    public static void remove(Place place, int index) {
        setNames(place, QuickSearchRules.remove(names(place), index));
    }

    // ------------------------------------------------------------------ Click

    /**
     * Search: {@code /bz <Name>} in the Bazaar, {@code /ahs <Name>} in the Auction House - the place determines the command (a name that is in the Bazaar does not exist in the Auction House).
     *
     * @return whether a command was sent
     */
    public static boolean search(Place place, String name) {
        Minecraft client = Minecraft.getInstance();
        String command = QuickSearchRules.commandFor(place, name);
        if (command == null || client.player == null || client.getConnection() == null) return false;
        client.getConnection().sendCommand(command);
        return true;
    }

    /** Open the input window, above the window of the Bazaar; {@code index < 0}: a new button */
    private static void edit(Screen parent, Place place, int index) {
        try {
            Minecraft.getInstance().setScreenAndShow(new QuickSearchEditScreen(parent, place, index));
        } catch (RuntimeException e) {
            warnOnce("opening the input window failed", e);
        }
    }

    /**
     * Where the input window returns to: to the window of the Bazaar if the server still keeps it open (its menu is still the player's), otherwise to none - else a
     * window would open that the server has already closed.
     */
    public static Screen returnTarget(Screen parent) {
        Minecraft client = Minecraft.getInstance();
        if (parent instanceof AbstractContainerScreen<?> window && client.player != null && client.player.containerMenu == window.getMenu()) return parent;
        return null;
    }

    private static void warnOnce(String what, RuntimeException e) {
        if (failedOnce) return;
        failedOnce = true;
        ShokiMod.LOGGER.warn("[QuickSearch] {}: {}", what, e.toString());
    }
}
