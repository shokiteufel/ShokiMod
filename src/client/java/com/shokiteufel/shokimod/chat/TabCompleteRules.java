package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.CommandSuggestionTree.Entry;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.shokiteufel.shokimod.chat.CommandSuggestionTree.conditional;
import static com.shokiteufel.shokimod.chat.CommandSuggestionTree.lazy;
import static com.shokiteufel.shokimod.chat.CommandSuggestionTree.literal;
import static com.shokiteufel.shokimod.chat.CommandSuggestionTree.parent;

/**
 * What is suggested while typing a command: the warps behind {@code /warp}, the contacts behind {@code /call}, players behind {@code /p}, {@code /f},
 * {@code /g}, {@code /msg} ... Pure: no Minecraft types; {@link Sources} says where the names come from, {@link Switches} which switches are on.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code TabCompleteConfig}, {@code TabComplete}, {@code PlayerTabComplete}, {@code WarpTabComplete}, {@code
 * GetFromSacksTabComplete}, {@code ShowItemTabComplete}, {@code ViewRecipeCommand}, {@code AbiphoneFeatures}, {@code StashCompact}, {@code PartyCommands}). The rules
 * come from there: which commands get something, which subcommands there are for {@code /p}, {@code /f} and {@code /g}, where player names go and which
 * sources they come from (island, friends, best friends, party, guild; each behind its switch), that {@code /show} names the slots ("item", "helmet" ...) and
 * {@code /viewstash} "item" and "material", that {@code /gfs} names contain rather than start with, and that {@code /viewrecipe} only names items with a recipe. The
 * implementation is original work: Java.
 *
 * <p>Differences from SkyHanni: The player commands get their words ({@code accept}, {@code kick}, {@code list} ...) only as long as at least one of the four
 * player sources (Island Players, Friends, Party, Guild) is on - in SkyHanni they always have some. {@code /gfs} suggests (since 2.6.7 as in SkyHanni) the
 * names of the items that fit into a sack ({@link SackItems}), with underscores, at every word position. {@code /ahs} and {@code /bz} (since 2.8.0, user
 * report: "with /ahs glo only friends are suggested and no items") suggest the names of the items ({@link SearchNames}): behind {@code /ahs} all of Hypixel's
 * item list, behind {@code /bz} the Bazaar products; as with {@code /call}, the whole text after the command counts, because the names have spaces. This is not a rule from
 * SkyHanni but original work. Whoever is in an excluded source (the party for {@code /p invite}) is missing from the list even if they are in another
 * one. "Carry Customers" and "VIP Visits" are not built: Both need data that this mod does not have (the customers of SkyHanni's
 * Carry Tracker, SkyHanni's list of players with cake souls).
 */
public final class TabCompleteRules {

    /** The switches of the tab, as they are now */
    public record Switches(boolean warps, boolean islandPlayers, boolean friends, boolean onlyBestFriends, boolean party, boolean guild,
                           boolean gfsSack, boolean viewRecipe, boolean showItem, boolean call, boolean stashCommand, boolean vipVisits, boolean searchItems) {

        /** Is one of the four sources for player names on? */
        public boolean anyPlayerSource() {
            return islandPlayers || friends || party || guild;
        }

        /** Is any switch on? */
        public boolean any() {
            return warps || anyPlayerSource() || gfsSack || viewRecipe || showItem || call || stashCommand || vipVisits || searchItems;
        }
    }

    /** Where the names come from. Each question is only asked when the suggestion needs it */
    public interface Sources {
        /** The other players in the world (close enough for the game to know them) */
        List<String> islandPlayers();

        /** Your own name */
        String self();

        /** The other members of the party (without yourself) */
        List<String> partyMembers();

        List<String> guildMembers();

        List<String> friends();

        List<String> bestFriends();

        /** The names of the warps ({@code /warp ...}) */
        List<String> warps();

        /** The call names of the Abiphone contacts */
        List<String> abiphoneContacts();

