package com.shokiteufel.shokimod.chat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Who is on the friends list and which of them is a best friend - read from {@code /friend list} and the messages when adding and removing.
 * Pure: no Minecraft types; the lines of the list itself (click on {@code /viewprofile}, hover "Click here to view Name's profile") are read by {@code
 * TabCompleteRosters}.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code FriendApi}). The messages "You are now friends with ...", "You removed ... from your friends
 * list!", "... is now a best friend!" and "... is no longer a best friend!" come from there, as does the way of reading the names of the list from the hover text of the entries. The
 * implementation is our own work: Java, in plain text; the list is in the settings file, not in one of its own.
 */
public final class FriendRoster {

    private static final Pattern ADDED = Pattern.compile("^You are now friends with (?<name>[^:]+)$");
    private static final Pattern REMOVED = Pattern.compile("^You removed (?<name>[^:]+?) from your friends list!$");
    private static final Pattern BEST_ADDED = Pattern.compile("^(?<name>[^:]+?) is now a best friend!$");
    private static final Pattern BEST_REMOVED = Pattern.compile("^(?<name>[^:]+?) is no longer a best friend!$");
    private static final Pattern HOVER_NAME = Pattern.compile("Click here to view (?<name>.+?)'s profile");
    /** A colour or formatting code of Minecraft ("§e", "§b") */
    private static final Pattern COLOUR_CODE = Pattern.compile("§.");
    /**
     * The title line of a page of {@code /friend list}. On Hypixel it does not just say "Friends (Page 1 of 4)" but, with the arrows for paging:
     * "Friends (Page 1 of 4) >>" on the first, "<< Friends (Page 2 of 4) >>" in the middle, "<< Friends (Page 4 of 4)" on the last page; with
     * {@code /friend list best} "Best" comes before it. Up to 2.9.1 the pattern required the line without arrows - a real page never passed the check, and the list
     * stayed empty (the user's report of 1 December: "Tab complete for friends doesn't work", picture with "Friends (Page 1 of 4) >>"). Characters that are not letters and not digits
     * may stand before and after it (arrows "<<" ">>" or the characters "«" "»"); a letter or a digit before it may not - otherwise the line of a
     * player ("[MVP+] Foo: Friends (Page 1 of 4)") would be a list.
     */
    private static final Pattern LIST_HEADER = Pattern.compile("^[^\\p{L}\\p{N}]*(?:Best )?Friends(?: \\(.*\\))?[^\\p{L}\\p{N}]*$");

    /** The mod's current list */
    public static final FriendRoster INSTANCE = new FriendRoster();

    private final LinkedHashSet<String> friends = new LinkedHashSet<>();
    private final LinkedHashSet<String> best = new LinkedHashSet<>();

    public FriendRoster() {
    }

    /** All friends (including the best ones) */
    public List<String> friends() {
        return new ArrayList<>(friends);
    }

    public List<String> bestFriends() {
        return new ArrayList<>(best);
    }

    /** Is this player on the friends list, as far as the mod knows it (case does not count)? A mod that knows no friend always says no */
    public boolean isFriend(String name) {
        if (name == null || friends.isEmpty()) return false;
        for (String friend : friends) {
            if (friend.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    /** Insert the saved lists; whatever is not a player name is dropped */
    public void load(Collection<String> allFriends, Collection<String> bestFriends) {
        friends.clear();
        best.clear();
        if (allFriends != null) {
            for (String name : allFriends) if (PlayerNames.isName(name)) friends.add(name);
        }
        if (bestFriends != null) {
            for (String name : bestFriends) {
                if (!PlayerNames.isName(name)) continue;
                friends.add(name);
                best.add(name);
            }
        }
    }

    /** Is there something in the line that concerns the friends? A cheap look */
    public static boolean mightConcern(String plain) {
        return plain != null && (plain.contains("friend") || plain.contains("Friends"));
    }

    /**
     * Is this a page of {@code /friend list}? It has a line that consists only of "Friends" and the page in brackets ("Friends (Page 1 of 4)"), plus the arrows
     * for paging ("Friends (Page 1 of 4) >>", see {@link #LIST_HEADER}). A player's chat starts with rank and name and never passes this check - otherwise the click on the writer's profile would hang on the line there and
     * make them a friend.
     */
    public static boolean isFriendListBlock(String plain) {
        if (plain == null) return false;
        for (String raw : plain.split("\n")) {
            if (LIST_HEADER.matcher(raw.trim()).matches()) return true;
        }
        return false;
    }

    /**
     * An entry of the list (or a message): name and whether they are a best friend.
     *
     * @return whether something has changed
     */
    public boolean addFriend(String name, boolean bestFriend) {
        if (!PlayerNames.isName(name)) return false;
        boolean changed = friends.add(name);
        if (bestFriend) changed |= best.add(name);
        else changed |= best.remove(name);
        return changed;
    }

    /**
     * The name from the hover text of an entry ("Click here to view [MVP+] Throwpo's profile"), otherwise null.
     *
     * <p>The text carries colour codes as Hypixel sends it: "§eClick here to view §bThrowpo§e's profile" (SkyHanni reads it with the pattern "§.", {@code FriendApi.rawNamePattern}).
     * They are removed before reading - otherwise the name would be "§bThrowpo§e" and, after removing the special characters, "bThrowpoe". Up to 2.9.1 exactly that happened, and
     * Tab Complete found no friend.
     */
    public static String nameFromHover(String hoverText) {
        if (hoverText == null) return null;
        Matcher m = HOVER_NAME.matcher(COLOUR_CODE.matcher(hoverText).replaceAll(""));
        if (!m.find()) return null;
        String name = PlayerNames.clean(m.group("name"));
        return PlayerNames.isName(name) ? name : null;
    }

    /**
     * Read a chat line (plain text). If the text contains several lines, each one is read individually.
     *
     * @return whether the list has changed as a result (then it has to be saved)
     */
    public boolean onLine(String plain) {
        if (plain == null) return false;
        boolean changed = false;
        for (String raw : plain.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher m;
            if ((m = ADDED.matcher(line)).matches()) {
                changed |= addFriend(PlayerNames.clean(m.group("name")), false);
            } else if ((m = REMOVED.matcher(line)).matches()) {
                String name = PlayerNames.clean(m.group("name"));
                changed |= friends.remove(name);
                changed |= best.remove(name);
            } else if ((m = BEST_ADDED.matcher(line)).matches()) {
                String name = PlayerNames.clean(m.group("name"));
                if (PlayerNames.isName(name)) {
                    changed |= friends.add(name);
                    changed |= best.add(name);
                }
            } else if ((m = BEST_REMOVED.matcher(line)).matches()) {
                changed |= best.remove(PlayerNames.clean(m.group("name")));
            }
        }
        return changed;
    }
}
