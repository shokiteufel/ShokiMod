package com.shokiteufel.shokimod.chat;

import java.util.regex.Pattern;

/**
 * Reads the kind of a chat line ({@link ChatLineKind}) - the basis of the tabs (Chat > Chat Tabs).
 *
 * <p>Origin: Skysoft's Chat Tabs ({@code ChatMessageClassifier}, {@code ChatTabMessageRouter}; read in the clone). From there come the three lists of server messages that belong to party,
 * guild and friends, and the officer chat within the guild. A line written by a player is recognized here by the parser of Player Messages ({@link PlayerChatParser},
 * from SkyHanni): it checks the color of the colon and is therefore stricter than a mere "Name: text". The implementation is our own work.
 *
 * <p><b>Public chat:</b> In SkyBlock, Hypixel puts the SkyBlock level ({@code [290]}) and usually a rank ({@code [MVP+]}) in front of every line. A line "word: text" without either
 * (and not from your own name) is not a player line but server text with a colon ("Reminder: ...", "Warning: ...") - it counts as {@link ChatLineKind#OTHER}.
 * A player line with neither level nor rank is lost this way (it then appears under NPC instead of General), but never more than that.
 *
 * <p>Pure: the text comes as {@link StyledText}, your own name and the private island as parameters.
 */
final class ChatLineClassifier {

    /** "Officer > [MVP+] Name [Rank]: Text" - the guild, only the officers */
    private static final Pattern OFFICER = Pattern.compile("^Officer > .+?: .*$", Pattern.DOTALL);

    private static final Pattern PARTY_SYSTEM = Pattern.compile("^(?:"
            + "Party invite from .+|"
            + ".+ has invited you to join their party!|"
            + ".+ invited .+ to the party!(?: They have 60 seconds to accept\\.)?|"
            + "You have 60 seconds to accept\\. Click here to join!|"
            + "You have joined .+'s party!|"
            + "You'll be partying with: .+|"
            + ".+ joined the party\\.|"
            + ".+ has disconnected, they have \\d+ minutes to rejoin before (?:they are removed from the party|the party is disbanded)\\.|"
            + ".+ has rejoined\\.|"
            + "You left the party\\.|"
            + ".+ has left the party\\.|"
            + "You have been (?:removed|kicked) from the party.*|"
            + ".+ has been removed from the party\\.|"
            + "Kicked .+ because they were offline\\.|"
            + ".+ was removed from your party because they disconnected\\.|"
            + ".+ has disbanded the party!|"
            + "The party was disbanded.*|"
            + "The party was transferred to .+|"
            + ".+ was (?:promoted to Party Moderator|demoted to Party Member).*|"
            + ".+ has (?:promoted .+ to Party Moderator|demoted .+ to Party Member).*|"
            + "Party chat is (?:now )?(?:muted|unmuted).*|"
            + "All [Ii]nvite is now (?:enabled|disabled).*|"
            + "You are not (?:currently )?in a party(?: right now)?\\.|"
            + "Party Members \\(\\d+\\)|"
            + "Party (?:Leader|Moderators|Members):.*"
            + ")$");

    private static final Pattern GUILD_SYSTEM = Pattern.compile("^(?:"
            + "Guild > .+ (?:joined|left)\\.|"
            + "\\[Guild] .+|"
            + "Guild invite from .+|"
            + ".+ has invited you to join their guild!|"
            + "You have been invited to join .+ guild!|"
            + "You left the guild!|"
            + ".+ (?:joined|left) the guild\\.|"
            + ".+ (?:was|has been) kicked from the guild\\.|"
            + "The guild was disbanded.*|"
            + "Guild chat is (?:now )?(?:muted|unmuted).*|"
            + "Guild (?:Name|Master|Members|Level|Created|MOTD):.*"
            + ")$");

    private static final Pattern DIRECT_SYSTEM = Pattern.compile("^(?:"
            + "Friend request from .+|"
            + "You sent a friend request to .+!|"
            + "The friend request to .+ has expired\\.|"
            + "You are now friends with .+|"
            + ".+ is now your friend!|"
            + "You removed .+ from your friends list!|"
            + ".+ removed you from their friends list!|"
            + ".+ is (?:now|no longer) a best friend!|"
            + "Friend > .+ (?:joined|left)\\.|"
            + "You have no friends(?: online)?\\.|"
            + "You don't have any friends.*|"
            + "You cannot message (?:this player|yourself)[.!]|"
            + "You don't have anyone to reply to!|"
            + "This player has private messages disabled\\.|"
            + "You must wait .+ before messaging this player again\\.|"
            + "Friends(?: List)?(?: .*)?"
            + ")$");

    private ChatLineClassifier() {
    }

    /**
     * Pure: the kind of a line.
     *
     * @param line          the line with its styles (the color of the colon decides for public chat)
     * @param ownName       your own player name (your own line has no color code before the colon); may be empty
     * @param privateIsland whether you are on the private island (there the names carry more brackets)
     */
    static ChatLineKind classify(StyledText line, String ownName, boolean privateIsland) {
        String plain = line.plain().trim();
        if (plain.isEmpty()) return ChatLineKind.OTHER;
        if (PlayerChatParser.mayBePlayerChat(plain)) {
            if (OFFICER.matcher(plain).matches()) return ChatLineKind.GUILD_CHAT;
            PlayerChatParser.Parsed parsed = PlayerChatParser.parse(line, ownName, privateIsland);
            if (parsed != null) {
                ChatLineKind kind = kindOf(parsed, ownName);
                if (kind != ChatLineKind.OTHER) return kind;
            }
        }
        return classifyPlain(plain);
    }

    /** Pure: the server messages that belong to party, guild or friends; everything else is OTHER */
    static ChatLineKind classifyPlain(String plain) {
        if (PARTY_SYSTEM.matcher(plain).matches()) return ChatLineKind.PARTY_SYSTEM;
        if (GUILD_SYSTEM.matcher(plain).matches()) return ChatLineKind.GUILD_SYSTEM;
        if (DIRECT_SYSTEM.matcher(plain).matches()) return ChatLineKind.DIRECT_SYSTEM;
        return ChatLineKind.OTHER;
    }

    /** Pure: the kind of a parsed player line ({@link ChatRewrites} reads it too when it rewrites the line) */
    static ChatLineKind kindOf(PlayerChatParser.Parsed parsed, String ownName) {
        return switch (parsed.kind()) {
            case PARTY -> ChatLineKind.PARTY_CHAT;
            case GUILD -> ChatLineKind.GUILD_CHAT;
            case PRIVATE -> ChatLineKind.PRIVATE_CHAT;
            case COOP -> ChatLineKind.COOP_CHAT;
            case SHOW_ITEM -> ChatLineKind.PUBLIC;
            case ALL -> looksLikeAPlayer(parsed, ownName) ? ChatLineKind.PUBLIC : ChatLineKind.OTHER;
        };
    }

    /** A line "word: text" is a player if it carries the SkyBlock level or a rank - or is your own name */
    private static boolean looksLikeAPlayer(PlayerChatParser.Parsed parsed, String ownName) {
        if (parsed.level() != null) return true;
        String author = parsed.author().plain();
        if (author.indexOf('[') >= 0) return true;
        return ownName != null && !ownName.isEmpty() && author.endsWith(ownName);
    }
}