        /** The IDs of the items that have a recipe ({@code /viewrecipe ...}) */
        List<String> craftableIds();

        /** The IDs of all items (the substitute as long as the recipes behind {@code /viewrecipe} are not loaded) */
        List<String> itemIds();

        /** The names of the items that fit into a sack, with underscores ("ENCHANTED_COAL") - the suggestions behind {@code /gfs} */
        List<String> sackNames();

        /** The players with cake souls whose island you visit ({@code /visit ...}) */
        List<String> vipVisits();

        /** The names of all items, the way Hypixel's list writes them, with spaces ("Glowstone Dust") - the suggestions behind {@code /ahs} */
        List<String> auctionNames();

        /** The names of the Bazaar products under which {@code /bz} finds them (books with a Roman numeral: "Sunset V") - the suggestions behind {@code /bz} */
        List<String> bazaarNames();
    }

    /**
     * What is suggested for the last word.
     *
     * @param wordStart  where the last word starts in the typed text (the suggestion replaces from there up to the cursor)
     * @param candidates the suggestions
     */
    public record Result(int wordStart, List<String> candidates) {
    }

    /** The commands behind which player names and subcommands go */
    private static final List<String> PLAYER_COMMANDS = List.of(
            "p", "party", "f", "friend", "g", "guild", "w", "msg", "tell", "boop", "boo", "visit", "invite", "ah", "pv", "trade");

    /** The commands that get one word */
    private static final List<String> SINGLE_COMMANDS = List.of("call", "warp", "viewstash", "gfs", "getfromsacks", "viewrecipe", "show", "showitem", "showoff", "ahs", "bz");

    /** All commands that this feature knows - they are registered when the game starts */
    public static final List<String> COMMANDS;

    static {
        List<String> all = new ArrayList<>(SINGLE_COMMANDS);
        all.addAll(PLAYER_COMMANDS);
        COMMANDS = List.copyOf(all);
    }

    /** The slots that {@code /show} knows */
    static final List<String> SHOW_SLOTS = List.of("item", "helmet", "chestplate", "leggings", "boots", "necklace", "cloak", "belt", "bracelet", "gloves", "pet");

    /** At most this many suggestions. The sack list has around 700 names and should appear completely; anything beyond that (recipes behind {@code /viewrecipe}) is cut off */
    static final int MAX_SUGGESTIONS = 1000;

    private TabCompleteRules() {
    }

    /** Is there a switch for this command that is currently on? Otherwise the command goes to the server unchanged */
    public static boolean handles(String command, Switches s) {
        if (command == null || s == null) return false;
        return switch (command.toLowerCase(Locale.ROOT)) {
            case "call" -> s.call();
            case "warp" -> s.warps();
            case "viewstash" -> s.stashCommand();
            case "gfs", "getfromsacks" -> s.gfsSack();
            case "viewrecipe" -> s.viewRecipe();
            // The search in the Auction House and the Bazaar: without a switch the server only names players behind them
            case "ahs", "bz" -> s.searchItems();
            case "show", "showitem", "showoff" -> s.showItem();
            case "p", "party", "f", "friend", "g", "guild", "w", "msg", "tell", "boop", "boo", "invite", "ah", "pv", "trade" -> s.anyPlayerSource();
            // /visit has two sources: the players and the VIP names
            case "visit" -> s.anyPlayerSource() || s.vipVisits();
            default -> false;
        };
    }

