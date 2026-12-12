package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PlayerChatParser.Parsed;
import com.shokiteufel.shokimod.data.ModConfig.MessagePart;
import com.shokiteufel.shokimod.data.ModConfig.PlayerMessagesCategory;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat (part 4) > Player Messages: reassembles a player's chat line - the parts in the order of the setting, the level with or without brackets, the
 * name in the colour of the level or without rank, the message white or (for a word of the block list) grey.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code PlayerNameFormatter}, {@code PlayerChatModifier}). From there come the rules: the name is split at the first space into rank
 * and name; "ADMIN" (and with "Ignore YouTube Rank" also "YOUTUBE") stays as it is; "Level Color As Name" colours the name in the colour of the level, "Player Rank
 * Hider" removes the rank and colours the name aqua; the level is shown as {@code [290]} with grey brackets; the parts are joined with one space; in the chat to everyone
 * the colon is after the name, in party, guild and co-op the name of the chat comes before it ("Party > "), a private message starts with "From" or "To" and
 * loses its rank in doing so, and the rank hider also works on lines that are not player chat. The implementation is our own work: Java, the line is built piece by
 * piece ({@link StyledText}) - click and hover text of the message (a shown item, a link) remain.
 *
 * <p>Deviations from SkyHanni: if the message is on the block list, it is grey, even if "Same Chat Color" is on (with SkyHanni white wins there, and the
 * greying out would never be seen). The name keeps the colours it had (SkyHanni rewrites it with the colour of the rank and throws away colour codes in the name). Of the
 * patterns of the rank hider for lines that are not player chat, there is only the one with rank ("[MVP+] Name"): the three for names without rank ({@code §7Name§r}, {@code
 * §7Name's}, {@code §7Name §e...}) match every grey, green or gold single word - without the wording of the line they are not unambiguous.
 */
final class PlayerChatFormatter {

    private static final TextColor AQUA = TextColor.fromLegacyFormat(ChatFormatting.AQUA);
    private static final TextColor BLUE = TextColor.fromLegacyFormat(ChatFormatting.BLUE);
    private static final TextColor DARK_GRAY = TextColor.fromLegacyFormat(ChatFormatting.DARK_GRAY);
    private static final TextColor DARK_GREEN = TextColor.fromLegacyFormat(ChatFormatting.DARK_GREEN);
    private static final TextColor GRAY = TextColor.fromLegacyFormat(ChatFormatting.GRAY);
    private static final TextColor LIGHT_PURPLE = TextColor.fromLegacyFormat(ChatFormatting.LIGHT_PURPLE);
    private static final TextColor WHITE = TextColor.fromLegacyFormat(ChatFormatting.WHITE);

    private static final StyledText SPACE = StyledText.ofPlain(" ");
    private static final StyledText IRONMAN = StyledText.ofLegacy("§7♲");
    private static final StyledText BARBARIAN = StyledText.ofLegacy("§c⚒");
    private static final StyledText MAGE = StyledText.ofLegacy("§5ቾ");

    /** "[MVP+] Name" in a line that is not player chat: the rank and one to two spaces, then the name */
    private static final Pattern RANKED_NAME = Pattern.compile("\\[(?:VIP|MVP)\\+*] {1,2}(\\w{2,16})");

    private PlayerChatFormatter() {
    }

    /**
     * Reassemble a player's line with the settings.
     *
     * @param original the server's line
     * @param parsed   its parts
     * @param config   the settings of Player Messages
     * @param place    where you are (the tab list is only read if a part asks for Ironman or faction)
     * @return the new line, or null if it would look exactly like the old one
     */
    static StyledText format(StyledText original, Parsed parsed, PlayerMessagesCategory config, ChatPlace place) {
        StyledText message = parsed.message();
        StyledText out;
        switch (parsed.kind()) {
            case ALL -> {
                boolean filtered = config.chatFilter && PlayerChatBlacklist.matches(message.plain());
                Style colon = Style.EMPTY;
                if (parsed.chatColour() == 'f') colon = colon.withColor(WHITE);
                else if (parsed.chatColour() == '7') colon = colon.withColor(GRAY);
                if (filtered) {
                    // A message from the block list is grey - the colon too
                    colon = Style.EMPTY.withColor(GRAY);
                    message = recoloured(message, GRAY);
                } else if (config.sameChatColor) {
                    message = recoloured(message, WHITE);
                }
                out = nameFormat(parsed, config, place).append(StyledText.ofRuns(List.of(new StyledText.Run(": ", colon)))).append(message);
            }
            case COOP -> out = chatTitle("Co-op > ", AQUA).append(nameFormat(parsed, config, place)).append(whiteColon()).append(message);
            case GUILD -> out = chatTitle("Guild > ", DARK_GREEN).append(nameFormat(parsed, config, place)).append(whiteColon()).append(message);
            case PARTY -> out = chatTitle("Party ", BLUE).append(chatTitle("> ", DARK_GRAY)).append(nameFormat(parsed, config, place)).append(whiteColon())
                    .append(message);
            case PRIVATE -> {
                if (config.sameChatColor) message = recoloured(message, WHITE);
                out = chatTitle(parsed.outgoing() ? "To" : "From", LIGHT_PURPLE).append(SPACE).append(nameFormat(parsed, config, place)).append(whiteColon())
                        .append(message);
            }
            case SHOW_ITEM -> out = nameFormat(parsed, config, place).append(SPACE).append(recoloured(parsed.action(), GRAY)).append(SPACE).append(message);
            default -> {
                return null;
            }
        }
        return looksTheSame(out, original) ? null : out;
    }

    /**
     * Do the two lines look the same? The same text, and every visible character in the same colour and with the same formats (a space has no colour that you
     * can see). Then the server's line stays instead of being replaced by an identical one.
     */
    private static boolean looksTheSame(StyledText a, StyledText b) {
        String plain = a.plain();
        if (!plain.equals(b.plain())) return false;
        for (int i = 0; i < plain.length(); i++) {
            if (Character.isWhitespace(plain.charAt(i))) continue;
            if (!StyledText.codes(a.styleAt(i)).equals(StyledText.codes(b.styleAt(i)))) return false;
        }
        return true;
    }

    /**
     * Player Rank Hider in a line that is not player chat (a message about friends, the party, an auction ...): "[MVP+] Name" becomes "Name" in aqua.
     *
     * @return the new line, or null if there was nothing to change
     */
    static StyledText hideRanks(StyledText line) {
        String plain = line.plain();
        if (plain.indexOf('[') < 0) return null;
        Matcher m = RANKED_NAME.matcher(plain);
        List<int[]> hits = new ArrayList<>();
        while (m.find()) {
            // The rank is in green (VIP), aqua (MVP) or gold (MVP++); any other bracket does not belong to a rank
            char colour = StyledText.colourCharOf(line.styleAt(m.start()));
            if (colour == 'a' || colour == 'b' || colour == '6') hits.add(new int[] {m.start(), m.end(), m.start(1)});
        }
        if (hits.isEmpty()) return null;
        StyledText cur = line;
        for (int i = hits.size() - 1; i >= 0; i--) {
            int[] h = hits.get(i);
            Style nameStyle = cur.styleAt(h[2]).withColor(AQUA);
            cur = cur.replace(h[0], h[1], List.of(new StyledText.Run(plain.substring(h[2], h[1]), nameStyle)));
        }
        return cur;
    }

    // ---- the name with its parts ----

    /** The parts before the colon in the order of the setting, joined with one space */
    private static StyledText nameFormat(Parsed p, PlayerMessagesCategory cfg, ChatPlace place) {
        StyledText author = p.author();
        String authorPlain = author.plain();

        // One character and one space before the name is the emblem
        StyledText emblem = null;
        if (!authorPlain.isEmpty()) {
            int first = Character.charCount(authorPlain.codePointAt(0));
            if (authorPlain.length() > first + 1 && authorPlain.charAt(first) == ' ') {
                emblem = author.slice(0, first);
                author = author.slice(first + 1, authorPlain.length());
            }
        }

        StyledText level = levelPart(p.level(), cfg.hideLevelBrackets);
        TextColor levelColour = p.level() == null ? null : p.level().styleAt(0).getColor();
        StyledText name = nameWithRank(author, levelColour, cfg);

        StyledText out = StyledText.ofPlain("");
        Map<String, TabPlayers.Extra> tab = null;
        TabPlayers.Extra extra = null;
        for (MessagePart part : cfg.partsOrder) {
            if (part == null) continue;
            StyledText piece = null;
            switch (part) {
                case SKYBLOCK_LEVEL -> piece = level;
                case EMBLEM -> piece = emblem;
                case PLAYER_NAME -> piece = name;
                case GUILD_RANK -> piece = p.guildRank();
                case PRIVATE_ISLAND_RANK -> piece = p.privateIslandRank();
                case PRIVATE_ISLAND_GUEST -> piece = p.privateIslandGuest();
                case CRIMSON_FACTION, MODE_IRONMAN -> {
                    // What the tab list knows about the player: only read when a part asks for it
                    if (tab == null) {
                        tab = place.tabPlayers();
                        extra = tab.get(TabPlayers.nameOf(author.plain()));
                    }
                    if (extra != null) {
                        if (part == MessagePart.MODE_IRONMAN) piece = extra.ironman() ? IRONMAN : null;
                        else piece = switch (extra.faction()) {
                            case BARBARIAN -> BARBARIAN;
                            case MAGE -> MAGE;
                            case NONE -> null;
                        };
                    }
                }
            }
            if (piece == null || piece.isEmpty()) continue;
            if (!out.isEmpty()) out = out.append(SPACE);
            out = out.append(piece);
        }
        return out;
    }

    /** The level as {@code [290]} with grey brackets (or only the number); without the colour of the level there is none */
    private static StyledText levelPart(StyledText level, boolean hideBrackets) {
        if (level == null || level.isEmpty()) return null;
        Style base = level.styleAt(0);
        if (base.getColor() == null) return null;
        List<StyledText.Run> runs = new ArrayList<>();
        if (!hideBrackets) runs.add(new StyledText.Run("[", base.withColor(DARK_GRAY)));
        runs.add(new StyledText.Run(level.plain(), base));
        if (!hideBrackets) runs.add(new StyledText.Run("]", base.withColor(DARK_GRAY)));
        return StyledText.ofRuns(runs);
    }

    /** The name including rank: split at the first space; the rank stays as long as the rank hider is off */
    private static StyledText nameWithRank(StyledText author, TextColor levelColour, PlayerMessagesCategory cfg) {
        String text = author.plain();
        if (text.contains("ADMIN")) return author;
        if (cfg.ignoreYouTube && text.contains("YOUTUBE")) return author;
        int space = text.indexOf(' ');
        StyledText rank = space < 0 ? null : author.slice(0, space + 1);
        StyledText name = space < 0 ? author : author.slice(space + 1, text.length());
        StyledText coloured;
        if (levelColour != null && cfg.useLevelColorForName) coloured = recoloured(name, levelColour);
        else if (cfg.playerRankHider) coloured = recoloured(name, AQUA);
        else coloured = name;
        return cfg.playerRankHider || rank == null ? coloured : rank.append(coloured);
    }

    private static StyledText chatTitle(String text, TextColor colour) {
        return StyledText.ofRuns(List.of(new StyledText.Run(text, Style.EMPTY.withColor(colour))));
    }

    private static StyledText whiteColon() {
        return chatTitle(": ", WHITE);
    }

    private static StyledText recoloured(StyledText text, TextColor colour) {
        return text.restyled(style -> style.withColor(colour));
    }
}
