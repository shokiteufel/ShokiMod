package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.chat.SearchNames;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.SearchOverlayScreen;
import com.shokiteufel.shokimod.util.SearchOverlayRules;
import com.shokiteufel.shokimod.util.SearchOverlayRules.Place;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;

import java.util.ArrayList;
import java.util.List;

/**
 * Inventory > Search overlay: when you click "Search" in the Bazaar or the Auction House, no sign opens but a window of its own with the input field, a few suggestions
 * to click and the recent searches. On finishing (Enter or button) it sends the text to the server as if you had typed it on the sign.
 *
 * <p>Origin of the idea: Skyblocker (LGPL-3.0, {@code SearchOverManager}, {@code OverlayScreen}, {@code LocalPlayerMixin}, read from the clone, as of 23.11.2026; setting "AH/BZ
 * Search Overlay"). The implementation is our own Java; the hook is a mixin in the non-required configuration ({@link
 * com.shokiteufel.shokimod.mixin.SearchOverlayMixin}): an error here cannot prevent the start, and wherever something goes wrong, the sign opens completely normally. The rules
 * (which sign, which suggestions, how the text is put onto the lines) are in {@link SearchOverlayRules}.
 *
 * <p><b>A click or an input is an action on the server:</b> the window sends exactly once on finishing, never by itself. A click on a suggestion puts in the
 * name and finishes - as in Skyblocker.
 *
 * <p>Deviations from Skyblocker: no museum (the mod lacks the list of donations for that), no commands {@code /ahs} and {@code /bzs}, no button for pet level 100 and no
 * stars; the suggestions come from Hypixel's item list ({@link SearchNames}), not from the NEU repo, and those whose names start with the input come first.
 */
public final class SearchOverlay {

    /** The sign that was taken over (null: none open) and which side (in 26.3 a {@link SignTextSlot}, front or back) */
    private static SignBlockEntity sign;
    private static SignTextSlot slot;
    private static Place place = Place.BAZAAR;
    private static String search = "";
    private static List<String> suggestions = List.of();
    private static boolean failedOnce = false;

    private SearchOverlay() {
    }

    private static ModConfig.SearchOverlayCategory config() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.searchOverlay;
    }

    // ------------------------------------------------------------------ Entry point

    /**
     * From the mixin, when a sign is about to open: if it is a search sign in the Bazaar or the Auction House and the overlay for it is on, the window opens instead.
     *
     * @return whether the sign was taken over (the mixin then leaves the sign closed); false in any case of doubt
     */
    public static boolean open(SignBlockEntity signEntity, SignTextSlot side) {
        try {
            if (!FeatureGate.searchOverlay() || !GameState.Server.isSkyblock() || signEntity == null || side == null) return false;
            Minecraft client = Minecraft.getInstance();
            Screen current = client.gui.screen();
            if (current == null) return false;
            String[] lines = linesOf(signEntity.getText(side).getMessages(client.isTextFilteringEnabled()));
            if (!SearchOverlayRules.isSearchSign(lines)) return false;
            ModConfig.SearchOverlayCategory c = config();
            Place where = SearchOverlayRules.placeFor(current.getTitle().getString(), c.enableBazaar, c.enableAuctionHouse, c.enableIronmanAuctionHouse);
            if (where == null) return false;

            sign = signEntity;
            slot = side;
            place = where;
            suggestions = List.of();
            search = c.keepPreviousSearches ? SearchOverlayRules.previousSearch(lines[0], lines[1]) : "";
            if (search.length() > SearchOverlayRules.MAX_SEARCH) search = search.substring(0, SearchOverlayRules.MAX_SEARCH);
            refresh();
            client.setScreenAndShow(new SearchOverlayScreen());
            return true;
        } catch (RuntimeException e) {
            warnOnce("opening the overlay failed", e);
            sign = null;
            return false;
        }
    }

    /** The four lines of a sign as text; if one is missing, it is empty */
    static String[] linesOf(List<Component> messages) {
        String[] lines = new String[4];
        for (int i = 0; i < 4; i++) lines[i] = messages != null && i < messages.size() && messages.get(i) != null ? messages.get(i).getString() : "";
        return lines;
    }

    // ------------------------------------------------------------------ State for the window

    public static Place place() {
        return place;
    }

    public static String search() {
        return search;
    }

    /** The input has changed: suggest anew */
    public static void setSearch(String text) {
        search = text == null ? "" : text;
        refresh();
    }

    public static List<String> suggestions() {
        return suggestions;
    }

    private static void refresh() {
        int max = config().maxSuggestions;
        if (max <= 0 || search.isBlank()) {
            suggestions = List.of();
            return;
        }
        suggestions = SearchOverlayRules.suggestions(place == Place.BAZAAR ? SearchNames.bazaar() : SearchNames.auction(), search, max);
    }

    /** The recent searches at this place, the newest first, at most as many as the setting says */
    public static List<String> history() {
        List<String> all = place == Place.BAZAAR ? config().bazaarHistory : config().auctionHistory;
        int length = Math.max(0, config().historyLength);
        return all.size() > length ? new ArrayList<>(all.subList(0, length)) : new ArrayList<>(all);
    }

    /** Delete an entry from the history (the index counts in {@link #history()}) */
    public static void removeHistory(int index) {
        List<String> shown = history();
        if (index < 0 || index >= shown.size()) return;
        String gone = shown.get(index);
        List<String> list = new ArrayList<>(place == Place.BAZAAR ? config().bazaarHistory : config().auctionHistory);
        list.remove(gone);
        setHistory(list);
        ModConfig.INSTANCE.saveNow();
    }

    private static void setHistory(List<String> list) {
        if (place == Place.BAZAAR) config().bazaarHistory = list;
        else config().auctionHistory = list;
    }

    // ------------------------------------------------------------------ Finishing

    /**
     * The window closes: the text goes onto the sign (on "cancelled" an empty one - as in Skyblocker with Escape; not tested in game what Hypixel makes of it).
     * Happens only once per sign.
     */
    public static void finish(boolean cancelled) {
        SignBlockEntity target = sign;
        if (target == null) return;
        sign = null;
        try {
            String text = cancelled ? "" : search.trim();
            if (!text.isEmpty()) {
                List<String> old = place == Place.BAZAAR ? config().bazaarHistory : config().auctionHistory;
                setHistory(SearchOverlayRules.addToHistory(old, text, Math.max(0, config().historyLength)));
                ModConfig.INSTANCE.saveNow();
            }
            Minecraft client = Minecraft.getInstance();
            if (client.getConnection() == null) return;
            String[] lines = SearchOverlayRules.splitForSign(SearchOverlayRules.forSign(text));
            // The third and fourth line stay as the sign carries them ("^^^^^^^^^^^^^^^", "Enter query"); the input is in the first two
            String[] kept = linesOf(target.getText(slot).getMessages(client.isTextFilteringEnabled()));
            client.getConnection().send(new ServerboundSignUpdatePacket(target.getBlockPos(), List.of(lines[0], lines[1], kept[2], kept[3]), slot));
        } catch (RuntimeException e) {
            warnOnce("sending the search failed", e);
        }
    }

    private static void warnOnce(String what, RuntimeException e) {
        if (failedOnce) return;
        failedOnce = true;
        ShokiMod.LOGGER.warn("[SearchOverlay] {}: {}", what, e.toString());
    }
}
