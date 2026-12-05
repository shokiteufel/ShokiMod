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
 * Inventory > Search overlay: Tippt man im Basar oder im Auktionshaus auf "Search", geht kein Schild auf, sondern ein eigenes Fenster mit dem Eingabefeld, ein paar Vorschlaegen
 * zum Anklicken und den letzten Suchen. Beim Fertigmachen (Enter oder Knopf) schickt es den Text an den Server, als haette man ihn auf das Schild getippt.
 *
 * <p>Herkunft der Idee: Skyblocker (LGPL-3.0, {@code SearchOverManager}, {@code OverlayScreen}, {@code LocalPlayerMixin}, am Klon gelesen, Stand 23.11.2026; Einstellung "AH/BZ
 * Search Overlay"). Die Umsetzung ist eigenes Java; der Einsprung ist ein Mixin in der nicht erforderlichen Konfiguration ({@link
 * com.shokiteufel.shokimod.mixin.SearchOverlayMixin}): Ein Fehler hier kann den Start nicht verhindern, und wo etwas schiefgeht, geht das Schild ganz normal auf. Die Regeln
 * (welches Schild, welche Vorschlaege, wie der Text auf die Zeilen kommt) stehen in {@link SearchOverlayRules}.
 *
 * <p><b>Ein Klick oder eine Eingabe ist eine Handlung am Server:</b> Das Fenster schickt genau einmal beim Fertigmachen, nie von selbst. Ein Klick auf einen Vorschlag setzt den
 * Namen ein und macht fertig - wie bei Skyblocker.
 *
 * <p>Abweichungen von Skyblocker: kein Museum (dafuer fehlt der Mod die Liste der Spenden), keine Befehle {@code /ahs} und {@code /bzs}, kein Knopf fuer Pet-Stufe 100 und keine
 * Sterne; die Vorschlaege kommen aus der Item-Liste von Hypixel ({@link SearchNames}), nicht aus dem NEU-Repo, und stehen mit den Namen, die mit der Eingabe beginnen, zuerst.
 */
public final class SearchOverlay {

    /** Das Schild, das uebernommen wurde (null: keines offen) und welche Seite (in 26.3 ein {@link SignTextSlot}, vorn oder hinten) */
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

    // ------------------------------------------------------------------ Einsprung

    /**
     * Vom Mixin aus, wenn ein Schild aufgehen soll: Ist es ein Suchschild im Basar oder im Auktionshaus und das Overlay dafuer an, geht stattdessen das Fenster auf.
     *
     * @return ob das Schild uebernommen wurde (das Mixin laesst dann das Schild zu); false bei jedem Zweifel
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

    /** Die vier Zeilen eines Schildes als Text; fehlt eine, ist sie leer */
    static String[] linesOf(List<Component> messages) {
        String[] lines = new String[4];
        for (int i = 0; i < 4; i++) lines[i] = messages != null && i < messages.size() && messages.get(i) != null ? messages.get(i).getString() : "";
        return lines;
    }

    // ------------------------------------------------------------------ Zustand fuer das Fenster

    public static Place place() {
        return place;
    }

    public static String search() {
        return search;
    }

    /** Die Eingabe hat sich geaendert: neu vorschlagen */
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

    /** Die letzten Suchen an diesem Ort, die neueste zuerst, hoechstens so viele, wie die Einstellung sagt */
    public static List<String> history() {
        List<String> all = place == Place.BAZAAR ? config().bazaarHistory : config().auctionHistory;
        int length = Math.max(0, config().historyLength);
        return all.size() > length ? new ArrayList<>(all.subList(0, length)) : new ArrayList<>(all);
    }

    /** Einen Eintrag aus dem Verlauf loeschen (der Index zaehlt in {@link #history()}) */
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

    // ------------------------------------------------------------------ Fertigmachen

    /**
     * Das Fenster schliesst: Der Text geht auf das Schild (bei "abgebrochen" ein leerer - wie bei Skyblocker mit Escape; am Spiel ungeprueft, was Hypixel daraus macht).
     * Geschieht nur einmal je Schild.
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
            // Die dritte und vierte Zeile bleiben, wie das Schild sie traegt ("^^^^^^^^^^^^^^^", "Enter query"); die Eingabe steht in den ersten beiden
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
