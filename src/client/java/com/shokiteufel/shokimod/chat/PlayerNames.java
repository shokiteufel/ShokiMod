package com.shokiteufel.shokimod.chat;

import java.util.regex.Pattern;

/**
 * The player name from a piece of chat: "[MVP+] Throwpo" and "[VIP] Name ●" become "Throwpo" and "Name".
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code StringUtils.cleanPlayerName}). From there comes the rule of stripping a rank in square brackets and characters before and after;
 * the implementation is our own work: Java, in plain text.
 */
public final class PlayerNames {

    private static final Pattern RANK = Pattern.compile("\\[[^\\]]*\\]");
    /** A Minecraft colour or format code: the section sign and one character after it ("§b", "§l") */
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    private static final Pattern NOT_A_NAME_CHARACTER = Pattern.compile("[^A-Za-z0-9_]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private PlayerNames() {
    }

    /**
     * The name, or an empty text if nothing of it remains.
     *
     * <p>Colour codes are removed first. Hypixel writes them into the text ("Click here to view §bThrowpo§e's profile"), and without this step the letters of the codes of "§bThrowpo§e"
     * remained: "bThrowpoe" - a name that looks like one and belongs to no player (up to 2.9.1 all friends from {@code /friend list} got into the list like that,
     * and no name matched what you typed).
     */
    static String clean(String raw) {
        if (raw == null) return "";
        String text = RANK.matcher(COLOUR_CODE.matcher(raw).replaceAll("").replace('●', ' ')).replaceAll(" ").trim();
        if (text.isEmpty()) return "";
        String[] parts = WHITESPACE.split(text);
        return NOT_A_NAME_CHARACTER.matcher(parts[parts.length - 1]).replaceAll("");
    }

    /** A player name as the mod understands it: up to 16 letters, digits and underscores (public: the party box also asks before it has a head looked up) */
    public static boolean isName(String name) {
        return name != null && name.length() >= 1 && name.length() <= 16 && !NOT_A_NAME_CHARACTER.matcher(name).find();
    }
}
