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
 * The search for an item in the Bazaar or in the Auction House - to where it is sold.
 *
 * <p>Request of the user (28.11.): "when one clicks on the item name in Craft cost, the Bazaar or the Auction House opens with it, depending on where it is" - and a
 * search by key for the item under the pointer ({@link ItemSearchKey}). Both go through this class. The rule: if the Bazaar lists the item, {@code /bz <Name>} is used;
 * otherwise the Auction House with {@code /ahs <Name>}. The Bazaar knows its goods under the name from the item list ({@link BazaarFlips#searchName}: "Sunset 1" is called differently there
 * than in the display), the Auction House searches for the name of the item without reforge ("Hyperion", not "Withered Hyperion with three stars").
 *
 * <p>Whether the Bazaar lists the item is told by the same list as for the prices ({@link ItemValue#bazaarPrice}): every identifier the item may have (see
 * {@link SkyBlockItems#priceCandidates} and {@link BazaarIds#candidates}) is asked for in turn, the first one in the Bazaar counts. If the list is not loaded yet, nothing is
 * searched and a line appears in chat - otherwise a Bazaar item would go to the Auction House because the list is empty.
 */
public final class ItemSearch {

    /** Where the search happens */
    public enum Where {
        BAZAAR,
        AUCTION_HOUSE
    }

    /** The search: where, and the command (without slash) */
    public record Search(Where where, String command) {
    }

    /** No item name is longer; the limit protects the command from nonsense from foreign descriptions */
    static final int MAX_NAME = 100;

    private ItemSearch() {
    }

    // ------------------------------------------------------------------ pure

    /** A name for a command: without color codes, without control characters, whitespace to one space, not longer than {@link #MAX_NAME} */
    static String sanitize(String name) {
        if (name == null) return "";
        String text = name.replaceAll("§.", "").replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
        if (text.length() > MAX_NAME) text = text.substring(0, MAX_NAME).trim();
        return text;
    }

    /**
     * Pure: where and with what to search.
     *
     * @param candidates     the identifiers the item may have in the Bazaar, the most likely first
     * @param onBazaar       whether the Bazaar lists this identifier
     * @param bazaarName     the name under which the Bazaar finds the identifier
     * @param auctionName    the name for the Auction House
     * @return the search, or null if there is no name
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

    /** All identifiers under which the Bazaar might list the item: first those from its SkyBlock identifier, then those from the name */
    static List<String> candidatesOf(String id, String name) {
        Set<String> out = new LinkedHashSet<>();
        if (id != null && !id.isBlank()) out.addAll(SkyBlockItems.priceCandidates(id));
        out.addAll(BazaarIds.candidates(name));
        return new ArrayList<>(out);
    }

    /** The name for the Auction House: the name from the item list, otherwise the shown one */
    static String auctionNameOf(String id, String name) {
        String listed = id == null ? null : ItemNames.displayName(id);
        return listed == null || listed.isBlank() ? name : listed;
    }

    // ------------------------------------------------------------------ searching

    /**
     * Search for the item: in the Bazaar if it lists it, otherwise in the Auction House.
     *
     * @param id   the SkyBlock identifier of the item, or null (an item without one, for instance from the name alone)
     * @param name the shown name (with or without color codes)
     * @return whether a search was sent
     */
    public static boolean start(String id, String name) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.getConnection() == null) return false;
        String shown = sanitize(name);
        if (shown.isEmpty() && (id == null || id.isBlank())) return false;

        // The list of Bazaar goods refreshes itself; here it is only requested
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