    /**
     * The suggestions for a command.
     *
     * @param command the command without the slash and without anything after it ("call", "p")
     * @param typed   what is after the command, up to the cursor ("el", "kick Pl", "" after the space)
     * @return null if this command gets nothing (no switch on); otherwise the suggestions for the last word, even if there are none
     */
    public static Result suggest(String command, String typed, Switches s, Sources src) {
        if (typed == null || !handles(command, s)) return null;
        String cmd = command.toLowerCase(Locale.ROOT);
        int start = typed.lastIndexOf(' ') + 1;
        String last = typed.substring(start);
        boolean firstWord = start == 0;

        List<String> out;
        if (PLAYER_COMMANDS.contains(cmd)) {
            out = CommandSuggestionTree.suggest(playerTree(s, src), cmd + " " + typed);
        } else if (cmd.equals("gfs") || cmd.equals("getfromsacks")) {
            // As in SkyHanni, at every word position: whoever types the name with spaces also gets suggestions for the second word
            out = containing(src.sackNames(), last);
        } else if (cmd.equals("ahs") || cmd.equals("bz")) {
            // The whole text after the command, not just the last word: The names have spaces ("Glowstone Dust"), and "/ahs glowstone d" should find them. First those that start with
            // the text, then those that contain it - "glo" names "Glowstone Dust" before "Aspect of the Glowing ..."; the suggestion replaces the whole text after the command
            return new Result(0, limit(containing(cmd.equals("ahs") ? src.auctionNames() : src.bazaarNames(), typed)));
        } else if (cmd.equals("call")) {
            // The whole text after the command, not just the last word: There are names with spaces ("clerk seraphine"), and "/call clerk s" should find them.
            // With one word it is the same as before. SkyHanni only compares the last word and so never found "clerk seraphine"
            return new Result(0, limit(startingWith(src.abiphoneContacts(), typed)));
        } else if (!firstWord) {
            out = List.of();
        } else {
            out = switch (cmd) {
                case "warp" -> startingWith(src.warps(), last);
                case "viewstash" -> startingWith(List.of("item", "material"), last);
                case "show", "showitem", "showoff" -> startingWith(SHOW_SLOTS, last);
                case "viewrecipe" -> startingWith(src.craftableIds(), last);
                default -> List.of();
            };
        }
        return new Result(start, limit(out));
    }

    // ---- the player commands ----

    /** The four sources of player names from which {@link #players} selects */
    private enum PlayerSource {
        FRIENDS, ISLAND, PARTY, GUILD
    }

