package com.shokiteufel.shokimod.chat;

import net.minecraft.network.chat.Style;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat (part 4) > Player Messages and Translator: breaks a player's chat line into its parts (SkyBlock level, name including rank, guild rank, message ...).
 * Each part remains a {@link StyledText} section of the line - with its colours, its click and its hover text.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code PlayerChatManager}). From there come the six kinds of lines (chat to everyone, co-op, party, guild, private
 * message, "/show") and for each kind the pattern together with the {@code REGEX-TEST} examples, the private island ranks ({@code privateIslandRank}, {@code privateIslandGuest})
 * and the rule that a line without a colour code before the colon may only be your own. The implementation is our own work: Java; the patterns run against the
 * plain text, SkyHanni's colour codes (such as the {@code §f} before the colon) are read as the colour of the character. This way it makes no difference whether Hypixel writes a colour as
 * a code in the text or as a style of a component. If nothing fits safely, the line is not a player line (result null) and stays as it is.
 */
final class PlayerChatParser {

    /** The kind of line */
    enum Kind { ALL, COOP, PARTY, GUILD, PRIVATE, SHOW_ITEM }

    /**
     * A broken-down player line. Not every part exists in every kind: {@code level} is missing in party, guild, co-op and private messages, {@code guildRank}
     * only exists in the guild, {@code action} only for "/show".
     *
     * @param level             the SkyBlock level (only the digits, without brackets; the colour of the level is in the style), or null
     * @param author            the name including rank and characters before it ("♫ [MVP+] lrg89"), without private island ranks
     * @param guildRank         the guild rank ("[Em]"), or null
     * @param message           the message; for "/show" the item
     * @param action            "is holding", "has" ... (only "/show"), or null
     * @param outgoing          only for private messages: "To" (sent) instead of "From"
     * @param chatColour        the colour before the colon: {@code 'f'}, {@code '7'} or 0 (none)
     * @param privateIslandRank the rank that the island assigns ("[Buddy ツ]"), or null
     * @param privateIslandGuest the guest marker ("[✌]"), or null
     */
    record Parsed(Kind kind, StyledText level, StyledText author, StyledText guildRank, StyledText message, StyledText action, boolean outgoing, char chatColour,
                  StyledText privateIslandRank, StyledText privateIslandGuest) {

        /** Does the click translate this kind? As with SkyHanni all except "/show" */
        boolean translatable() {
            return kind != Kind.SHOW_ITEM;
        }
    }

    // ---- patterns (against the plain text) ----

    /** "[266] ♫ [MVP+] lrg89: a" - the level, the name with character and rank before it, the colon */
    private static final Pattern ALL = Pattern.compile("^(?:\\[(\\d+)] )?((?:[^ ] )?(?:\\[[^\\]]+] )?[^ ]+?): (.*)$", Pattern.DOTALL);
    /** Like {@link #ALL}, but with up to three brackets before the name: on the private island the guest marker and the island's rank are added to Hypixel's rank */
    private static final Pattern ALL_ISLAND = Pattern.compile("^(?:\\[(\\d+)] )?((?:[^ ] )?(?:\\[[^\\]]+] ){0,3}[^ ]+?): (.*)$", Pattern.DOTALL);
    /** "Party > [MVP+] lrg89: peee" */
    private static final Pattern PARTY = Pattern.compile("^Party > ([^:]*): (.*)$", Pattern.DOTALL);
    /** "Co-op > nea89o: hallooooo" */
    private static final Pattern COOP = Pattern.compile("^Co-op > ([^:]+): (.*)$", Pattern.DOTALL);
    /** "Guild > [MVP+] lrg89 [Iron]: h" */
    private static final Pattern GUILD = Pattern.compile("^Guild > (.+?) ?(\\[\\w*])?: (.*)$", Pattern.DOTALL);
    /** "To [MVP+] Eisengolem: danke" - not "From stash: Wheat" */
    private static final Pattern PRIVATE = Pattern.compile("^(?!From stash: )(From|To) (\\[[ዞ\\w+]+] )?([^:]*): (.*)$", Pattern.DOTALL);
    /** "[209] [MVP+] lrg89 is holding [Heroic Aspect of the Void]" (with the "♲" of Ironman mode after the name) */
    private static final Pattern SHOW_ITEM = Pattern.compile(
            "^(?:\\[(\\d+)] )?(.*?)(?: ♲)*? (is holding|is friends with a|is wearing|has) (\\[.*)$", Pattern.DOTALL);

    /** The guest marker on a private island: "♫ [✌] [MVP+] lrg89" */
    private static final Pattern GUEST = Pattern.compile("^(.*)(\\[✌] )(.*)$", Pattern.DOTALL);
    /** A rank that the island assigns ("[Buddy ツ]"): any bracket that is not a Hypixel rank (MVP, VIP, YOUTUBE, ADMIN, MOD, GM) */
    private static final Pattern ISLAND_RANK = Pattern.compile("^(.*?)(\\[(?!MVP\\+*]|VIP|YOUTUBE|ADMIN|MOD|GM)[^\\]]+]) (.*)$", Pattern.DOTALL);

    private PlayerChatParser() {
    }

