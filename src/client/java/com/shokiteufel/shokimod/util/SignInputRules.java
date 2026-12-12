package com.shokiteufel.shokimod.util;

/**
 * Which SkyBlock signs are number signs (bid, price, amount) and which are not? Pure: no Minecraft types, the four lines come in as texts.
 *
 * Origin of the idea: Skyblocker (LGPL-3.0, {@code AbstractSignEditScreenMixin}). The markers come from there: Hypixel writes fifteen arrows
 * ({@code ^^^^^^^^^^^^^^^}) into the second line below the input and into the third and fourth line what you are supposed to enter ("Enter price" / "per unit", "Your auction" /
 * "starting bid"); search signs (/recipes, /shards, /bestiary: "... your" / "... query"), the sign for a name ("Enter name") are not number signs; a
 * price sign has the word "price" in the third line. The implementation is our own work.
 */
public final class SignInputRules {

    /** The second line of an input sign */
    static final String INPUT_MARKER = "^^^^^^^^^^^^^^^";
    /** Short form, for example for the amount in Super Craft */
    static final String ALT_INPUT_MARKER = "^^^^^^";
    static final String NAME_PROMPT = "Enter name";

    private SignInputRules() {
    }

    /** Is this a sign on which you enter a number? {@code lines} are the four lines of the sign (the first is the input) */
    public static boolean isNumberSign(String[] lines) {
        if (lines == null || lines.length < 4) return false;
        String marker = lines[1];
        String prompt = lines[2];
        if (marker == null || prompt == null) return false;
        if (!INPUT_MARKER.equals(marker) && !ALT_INPUT_MARKER.equals(marker)) return false;
        if (prompt.endsWith("your") || prompt.endsWith("query")) return false;
        return !NAME_PROMPT.equals(prompt);
    }

    /** A price sign: Hypixel accepts decimal places there; for all others (bid, amount) a whole number */
    public static boolean isPriceSign(String[] lines) {
        return lines != null && lines.length >= 3 && lines[2] != null && lines[2].contains("price");
    }
}