    /**
     * The names from the sources that their switch allows - without the excluded ones. Best friends instead of all if "Only Best Friends" is on.
     *
     * <p>Whoever is in an excluded source is missing even if they are in an allowed one: Whoever is already in the party is not suggested for {@code /p invite}
     * just because they are also on the island. (SkyHanni only leaves out the source, not the names.)
     */
    private static List<String> players(Switches s, Sources src, Set<PlayerSource> excluded) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (s.friends() && !excluded.contains(PlayerSource.FRIENDS)) out.addAll(s.onlyBestFriends() ? src.bestFriends() : src.friends());
        if (s.islandPlayers() && !excluded.contains(PlayerSource.ISLAND)) out.addAll(src.islandPlayers());
        if (s.party() && !excluded.contains(PlayerSource.PARTY)) out.addAll(src.partyMembers());
        if (s.guild() && !excluded.contains(PlayerSource.GUILD)) out.addAll(src.guildMembers());
        if (excluded.contains(PlayerSource.FRIENDS)) removeIgnoringCase(out, src.friends());
        if (excluded.contains(PlayerSource.ISLAND)) removeIgnoringCase(out, src.islandPlayers());
        if (excluded.contains(PlayerSource.PARTY)) removeIgnoringCase(out, src.partyMembers());
        if (excluded.contains(PlayerSource.GUILD)) removeIgnoringCase(out, src.guildMembers());
        return new ArrayList<>(out);
    }

    private static void removeIgnoringCase(Set<String> names, List<String> remove) {
        if (remove.isEmpty() || names.isEmpty()) return;
        Set<String> lower = new LinkedHashSet<>();
        for (String name : remove) {
            if (name != null) lower.add(name.toLowerCase(Locale.ROOT));
        }
        names.removeIf(name -> lower.contains(name.toLowerCase(Locale.ROOT)));
    }

    private static List<Entry> playerTree(Switches s, Sources src) {
        Set<PlayerSource> none = EnumSet.noneOf(PlayerSource.class);
        Set<PlayerSource> noFriends = EnumSet.of(PlayerSource.FRIENDS);
        Set<PlayerSource> noGuild = EnumSet.of(PlayerSource.GUILD);
        Set<PlayerSource> noParty = EnumSet.of(PlayerSource.PARTY);

        Entry friend = parent(List.of("f", "friend"),
                parent(List.of("accept", "add", "deny"), lazy(() -> players(s, src, noFriends))),
                parent(List.of("best"), lazy(src::friends)),
                parent(List.of("remove", "nickname"), lazy(src::friends)),
                parent(List.of("list"), literal("best")),
                literal("help", "notifications", "removeall", "requests"));

        Entry guild = parent(List.of("g", "guild"),
                parent(List.of("invite"), lazy(() -> players(s, src, noGuild))),
                parent(List.of("kick", "transfer", "setrank", "promote", "demote"), lazy(src::guildMembers)),
                parent(List.of("mute", "unmute"), lazy(src::guildMembers), literal("everyone")),
                parent(List.of("member"), lazy(src::guildMembers)),
                literal("top", "toggle", "tagcolor", "tag", "slow", "settings", "rename", "quest", "permissions", "party", "onlinemode", "online",
                        "officerchat", "notifications", "mypermissions", "motd", "menu", "members", "log", "leave", "info", "history", "help", "discord",
                        "disband", "create", "chat", "accept"));

        // The commands against the party only apply as long as the mod knows someone in the party; "/p Name" invites anyone who is not already in it
        Entry party = parent(List.of("p", "party"),
                parent(List.of("accept", "invite"), lazy(() -> players(s, src, noParty))),
                conditional(() -> !src.partyMembers().isEmpty(),
                        parent(List.of("kick", "demote", "promote", "transfer"), lazy(src::partyMembers)),
                        literal("chat", "disband", "kickoffline", "leave", "list", "mute", "poll", "private", "settings", "warp")),
                lazy(() -> players(s, src, noParty)));

        Entry whisper = parent(List.of("w", "msg", "tell", "boop", "boo"), lazy(() -> players(s, src, none)));
        // As in SkyHanni: the players, and - with "VIP Visits" on - also the names with cake souls
        Entry visit = parent(List.of("visit"), lazy(() -> players(s, src, none)), conditional(s::vipVisits, lazy(src::vipVisits)));
        Entry invite = parent(List.of("invite"), lazy(() -> players(s, src, none)));
        Entry auction = parent(List.of("ah"), lazy(() -> players(s, src, none)));
        Entry profile = parent(List.of("pv"), lazy(() -> players(s, src, none)), lazy(() -> src.self() == null ? List.of() : List.of(src.self())));
        // /trade names the players of the island even if their switch is off: whoever wants to trade is standing next to the other
        Entry trade = parent(List.of("trade"), lazy(src::islandPlayers));

        return List.of(friend, guild, party, whisper, visit, invite, auction, profile, trade);
    }

    // ---- Selection ----

    private static List<String> startingWith(List<String> names, String prefix) {
        String wanted = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String name : names) {
            if (name != null && name.toLowerCase(Locale.ROOT).startsWith(wanted) && !out.contains(name)) out.add(name);
        }
        return out;
    }

    /** First those that start with the text, then those that only contain it - the way the list in the game sorts them */
    private static List<String> containing(List<String> names, String text) {
        String wanted = text.toLowerCase(Locale.ROOT);
        List<String> starts = new ArrayList<>();
        List<String> inside = new ArrayList<>();
        for (String name : names) {
            if (name == null) continue;
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.startsWith(wanted)) starts.add(name);
            else if (lower.contains(wanted)) inside.add(name);
        }
        starts.addAll(inside);
        return starts;
    }

    private static List<String> limit(List<String> names) {
        return names.size() > MAX_SUGGESTIONS ? new ArrayList<>(names.subList(0, MAX_SUGGESTIONS)) : names;
    }
}
