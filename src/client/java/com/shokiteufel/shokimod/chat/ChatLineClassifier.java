package com.shokiteufel.shokimod.chat;

import java.util.regex.Pattern;

/**
 * Liest die Art einer Chatzeile ({@link ChatLineKind}) - die Grundlage der Reiter (Chat > Chat Tabs).
 *
 * <p>Herkunft: Skysofts Chat Tabs ({@code ChatMessageClassifier}, {@code ChatTabMessageRouter}; am Klon gelesen). Von dort stammen die drei Listen der Meldungen des Servers, die zu Party,
 * Gilde und Freunden gehoeren, und der Offiziers-Chat in der Gilde. Eine Zeile, die ein Spieler geschrieben hat, erkennt hier der Zerleger von Player Messages ({@link PlayerChatParser},
 * von SkyHanni): Er prueft die Farbe des Doppelpunkts und ist damit schaerfer als ein blosses "Name: Text". Die Umsetzung ist eigene Arbeit.
 *
 * <p><b>Chat an alle:</b> Hypixel setzt in SkyBlock vor jede Zeile die SkyBlock-Stufe ({@code [290]}) und meist einen Rang ({@code [MVP+]}). Eine Zeile "Wort: Text" ohne beides
 * (und nicht vom eigenen Namen) ist keine Spielerzeile, sondern Text des Servers mit einem Doppelpunkt ("Reminder: ...", "Warning: ...") - sie zaehlt als {@link ChatLineKind#OTHER}.
 * Eine Spielerzeile ganz ohne Stufe und Rang geht so zwar verloren (sie steht dann unter NPC statt General), aber nie mehr als das.
 *
 * <p>Rein: der Text kommt als {@link StyledText}, der eigene Name und die Privatinsel als Parameter.
 */
final class ChatLineClassifier {

    /** "Officer > [MVP+] Name [Rang]: Text" - die Gilde, nur die Offiziere */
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
     * Rein: Die Art einer Zeile.
     *
     * @param line          die Zeile mit ihren Stilen (die Farbe des Doppelpunkts entscheidet bei Chat an alle)
     * @param ownName       der eigene Spielername (die eigene Zeile hat keinen Farbcode vor dem Doppelpunkt); darf leer sein
     * @param privateIsland ob man auf der Privatinsel steht (dort tragen die Namen mehr Klammern)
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

    /** Rein: Die Meldungen des Servers, die zu Party, Gilde oder Freunden gehoeren; alles andere ist OTHER */
    static ChatLineKind classifyPlain(String plain) {
        if (PARTY_SYSTEM.matcher(plain).matches()) return ChatLineKind.PARTY_SYSTEM;
        if (GUILD_SYSTEM.matcher(plain).matches()) return ChatLineKind.GUILD_SYSTEM;
        if (DIRECT_SYSTEM.matcher(plain).matches()) return ChatLineKind.DIRECT_SYSTEM;
        return ChatLineKind.OTHER;
    }

    /** Rein: Die Art einer zerlegten Spielerzeile (auch {@link ChatRewrites} liest sie, wenn es die Zeile umschreibt) */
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

    /** Eine Zeile "Wort: Text" ist ein Spieler, wenn sie die SkyBlock-Stufe oder einen Rang traegt - oder der eigene Name ist */
    private static boolean looksLikeAPlayer(PlayerChatParser.Parsed parsed, String ownName) {
        if (parsed.level() != null) return true;
        String author = parsed.author().plain();
        if (author.indexOf('[') >= 0) return true;
        return ownName != null && !ownName.isEmpty() && author.endsWith(ownName);
    }
}
