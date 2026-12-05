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
 * Inventory > Quick search: ueber dem Fenster des Basars und des Auktionshauses bis zu sechs Knoepfe mit Suchen, die man sich selbst gespeichert hat - ein Klick sucht
 * ({@code /bz <Name>} im Basar, {@code /ahs <Name>} im Auktionshaus), ein Rechtsklick aendert oder loescht den Knopf, das "+" legt einen neuen an. Der Knopf traegt das Bild des
 * Gegenstands.
 *
 * <p>Wunsch des Users (5.12.): "ueber dem Fenster bis zu 6 Buttons, die man sich selber beschriften kann, um schnell zu suchen, mit Vervollstaendigung wie bei der neuen Item-Suche; der
 * Button soll das Icon des Items uebernehmen" - und "Standard-Icon soll einfach ein + sein".
 *
 * <p>Die Knoepfe sind echte Bauteile ({@link QuickSearchButton}), die beim Aufbau des Fensters dazukommen (Ereignis {@code ScreenEvents.AFTER_INIT} der Fabric-API): Sie zeichnen und
 * nehmen den Klick selbst an, ohne Einsprung in das Spiel. Das Eingabefenster ({@link QuickSearchEditScreen}) legt sich kurz ueber das Fenster des Basars und kehrt danach zu
 * ihm zurueck: Dabei schliesst {@code AbstractContainerScreen.removed()} das Fenster nicht beim Server (das tut erst {@code onClose()}, per javap in 26.3 nachgesehen).
 *
 * <p><b>Ein Klick ist eine Handlung am Server:</b> Es geht genau ein Befehl je Klick, nie von selbst.
 */
public final class QuickSearch {

    private static boolean failedOnce = false;

    private QuickSearch() {
    }

    private static ModConfig.QuickSearchCategory config() {
        return ModConfig.INSTANCE.inventory.bazaarAuction.quickSearch;
    }

    /** Beim Start: bei jedem Aufbau eines Fensters nachsehen, ob Knoepfe dazukommen (auch nach einer Groessenaenderung und nach der Rueckkehr vom Eingabefenster) */
    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> onInit(screen));
    }

    // ------------------------------------------------------------------ Aufbau

    /** Welcher Ort ist es, nach dem Titel des Fensters und den Schaltern? null: keiner (die Knoepfe fuer diesen Ort sind aus, oder es ist kein Fenster des Basars oder des Auktionshauses) */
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

    /** Das Bild zum Namen: das erste Item der Liste, das so heisst; null, wo die Liste keines kennt (dann steht der erste Buchstabe auf dem Knopf) */
    public static ItemStack iconFor(String name) {
        if (name == null || name.isEmpty()) return null;
        List<String> ids = ItemNames.idsFor(name);
        if (ids.isEmpty()) return null;
        ItemStack stack = ItemIcons.stackFor(ids.get(0));
        return stack == null || stack.isEmpty() ? null : stack;
    }

    // ------------------------------------------------------------------ Liste

    /** Die Knoepfe dieses Ortes, in der Reihenfolge, in der sie stehen */
    public static List<String> names(Place place) {
        return QuickSearchRules.normalize(place == Place.BAZAAR ? config().bazaarButtons : config().auctionButtons);
    }

    private static void setNames(Place place, List<String> names) {
        if (place == Place.BAZAAR) config().bazaarButtons = names;
        else config().auctionButtons = names;
        ModConfig.INSTANCE.saveNow();
    }

    /** Den Namen an dieser Stelle setzen; {@code index < 0} hat noch keinen Knopf und haengt hinten an. Ein leerer Name loescht den Knopf */
    public static void save(Place place, int index, String name) {
        List<String> old = names(place);
        setNames(place, index < 0 || index >= old.size() ? QuickSearchRules.add(old, name) : QuickSearchRules.replace(old, index, name));
    }

    /** Den Knopf an dieser Stelle loeschen */
    public static void remove(Place place, int index) {
        setNames(place, QuickSearchRules.remove(names(place), index));
    }

    // ------------------------------------------------------------------ Klick

    /**
     * Suchen: {@code /bz <Name>} im Basar, {@code /ahs <Name>} im Auktionshaus - der Ort bestimmt den Befehl (ein Name, der im Basar steht, gibt es im Auktionshaus nicht).
     *
     * @return ob ein Befehl geschickt wurde
     */
    public static boolean search(Place place, String name) {
        Minecraft client = Minecraft.getInstance();
        String command = QuickSearchRules.commandFor(place, name);
        if (command == null || client.player == null || client.getConnection() == null) return false;
        client.getConnection().sendCommand(command);
        return true;
    }

    /** Das Eingabefenster auf, ueber dem Fenster des Basars; {@code index < 0}: ein neuer Knopf */
    private static void edit(Screen parent, Place place, int index) {
        try {
            Minecraft.getInstance().setScreenAndShow(new QuickSearchEditScreen(parent, place, index));
        } catch (RuntimeException e) {
            warnOnce("opening the input window failed", e);
        }
    }

    /**
     * Wohin das Eingabefenster zurueckkehrt: zum Fenster des Basars, wenn der Server es noch offen haelt (sein Menue ist noch das des Spielers), sonst zu keinem - dann ginge ein
     * Fenster auf, das der Server schon geschlossen hat.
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