    /** The cheap pre-check before a pattern runs: a player line has a colon or is a "/show" line */
    static boolean mayBePlayerChat(String plain) {
        if (plain.indexOf(": ") >= 0) return true;
        return plain.indexOf(" has [") >= 0 || plain.indexOf(" is holding [") >= 0 || plain.indexOf(" is wearing [") >= 0
                || plain.indexOf(" is friends with a [") >= 0;
    }

    /**
     * Breaks down a line.
     *
     * @param line          the server's line with styles
     * @param ownName       your own player name (your own message has no colour code before the colon); may be empty
     * @param privateIsland whether you are on the private island (only there do the guest marker and the island's ranks exist)
     * @return the parts, or null if the line is not a player line
     */
    static Parsed parse(StyledText line, String ownName, boolean privateIsland) {
        String plain = line.plain();
        if (plain.isEmpty()) return null;

        Matcher m;
        if ((m = COOP.matcher(plain)).matches()) {
            if (!isWhite(line, m.start(2) - 2)) return null;
            return new Parsed(Kind.COOP, null, line.slice(m.start(1), m.end(1)), null, line.slice(m.start(2), m.end(2)), null, false, 'f', null, null);
        }
        if ((m = PARTY.matcher(plain)).matches()) {
            if (!isWhite(line, m.start(2) - 2)) return null;
            return new Parsed(Kind.PARTY, null, line.slice(m.start(1), m.end(1)), null, line.slice(m.start(2), m.end(2)), null, false, 'f', null, null);
        }
        if ((m = GUILD.matcher(plain)).matches()) {
            if (!isWhite(line, m.start(3) - 2)) return null;
            StyledText rank = m.start(2) < 0 ? null : line.slice(m.start(2), m.end(2));
            return new Parsed(Kind.GUILD, null, line.slice(m.start(1), m.end(1)), rank, line.slice(m.start(3), m.end(3)), null, false, 'f', null, null);
        }
        if ((m = PRIVATE.matcher(plain)).matches()) {
            // The rank before the name (group 2) does not belong to the name: SkyHanni rewrites the line without it
            return new Parsed(Kind.PRIVATE, null, line.slice(m.start(3), m.end(3)), null, line.slice(m.start(4), m.end(4)), null, "To".equals(m.group(1)), 'f',
                    null, null);
        }
        if ((m = SHOW_ITEM.matcher(plain)).matches()) {
            // SkyHanni's pattern requires a colour code immediately before " is holding": the piece with the action starts before the space and is grey.
            // Otherwise it is a sentence in an ordinary message ("Bob: has [x]") - then the pattern for the chat to everyone gets its turn
            int space = m.start(3) - 1;
            if (line.startsRun(space) && colourOf(line.styleAt(space)) == '7') {
                StyledText level = m.start(1) < 0 ? null : line.slice(m.start(1), m.end(1));
                return new Parsed(Kind.SHOW_ITEM, level, line.slice(m.start(2), m.end(2)), null, line.slice(m.start(4), m.end(4)),
                        line.slice(m.start(3), m.end(3)), false, 'f', null, null);
            }
        }
        if ((m = (privateIsland ? ALL_ISLAND : ALL).matcher(plain)).matches()) return parseAll(line, m, ownName, privateIsland);
        return null;
    }

    private static Parsed parseAll(StyledText line, Matcher m, String ownName, boolean privateIsland) {
        String authorPlain = m.group(2);
        if (authorPlain.contains("[NPC]")) return null;
        // The colour code before the colon: white or grey; if it is missing, it is only your own message. Any other colour: not a player line
        Style colon = line.styleAt(m.start(3) - 2);
        char colour = colourOf(colon);
        if (colon.getColor() != null && colour != 'f' && colour != '7') return null;
        if (colon.getColor() == null || colour == 0) {
            colour = 0;
            if (ownName == null || ownName.isEmpty() || !authorPlain.endsWith(ownName)) return null;
        }

        StyledText level = m.start(1) < 0 ? null : line.slice(m.start(1), m.end(1));
        StyledText author = line.slice(m.start(2), m.end(2));
        StyledText guest = null;
        StyledText islandRank = null;
        if (privateIsland) {
            Matcher g = GUEST.matcher(author.plain());
            if (g.matches() && colourOf(author.styleAt(g.start(2))) == 'a') {
                // The marker without the space after it; it is removed from the name together with the space
                guest = author.slice(g.start(2), g.end(2) - 1);
                author = author.slice(0, g.start(2)).append(author.slice(g.end(2), author.plain().length()));
            }
            Matcher r = ISLAND_RANK.matcher(author.plain());
            if (r.matches() && author.styleAt(r.start(2)).getColor() != null) {
                islandRank = author.slice(r.start(2), r.end(2));
                author = author.slice(0, r.start(2)).append(author.slice(r.end(2) + 1, author.plain().length()));
            }
        }
        return new Parsed(Kind.ALL, level, author, null, line.slice(m.start(3), m.end(3)), null, false, colour, islandRank, guest);
    }

    /** Is it white there? The colon of the chats with names is written white ({@code §f: }) */
    private static boolean isWhite(StyledText line, int index) {
        return colourOf(line.styleAt(index)) == 'f';
    }

    /** The letter of the colour ({@code '7'} for grey), or 0 */
    private static char colourOf(Style style) {
        return StyledText.colourCharOf(style);
    }
}
