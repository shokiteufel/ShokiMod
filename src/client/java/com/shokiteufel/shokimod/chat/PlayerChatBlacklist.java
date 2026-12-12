package com.shokiteufel.shokimod.chat;

import java.util.List;
import java.util.Locale;

/**
 * Chat (part 4) > Player Messages > Chat Filter: the words for which a player's message turns grey.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code PlayerChatFilter}, {@code MultiFilter}). From there comes the kind of matching: the message in lower case against
 * five lists - equals, starts with, ends with, contains, contains as a whole word -, one hit in any of them is enough. The implementation is our own work: Java.
 *
 * <p>The words are NOT SkyHanni's: its list is not in the source code but in a file of its repo ({@code PlayerChatFilter}, loaded at
 * start) - it is not available to this mod. This small list is our own work and covers only the obvious: advertising for servers and accounts, freebie
 * bait. It can be extended here in one place.
 */
final class PlayerChatBlacklist {

    /** The whole message is exactly that */
    private static final List<String> EQUALS = List.of();
    /** The message starts like this */
    private static final List<String> STARTS_WITH = List.of("guild recruiting", "recruiting for", "lf guild");
    /** The message ends like this */
    private static final List<String> ENDS_WITH = List.of();
    /** The message contains this anywhere */
    private static final List<String> CONTAINS = List.of(
            "discord.gg/", "discord.com/invite", "free coins", "free gems", "free rank", "selling account", "selling my account",
            "buying account", "buy my account", "sell your account");
    /** The message contains this as a whole word (separated by spaces) */
    private static final List<String> CONTAINS_WORD = List.of("giveaway", "giveaways");

    private PlayerChatBlacklist() {
    }

    /** Is a word of the block list in the message? Upper and lower case do not matter */
    static boolean matches(String message) {
        if (message == null || message.isEmpty()) return false;
        String s = message.toLowerCase(Locale.ROOT);
        for (String e : EQUALS) {
            if (s.equals(e)) return true;
        }
        for (String e : STARTS_WITH) {
            if (s.startsWith(e)) return true;
        }
        for (String e : ENDS_WITH) {
            if (s.endsWith(e)) return true;
        }
        for (String e : CONTAINS) {
            if (s.contains(e)) return true;
        }
        for (String word : s.split(" ")) {
            String w = word.strip();
            for (String e : CONTAINS_WORD) {
                if (w.equals(e)) return true;
            }
        }
        return false;
    }
}
