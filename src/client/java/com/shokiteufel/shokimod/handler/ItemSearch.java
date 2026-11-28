package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.BazaarFlips;
import com.shokiteufel.shokimod.util.BazaarIds;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Die Suche nach einem Gegenstand im Basar oder im Auktionshaus - dahin, wo er verkauft wird.
 *
 * <p>Wunsch des Users (28.11.): "wenn man im Craft cost auf den Item-Namen klickt, oeffnet sich der Basar oder das Auktionshaus damit, je nachdem, wo es drin ist" - und eine
 * Suche per Taste fuer den Gegenstand unter dem Zeiger ({@link ItemSearchKey}). Beides geht durch diese Klasse. Die Regel: Fuehrt der Basar den Gegenstand, geht {@code /bz <Name>};
 * sonst das Auktionshaus mit {@code /ahs <Name>}. Der Basar kennt seine Waren unter dem Namen aus der Item-Liste ({@link BazaarFlips#searchName}: "Sunset 1" heisst dort anders
 * als in der Anzeige), das Auktionshaus sucht nach dem Namen des Gegenstands ohne Veredelung ("Hyperion", nicht "Withered Hyperion mit drei Sternen").
 *
 * <p>Ob der Basar den Gegenstand fuehrt, sagt dieselbe Liste wie bei den Preisen ({@link ItemValue#bazaarPrice}): Jede Kennung, die der Gegenstand haben kann (siehe
 * {@link SkyBlockItems#priceCandidates} und {@link BazaarIds#candidates}), wird der Reihe nach gefragt, die erste im Basar gilt. Ist die Liste noch nicht geladen, wird nichts
 * gesucht und es steht eine Zeile im Chat - sonst ginge ein Basar-Gegenstand ins Auktionshaus, weil die Liste leer ist.
 */
public final class ItemSearch {

    /** Wo gesucht wird */
    public enum Where {
        BAZAAR,
        AUCTION_HOUSE
    }

    /** Die Suche: wo, und der Befehl (ohne Schraegstrich) */
    public record Search(Where where, String command) {
    }

    /** Laenger ist kein Name eines Gegenstands; die Grenze schuetzt den Befehl vor Unsinn aus fremden Beschreibungen */
    static final int MAX_NAME = 100;

    private ItemSearch() {
    }

    // ------------------------------------------------------------------ rein

    /** Ein Name fuer einen Befehl: ohne Farbcodes, ohne Steuerzeichen, Leerraum auf ein Leerzeichen, nicht laenger als {@link #MAX_NAME} */
    static String sanitize(String name) {
        if (name == null) return "";
        String text = name.replaceAll("§.", "").replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
        if (text.length() > MAX_NAME) text = text.substring(0, MAX_NAME).trim();
        return text;
    }

    /**
     * Rein: Wo und womit gesucht wird.
     *
     * @param candidates     die Kennungen, die der Gegenstand im Basar haben kann, die wahrscheinlichste zuerst
     * @param onBazaar       ob der Basar diese Kennung fuehrt
     * @param bazaarName     der Name, unter dem der Basar die Kennung findet
     * @param auctionName    der Name fuer das Auktionshaus
     * @return die Suche, oder null, wenn kein Name da ist
     */
    static Search plan(List<String> candidates, Predicate<String> onBazaar, UnaryOperator<String> bazaarName, String auctionName) {
        for (String id : candidates) {
            if (id == null || id.isBlank() || !onBazaar.test(id)) continue;
            String name = sanitize(bazaarName.apply(id));
            if (!name.isEmpty()) return new Search(Where.BAZAAR, "bz " + name);
        }
        String name = sanitize(auctionName);
        return name.isEmpty() ? null : new Search(Where.AUCTION_HOUSE, "ahs " + name);
    }

    /** Alle Kennungen, unter denen der Basar den Gegenstand fuehren koennte: erst die aus seiner SkyBlock-Kennung, dann die aus dem Namen */
    static List<String> candidatesOf(String id, String name) {
        Set<String> out = new LinkedHashSet<>();
        if (id != null && !id.isBlank()) out.addAll(SkyBlockItems.priceCandidates(id));
        out.addAll(BazaarIds.candidates(name));
        return new ArrayList<>(out);
    }

    /** Der Name fuer das Auktionshaus: der Name aus der Item-Liste, sonst der gezeigte */
    static String auctionNameOf(String id, String name) {
        String listed = id == null ? null : ItemNames.displayName(id);
        return listed == null || listed.isBlank() ? name : listed;
    }

    // ------------------------------------------------------------------ Suchen

    /**
     * Den Gegenstand suchen: im Basar, wenn der ihn fuehrt, sonst im Auktionshaus.
     *
     * @param id   die SkyBlock-Kennung des Gegenstands, oder null (ein Gegenstand ohne, etwa aus dem Namen allein)
     * @param name der gezeigte Name (mit oder ohne Farbcodes)
     * @return ob eine Suche geschickt wurde
     */
    public static boolean start(String id, String name) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.getConnection() == null) return false;
        String shown = sanitize(name);
        if (shown.isEmpty() && (id == null || id.isBlank())) return false;

        // Die Liste der Basar-Waren holt sich selbst nach; hier wird sie nur angefragt
        ItemValue.prefetch();
        if (!ItemValue.BAZAAR.ready()) {
            tell(client, "The Bazaar list is still loading - try again in a moment.");
            return false;
        }
        Search search = plan(candidatesOf(id, shown), candidate -> ItemValue.bazaarPrice(candidate) != null, BazaarFlips::searchName, auctionNameOf(id, shown));
        if (search == null) return false;
        client.getConnection().sendCommand(search.command());
        return true;
    }

    private static void tell(Minecraft client, String text) {
        if (client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal(text).withStyle(ChatFormatting.GRAY)));
    }
}
