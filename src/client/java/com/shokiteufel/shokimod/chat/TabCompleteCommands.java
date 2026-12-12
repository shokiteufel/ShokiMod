package com.shokiteufel.shokimod.chat;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.WarpCommands;
import com.shokiteufel.shokimod.util.CraftProfitData;
import com.shokiteufel.shokimod.util.ItemNames;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Chat > Tab Complete: suggests names while typing a command ("/call eli" gives "elizabeth").
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code TabComplete} and the classes around it; the rules are in {@link TabCompleteRules}). The way into the game is also
 * SkyHanni's: A mixin ({@code CommandDispatcherMixin}) asks {@link #complete(String, int)} before every Brigadier suggestion list; if the mod has something
 * for it, its list replaces the server's, otherwise everything stays as it is. The mixin is in its own, non-mandatory configuration: If Brigadier does not fit in
 * some version, only this feature is missing.
 *
 * <p><b>Why no longer via client commands (up to 2.6.5):</b> Until then the mod registered its own Fabric client command per command, whose suggestions the chat input
 * was supposed to show. But Fabric mixes these commands into the list the server sends - and if the server already has an entry for {@code call}, {@code gfs} or {@code warp},
 * the mod's is left out: reproduced in the development client with a command list in which {@code call} already has a rest argument,
 * six inputs ({@code /call el}, {@code /warp ho}, {@code /gfs ench} ...) produced zero suggestions. That is why almost nothing worked. Whoever then sends the command now goes
 * to the server completely normally, with all events of other mods ({@code /warp is} is rewritten by {@code WarpCommands} as usual).
 *
 * <p><b>If none of this is on, nothing changes:</b> If no switch for the command is on (or you are not in SkyBlock, or the 26.3 switch is off), {@link
 * #complete(String, int)} returns nothing, and the server's list appears unchanged.
 */
public final class TabCompleteCommands {

    private static final TabCompleteRules.Sources SOURCES = new LiveSources();
    private static boolean warned = false;
    /** The last input after a command and what the mod did with it - only for display (/shoki friends) */
    private static volatile String lastInput = null;
    private static volatile String lastOutcome = null;

    private TabCompleteCommands() {
    }

    /** At startup: load the remembered lists (friends, guild). The way via the mixin needs nothing more */
    public static void register() {
        TabCompleteRosters.load();
        // When sending /gfs, underscores in sack names become spaces (as in SkyHanni)
        GfsUnderscores.register();
    }

    /** All switches off: this is how the feature looks as long as the 26.3 switch is off */
    private static final TabCompleteRules.Switches NONE = new TabCompleteRules.Switches(false, false, false, false, false, false, false, false, false, false, false, false, false);

    /** The switches as they are now - with the 26.3 switch off, all off (the settings themselves stay as they are) */
    static TabCompleteRules.Switches switches() {
        if (!FeatureGate.update263()) return NONE;
        ModConfig.TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        return new TabCompleteRules.Switches(c.warps, c.islandPlayers, c.friends, c.onlyBestFriends, c.party, c.guild, c.gfsSack, c.viewRecipe, c.showItem,
                c.call, c.stashCommand, c.vipVisits, c.searchItems);
    }

    /** Does the mod offer suggestions for this command? Only in SkyBlock and only if a switch for it is on */
    static boolean active(String name) {
        return GameState.Server.isSkyblock() && TabCompleteRules.handles(name, switches());
    }

    /**
     * The mod's suggestions for what is in the chat input - or null if it has nothing and the server's list should apply.
     *
     * @param fullInput the whole input, with the slash ("/call el"); this is how it is in Brigadier's parse
     * @param cursor    where the cursor is; only what is before it counts
     */
    public static Suggestions complete(String fullInput, int cursor) {
        try {
            if (!GameState.Server.isSkyblock()) {
                note(fullInput, "not in SkyBlock - the server's list shows");
                return null;
            }
            Suggestions own = complete(fullInput, cursor, switches(), SOURCES);
            note(fullInput, own == null ? "nothing from the mod (no switch for this command, or no name starts with what you typed) - the server's list shows"
                    : own.getList().size() + " suggestions from the mod");
            return own;
        } catch (RuntimeException e) {
            // An error here must never disturb the chat input: the server's list then applies as usual
            if (!warned) {
                warned = true;
                ShokiMod.LOGGER.warn("[Chat] Tab Complete could not build suggestions for \"{}\"", fullInput, e);
            }
            return null;
        }
    }

    /**
     * Misc > Shorten /warp: The short forms also appear in the suggestions for the command word itself ("/res" gives "rest" and "restless"), in addition to the server's
     * (user request, 8 December). Depends on "Shorten /warp", not on Chat > Tab Complete: Wherever the short form applies, it is also suggested.
     */
    public static CompletableFuture<Suggestions> withShortWarps(String fullInput, int cursor, CompletableFuture<Suggestions> server) {
        try {
            if (server == null || !FeatureGate.warpCommands() || !ModConfig.INSTANCE.misc.shortenWarp || !GameState.Server.isSkyblock()) return server;
            return server.thenApply(list -> addShortWarps(fullInput, cursor, list, WarpCommands.shortNames()));
        } catch (RuntimeException e) {
            if (!warned) {
                warned = true;
                ShokiMod.LOGGER.warn("[Chat] Tab Complete could not add the short warps for \"{}\"", fullInput, e);
            }
            return server;
        }
    }

    /**
     * Pure: The server's list together with the short forms that start with what was typed. Unchanged as long as there is nothing after the slash, after the first space
     * and if none matches.
     */
    static Suggestions addShortWarps(String fullInput, int cursor, Suggestions server, List<String> names) {
        if (fullInput == null || cursor <= 1) return server;
        String before = fullInput.substring(0, Math.min(cursor, fullInput.length()));
        if (before.length() < 2 || !before.startsWith("/") || before.indexOf(' ') >= 0) return server;
        String typed = before.substring(1).toLowerCase(Locale.ROOT);
        SuggestionsBuilder builder = new SuggestionsBuilder(before, 1);
        for (String name : names) {
            if (name.startsWith(typed)) builder.suggest(name);
        }
        Suggestions own = builder.build();
        if (own.isEmpty()) return server;
        return server == null || server.isEmpty() ? own : Suggestions.merge(before, List.of(server, own));
    }

    /** Remembers the last input after a command ("/p beam") together with the result; inputs without a command and without a space do not count */
    private static void note(String input, String outcome) {
        if (input != null && input.startsWith("/") && input.indexOf(' ') > 0) {
            lastInput = input;
            lastOutcome = outcome;
        }
    }

    private static String onOff(boolean value) {
        return value ? "on" : "off";
    }

    /** What the mod knows about Tab Complete and the friends, as lines for {@code /shoki friends} - for the case "Tab Complete does not work" */
    public static List<String> status(long now, boolean skyblock) {
        List<String> out = new ArrayList<>();
        ModConfig.TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        out.add("26.3 switch " + onOff(FeatureGate.update263()) + ", in SkyBlock: " + (skyblock ? "yes" : "no") + ", any Tab Complete switch on: " + (c.any() ? "yes" : "no")
                + " (without the 26.3 switch, outside SkyBlock or with every switch off the mod suggests nothing)");
        out.add("Friends " + onOff(c.friends) + ", Only Best Friends " + onOff(c.onlyBestFriends) + ", Party " + onOff(c.party) + ", Guild " + onOff(c.guild)
                + ", Island Players " + onOff(c.islandPlayers));
        List<String> friends = FriendRoster.INSTANCE.friends();
        StringBuilder sample = new StringBuilder();
        for (int i = 0; i < Math.min(5, friends.size()); i++) sample.append(i == 0 ? ": " : ", ").append(friends.get(i));
        out.add("known friends: " + friends.size() + " (best friends: " + FriendRoster.INSTANCE.bestFriends().size() + ")" + sample + (friends.size() > 5 ? ", ..." : ""));
        out.add(TabCompleteRosters.pageStatus(now));
        String input = lastInput;
        out.add(input == null ? "no command typed with a space since the game started"
                : "last input \"" + input + "\": " + lastOutcome);
        return out;
    }

    /** Like {@link #complete(String, int)}, with switches and sources from outside (for the checks) */
    static Suggestions complete(String fullInput, int cursor, TabCompleteRules.Switches s, TabCompleteRules.Sources src) {
        if (fullInput == null || cursor <= 0) return null;
        String before = fullInput.substring(0, Math.min(cursor, fullInput.length()));
        // Only commands ("/..."), and only after the first space: the command word itself is left to the game
        if (!before.startsWith("/")) return null;
        int space = before.indexOf(' ');
        if (space < 0) return null;

        TabCompleteRules.Result result = TabCompleteRules.suggest(before.substring(1, space), before.substring(space + 1), s, src);
        if (result == null || result.candidates().isEmpty()) return null;

        // The suggestion replaces only the last word, not the whole input after the command
        SuggestionsBuilder builder = new SuggestionsBuilder(before, space + 1 + result.wordStart());
        for (String candidate : result.candidates()) builder.suggest(candidate);
        Suggestions suggestions = builder.build();
        return suggestions.isEmpty() ? null : suggestions;
    }

    /** The names from the running game */
    private static final class LiveSources implements TabCompleteRules.Sources {

        @Override
        public List<String> islandPlayers() {
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.level == null) return List.of();
            List<String> out = new ArrayList<>();
            for (AbstractClientPlayer player : client.level.players()) {
                if (player == client.player) continue;
                // Hypixel's NPCs are players with a version 2 UUID and a name that no player can have
                UUID id = player.getUUID();
                if (id.version() != 4) continue;
                String name = player.getName().getString();
                if (PlayerNames.isName(name)) out.add(name);
            }
            return out;
        }

        @Override
        public String self() {
            Minecraft client = Minecraft.getInstance();
            return client == null || client.player == null ? null : client.player.getName().getString();
        }

        @Override
        public List<String> partyMembers() {
            return PartyRoster.INSTANCE.members();
        }

        @Override
        public List<String> guildMembers() {
            return GuildRoster.INSTANCE.members();
        }

        @Override
        public List<String> friends() {
            return FriendRoster.INSTANCE.friends();
        }

        @Override
        public List<String> bestFriends() {
            return FriendRoster.INSTANCE.bestFriends();
        }

        @Override
        public List<String> warps() {
            return WarpCommands.warps();
        }

        @Override
        public List<String> abiphoneContacts() {
            return AbiphoneContacts.NAMES;
        }

        @Override
        public List<String> craftableIds() {
            List<String> recipes = CraftProfitData.craftableIds();
            // As long as the recipes are not loaded, all items are better than nothing
            return recipes.isEmpty() ? itemIds() : recipes;
        }

        @Override
        public List<String> itemIds() {
            return new ArrayList<>(ItemNames.allIds());
        }

        @Override
        public List<String> sackNames() {
            return SackItems.suggestionNames();
        }

        @Override
        public List<String> vipVisits() {
            return VipVisits.names();
        }

        @Override
        public List<String> auctionNames() {
            return SearchNames.auction();
        }

        @Override
        public List<String> bazaarNames() {
            return SearchNames.bazaar();
        }
    }
}
