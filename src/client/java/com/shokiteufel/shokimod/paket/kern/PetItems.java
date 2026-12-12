package com.shokiteufel.shokimod.paket.kern;

import com.shokiteufel.shokimod.util.TextCodes;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which goods are pet items (Tier Boost, Textbook, Lucky Clover ...)? The core needs this for the swap: a pet receives a pet item
 * through a right click on the pet in the world, which consumes it; the old one comes back into the inventory, without a chat line, without a click and
 * without a mob death before - it looked like a find and ended up in the profit tracker.
 *
 * <p>A pet item is recognized by its id ({@code PET_ITEM_...}) or by the last line of the description ("LEGENDARY PET ITEM"). Many
 * pet items do not carry the prefix (BIGGER_TEETH, REINFORCED_SCALES ...), so the hookup learns the id from the description
 * as soon as it sees the goods for the first time. No Minecraft types: the hookup only passes in the line.
 */
public final class PetItems {
    private static final Set<String> GELERNT = ConcurrentHashMap.newKeySet();
    /** Ids whose description has already been read and named no pet item: do not read it again on every packet */
    private static final Set<String> GEPRUEFT = ConcurrentHashMap.newKeySet();
    private static final int GEPRUEFT_MAX = 4096;

    private PetItems() {
    }

    /** Are the goods a pet item? */
    public static boolean ist(String id) {
        return id != null && (id.startsWith("PET_ITEM_") || GELERNT.contains(id));
    }

    /** Does the description of these goods still need to be read? No, if they already count as a pet item or have already been checked */
    public static boolean lesenNoetig(String id) {
        return id != null && !id.startsWith("PET_ITEM_") && !GELERNT.contains(id) && !GEPRUEFT.contains(id);
    }

    /**
     * The last line of the description of some goods: "LEGENDARY PET ITEM" makes them a pet item. Lines with color codes are allowed.
     * A pet itself ("LEGENDARY PET") and everything else does not count.
     */
    public static void pruefen(String id, String letzteZeile) {
        if (id == null) {
            return;
        }
        if (beschriftung(letzteZeile)) {
            GELERNT.add(id);
            return;
        }
        if (GEPRUEFT.size() >= GEPRUEFT_MAX) {
            GEPRUEFT.clear();
        }
        GEPRUEFT.add(id);
    }

    /** Does the line read "<SELTENHEIT> PET ITEM"? */
    static boolean beschriftung(String zeile) {
        if (zeile == null) {
            return false;
        }
        String s = TextCodes.stripLegacy(zeile).trim().toUpperCase(Locale.ROOT);
        return s.endsWith(" PET ITEM");
    }

    /** For tests: forget everything learned */
    static void vergessen() {
        GELERNT.clear();
        GEPRUEFT.clear();
    }
}
