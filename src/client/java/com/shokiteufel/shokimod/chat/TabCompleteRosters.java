package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.TabCompleteCategory;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;

/**
 * Keeps the lists of the party, the guild and the friends up to date from the chat lines - the sources for the names behind {@code /p}, {@code /g} and {@code
 * /f} (Chat > Tab Complete) and for the line "Party (3 members)" in the "Current Chat Display" box.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code PartyApi}, {@code GuildApi}, {@code FriendApi}); the rules are in {@link PartyRoster}, {@link GuildRoster} and
 * {@link FriendRoster}. Only the hookup is here: the line comes from the chat path, the entries of the friends list are read from the clicks of the line
 * (every entry of {@code /friend list} carries the click {@code /viewprofile <ID>} and in the hover "Click here to view Name's profile"), the lists of friends
 * and guild are kept in the settings file.
 */
public final class TabCompleteRosters {

    private static boolean loaded = false;

    // What last happened with the friends list - only for display (/shoki friends), nothing here depends on it
    /** When a page of /friend list was last read (milliseconds), 0: never since startup */
    private static long pageAt = 0;
    /** How many entries with names were on this page */
    private static int pageEntries = 0;
    /** Of those, new ones */
    private static int pageNew = 0;
    /** A line with "Friends (Page ..." that did not count as the title of a list - otherwise null */
    private static String missedTitle = null;
    /** Counter during a page: entries from which a name was read */
    private static int entriesRead = 0;

    private TabCompleteRosters() {
    }

    /** Insert the saved lists of friends and guild (once; a second call does not replace them again) */
    public static void load() {
        if (loaded) return;
        loaded = true;
        TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        if (c == null) return;
        FriendRoster.INSTANCE.load(c.knownFriends, c.knownBestFriends);
        GuildRoster.INSTANCE.load(c.knownGuildMembers);
    }

    /** A chat line with its component: does it change anything in the lists? */
    public static void onChatMessage(Component message, String plain) {
        if (plain == null || plain.isEmpty()) return;
        TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        if (c == null) return;
        load();

        onPartyLine(plain);

        if (GuildRoster.INSTANCE.mightConcern(plain) && GuildRoster.INSTANCE.onLine(plain)) {
            c.knownGuildMembers = new ArrayList<>(GuildRoster.INSTANCE.members());
            ModConfig.INSTANCE.saveNow();
        }

        readFriends(message, plain, c);
    }

    /** Read a chat line only with regard to friends - without guild and party (for "Add Friend" in the menu of the party box, see {@code ChatLineReaders}) */
    public static void onFriendLine(Component message, String plain) {
        if (plain == null || plain.isEmpty()) return;
        TabCompleteCategory c = ModConfig.INSTANCE.chatTab.tabComplete;
        if (c == null) return;
        load();
        readFriends(message, plain, c);
    }

    private static void readFriends(Component message, String plain, TabCompleteCategory c) {
        if (!FriendRoster.mightConcern(plain)) return;
        boolean changed = FriendRoster.INSTANCE.onLine(plain);
        if (message != null) {
            if (FriendRoster.isFriendListBlock(plain)) changed |= readPage(message);
            else noteMissedTitle(plain);
        }
        if (changed) {
            c.knownFriends = FriendRoster.INSTANCE.friends();
            c.knownBestFriends = FriendRoster.INSTANCE.bestFriends();
            ModConfig.INSTANCE.saveNow();
        }
    }

    /** Read a chat line only with regard to the party - without guild and friends (for the party box and Only party members, see {@code ChatLineReaders}) */
    public static void onPartyLine(String plain) {
        if (plain == null || plain.isEmpty()) return;
        if (PartyRoster.mightConcern(plain)) PartyRoster.INSTANCE.onLine(plain, selfName());
    }

    /** Read a page of {@code /friend list} and remember what became of it (for {@code /shoki friends}) */
    private static boolean readPage(Component message) {
        int before = FriendRoster.INSTANCE.friends().size();
        entriesRead = 0;
        boolean changed = readFriendList(message, false);
        pageAt = System.currentTimeMillis();
        pageEntries = entriesRead;
        int known = FriendRoster.INSTANCE.friends().size();
        pageNew = Math.max(0, known - before);
        ShokiMod.LOGGER.info("[Friends] a page of the friend list was read: {} entries, {} new, {} known", pageEntries, pageNew, known);
        return changed;
    }

    /** Remember the line "Friends (Page ..." that did not count as a title, for display: This is exactly what Tab Complete failed on up to 2.9.1 */
    static void noteMissedTitle(String plain) {
        if (plain == null) return;
        for (String raw : plain.split("\n")) {
            String line = raw.trim();
            if (line.contains("Friends") && line.contains("(Page ")) {
                missedTitle = line.length() > 80 ? line.substring(0, 80) : line;
                return;
            }
        }
    }

    /** Reset everything to "nothing seen yet" (for the checks) */
    static void resetPageState() {
        pageAt = 0;
        pageEntries = 0;
        pageNew = 0;
        missedTitle = null;
        entriesRead = 0;
    }

    /** What happened with the last page of {@code /friend list}, as one line for {@code /shoki friends} */
    static String pageStatus(long now) {
        String missed = missedTitle == null ? "" : " (a title line that was not recognised: \"" + missedTitle + "\")";
        if (pageAt == 0) {
            return (missedTitle == null ? "no page of /friend list seen since the game started" : "no page was read, but one was seen whose title line was not recognised: \"" + missedTitle + "\"");
        }
        long seconds = Math.max(0, (now - pageAt) / 1000);
        String when = seconds < 120 ? seconds + " s ago" : (seconds / 60) + " min ago";
        if (pageEntries == 0) return "last page " + when + ": title recognised, but no entry could be read (no /viewprofile click with a name in its hover)" + missed;
        return "last page " + when + ": " + pageEntries + " entries read, " + pageNew + " new" + missed;
    }

    /** Is this the click on the profile that every entry of the list carries? Hypixel sends it with a slash; without it would work too */
    private static boolean isProfileCommand(String command) {
        return command != null && (command.startsWith("/viewprofile") || command.startsWith("viewprofile"));
    }

    /**
     * A best friend is shown in bold: Hypixel writes the "§l" into the text of the entry, and SkyHanni reads it that way too ({@code FriendApi.readFriendsList}: the first word of the text
     * contains "§l"). Up to 2.9.1 only the formatting of the entry counted; the function below reads both.
     */
    static boolean boldCodeInFirstWord(Component entry) {
        String text = entry.getString().trim();
        int space = text.indexOf(' ');
        return (space < 0 ? text : text.substring(0, space)).contains("§l");
    }

    /** The entries of the friends list of a page of {@code /friend list}: name from the hover, "best friend" if the entry is written in bold */
    static boolean readFriendList(Component component, boolean parentBold) {
        boolean changed = false;
        Style style = component.getStyle();
        boolean bold = parentBold || style.isBold();
        if (style.getClickEvent() instanceof ClickEvent.RunCommand run && isProfileCommand(run.command())) {
            String hover = style.getHoverEvent() instanceof HoverEvent.ShowText show ? show.value().getString() : null;
            String name = FriendRoster.nameFromHover(hover);
            if (name != null) {
                entriesRead++;
                changed |= FriendRoster.INSTANCE.addFriend(name, bold || boldCodeInFirstWord(component));
            }
        }
        for (Component sibling : component.getSiblings()) changed |= readFriendList(sibling, bold);
        return changed;
    }

    private static String selfName() {
        Minecraft client = Minecraft.getInstance();
        return client == null || client.player == null ? null : client.player.getName().getString();
    }
}
