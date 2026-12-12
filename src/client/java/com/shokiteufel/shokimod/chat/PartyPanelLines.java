package com.shokiteufel.shokimod.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The lines of the party box (Guild / Party > Party > Show party panel): who is in the party, the leader first. Pure: no Minecraft types.
 *
 * <p>The user's wish (6 December): "a party display"; plus the right-click menu ({@link PartyActions}). The list comes from {@link PartyRoster}
 * (the mod only knows what it has seen in chat; it does not list yourself, which is why your own name is added here). Order: the leader, then yourself, then the others in the
 * order in which they were seen. If nobody else is in the party, there are no lines - alone you are in no party.
 */
public final class PartyPanelLines {

    /** A slot in the box; {@code offline}: the member's connection is gone, they have a few minutes to come back (Skysoft shows that too) */
    public record Entry(String name, boolean leader, boolean self, boolean offline) {
        public Entry(String name, boolean leader, boolean self) {
            this(name, leader, self, false);
        }
    }

    private PartyPanelLines() {
    }

    /**
     * The slots in the box.
     *
     * @param others the other members (without yourself)
     * @param leader the leader, as far as known (can be yourself), otherwise null
     * @param self   your own name, as far as known, otherwise null
     */
    public static List<Entry> entries(List<String> others, String leader, String self) {
        return entries(others, leader, self, Set.of());
    }

    /** Like {@link #entries(List, String, String)}; {@code offline}: lower-cased names of the members whose connection is gone (you yourself never count as absent) */
    public static List<Entry> entries(List<String> others, String leader, String self, Set<String> offline) {
        List<Entry> out = new ArrayList<>();
        if (others == null || others.isEmpty()) return out;
        boolean haveSelf = self != null && !self.isBlank();
        // First all names in order: yourself, then the others (without duplicates, without your own again)
        List<String> names = new ArrayList<>();
        if (haveSelf) names.add(self);
        for (String other : others) {
            if (other == null || other.isBlank()) continue;
            if (indexOf(names, other) >= 0) continue;
            names.add(other);
        }
        int leaderAt = leader == null ? -1 : indexOf(names, leader);
        if (leaderAt >= 0) out.add(entry(names.get(leaderAt), true, haveSelf, self, offline));
        for (int i = 0; i < names.size(); i++) {
            if (i == leaderAt) continue;
            out.add(entry(names.get(i), false, haveSelf, self, offline));
        }
        return out;
    }

    private static Entry entry(String name, boolean leader, boolean haveSelf, String self, Set<String> offline) {
        boolean isSelf = haveSelf && name.equalsIgnoreCase(self);
        return new Entry(name, leader, isSelf, !isSelf && offline != null && offline.contains(name.toLowerCase(Locale.ROOT)));
    }

    private static int indexOf(List<String> names, String name) {
        for (int i = 0; i < names.size(); i++) {
            if (names.get(i).equalsIgnoreCase(name)) return i;
        }
        return -1;
    }

    /** The heading: "Party (3)" */
    public static String title(int count) {
        return "Party (" + count + ")";
    }

    /**
     * The text of a line with colour codes - only the name, nothing after it (the user's wish, 7 December: "all members the same colour, only the leader orange and offline red, and no more of the stuff after
     * the name"). All in white, the leader in orange (gold), whoever is absent in red. If the leader is absent, red applies: that is the message you need to see. You yourself have no colour of your own.
     */
    public static String text(Entry entry) {
        String colour = entry.offline() ? "§c" : entry.leader() ? "§6" : "§f";
        return colour + entry.name();
    }

    /** Which player is in this line of the box? Line 0 is the heading; null where there is none */
    public static String nameAtRow(List<Entry> entries, int row) {
        if (entries == null || row < 1 || row > entries.size()) return null;
        return entries.get(row - 1).name();
    }

    /** Are you the leader yourself? Only if the slot that counts as leader is your own - if the mod does not know the leader, the answer is no (then no "Transfer") */
    public static boolean youLead(List<Entry> entries) {
        if (entries == null) return false;
        for (Entry entry : entries) {
            if (entry.leader() && entry.self()) return true;
        }
        return false;
    }

    /** The example in the HUD editor: a leader, yourself and one whose connection is gone - all three colours */
    public static List<Entry> sample() {
        return entries(List.of("Friend_One", "Friend_Two"), "Friend_One", "You", Set.of("friend_two"));
    }
}
