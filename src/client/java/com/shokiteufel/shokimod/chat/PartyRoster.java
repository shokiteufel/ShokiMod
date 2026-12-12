package com.shokiteufel.shokimod.chat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Who is in the party, as far as the mod knows it from chat - for the suggestions of {@code /p kick ...} and the line "Party (3 members)" in the box
 * "Current Chat Display". Pure: no Minecraft types.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code PartyApi}). From there come the lines by which Hypixel reports joining, leaving, kicking, transfer and end of the
 * party, and the list of {@code /party list} ("Party Members (2)" and "Party Leader: ...", "Party Moderators: ...", "Party Members: ..." with "●" after
 * each name); the example lines of the tests are SkyHanni's {@code REGEX-TEST} lines without colour codes. The implementation is our own work: Java, in plain text; a
 * name must not contain a colon here, so that a line which a player writes and which looks like a message changes nothing.
 *
 * <p>The mod only knows what it has seen: whoever was in a party before the mod started is missing until {@code /party list} has run. The list does not contain
 * yourself.
 */
public final class PartyRoster {

    private static final Pattern YOU_JOINED = Pattern.compile("^You have joined (?<name>[^:]+?)'s? party!$");
    private static final Pattern OTHER_JOINED = Pattern.compile("^(?<name>[^:]+) joined the party\\.$");
    private static final Pattern IN_PARTY = Pattern.compile("^You'll be partying with: (?<names>.*)$");
    private static final Pattern OTHER_LEFT = Pattern.compile("^(?<name>[^:]+) has left the party\\.$");
    private static final Pattern OTHER_REMOVED = Pattern.compile("^(?<name>[^:]+) has been removed from the party\\.$");
    private static final Pattern OTHER_OFFLINE = Pattern.compile("^Kicked (?<name>[^:]+) because they were offline\\.$");
    private static final Pattern OTHER_DISCONNECTED = Pattern.compile("^(?<name>[^:]+) was removed from your party because they disconnected\\.$");
    private static final Pattern TRANSFER_ON_LEAVE = Pattern.compile("^The party was transferred to (?<owner>[^:]+?) because (?<name>[^:]+?) left$");
    private static final Pattern TRANSFER_VOLUNTARY = Pattern.compile("^The party was transferred to (?<owner>[^:]+?) by (?<name>[^:]+)$");
    private static final Pattern DISBANDED = Pattern.compile("^[^:]+ has disbanded the party!$");
    private static final Pattern YOU_KICKED = Pattern.compile("^You have been (?:removed|kicked) from the party.*$");
    private static final Pattern DISBANDED_ANY = Pattern.compile("^The party was disbanded.*$");
    private static final Pattern MEMBER_DISCONNECTED = Pattern.compile("^(?:The party leader, )?(?<name>[^:]+?) has disconnected, they have \\d+ minutes to rejoin before (?:they are removed from the party|the party is disbanded)\\.$");
    private static final Pattern MEMBER_REJOINED = Pattern.compile("^(?<name>[^:]+?) has rejoined\\.$");
    private static final Pattern LIST_START = Pattern.compile("^Party Members \\(\\d+\\)$");
    private static final Pattern LIST_LINE = Pattern.compile("^Party (?<kind>Leader|Moderators|Members): (?<names>.*)$");
    private static final Pattern PARTY_CHAT = Pattern.compile("^Party > (?:\\[[^\\]]+\\]\\s*)?(?<name>[A-Za-z0-9_]{1,16}): .*$");
    private static final Pattern FINDER_JOIN = Pattern.compile("^Party Finder > (?<name>[^:]+?) joined the (?:dungeon )?group!.*$");

    private static final List<String> LEFT_THE_PARTY = List.of(
            "You left the party.",
            "The party was disbanded because all invites expired and the party was empty.",
            "The party was disbanded because the party leader disconnected.");

    /** Hypixel's answers when you are in no party */
    private static final List<String> NOT_IN_PARTY = List.of(
            "You are not currently in a party.",
            "You are not in a party.",
            "You are not in a party right now.");

    /** The mod's running party: one game, one party */
    public static final PartyRoster INSTANCE = new PartyRoster();

    private final List<String> members = new ArrayList<>();
    private final Set<String> disconnected = new HashSet<>();
    private String leader;
    /** Does the mod know how things stand with the party - from a list, a join, an end? Without that, "no members" is only "nothing seen" */
    private boolean known = false;

    /** The other members, in the order in which they were seen (without yourself) */
    public List<String> members() {
        return List.copyOf(members);
    }

    /** The leader, as far as known, otherwise null */
    public String leader() {
        return leader;
    }

    public boolean inParty() {
        return !members.isEmpty();
    }

    /** Does the mod know how things stand with the party? No means: since the start (or the connection) it has seen nothing unambiguous - the list can be empty although you are in a party */
    public boolean isKnown() {
        return known;
    }

    /** The members whose connection is gone ("has disconnected, they have 5 minutes to rejoin"), lower-cased - only those still in the party */
    public Set<String> offline() {
        if (disconnected.isEmpty()) return Set.of();
        Set<String> out = new HashSet<>();
        for (String member : members) {
            String key = key(member);
            if (disconnected.contains(key)) out.add(key);
        }
        return out;
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    /** Is this player in the party (upper and lower case do not matter)? The list does not include yourself - the question is not meant for that */
    public boolean contains(String name) {
        if (name == null || members.isEmpty()) return false;
        for (String known : members) {
            if (known.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    /** Forget everything: the party is unknown (new connection, start). If the mod concludes "no party" after a party has ended, that is {@link #isKnown() known} */
    public void clear() {
        members.clear();
        disconnected.clear();
        leader = null;
        known = false;
    }

    /** Hypixel has said that you are in no party (or it ended): empty, and that is known */
    private void endParty() {
        clear();
        known = true;
    }

    /**
     * From Hypixel's Mod API (Party from Hypixel): replaces the other members (without yourself) and the leader with what Hypixel has said. The absent ones remain only for names that are still in
     * the list. After that the party is {@link #isKnown() known}. The chat lines keep being read and change the list until Hypixel names the next state.
     *
     * @param others     the names of the other members (the leader included, if it is someone else); whatever is not a name is skipped
     * @param leaderName the leader (for yourself your own name) or null
     */
    public void applyApi(List<String> others, String leaderName) {
        members.clear();
        if (others != null) {
            for (String name : others) {
                if (!PlayerNames.isName(name) || containsName(name)) continue;
                members.add(name);
            }
        }
        disconnected.removeIf(gone -> members.stream().noneMatch(member -> key(member).equals(gone)));
        leader = leaderName == null || leaderName.isBlank() ? null : leaderName;
        known = true;
    }

    /** From Hypixel's Mod API: you are in no party - empty, and that is known */
    public void applyApiEnd() {
        endParty();
    }

    private boolean containsName(String name) {
        for (String member : members) {
            if (member.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    /** A member leaves (leaving, kick, connection gone): out of the list and out of the absent ones */
    private void drop(String name) {
        members.removeIf(member -> member.equalsIgnoreCase(name));
        disconnected.remove(key(name));
    }

    /** Is this Hypixel's answer when you are in no party? */
    public static boolean isNotInPartyLine(String line) {
        return line != null && NOT_IN_PARTY.contains(line.trim());
    }

    /** Does the line belong to the answer to {@code /party list} (the heading "Party Members (3)" and the lines with the names)? */
    public static boolean isPartyListLine(String line) {
        if (line == null) return false;
        String text = line.trim();
        return LIST_START.matcher(text).matches() || LIST_LINE.matcher(text).matches();
    }

    /** Is there something in the line that concerns the party? A cheap look, so that not every chat line goes through all patterns */
    public static boolean mightConcern(String plain) {
        return plain != null && (plain.contains("arty") || plain.contains("Kicked ") || plain.contains("group!") || plain.contains("rejoined"));
    }

    /**
     * Read a chat line (plain text). If the text contains several lines, each is read individually.
     *
     * @param self your own name: it is never in the list
     */
    public void onLine(String plain, String self) {
        if (plain == null) return;
        for (String raw : plain.split("\n")) {
            String line = raw.trim();
            if (!line.isEmpty()) readLine(line, self);
        }
    }

    private void readLine(String line, String self) {
        Matcher m;
        if ((m = YOU_JOINED.matcher(line)).matches()) {
            String name = PlayerNames.clean(m.group("name"));
            leader = name;
            known = true;
            add(name, self);
            return;
        }
        if ((m = OTHER_JOINED.matcher(line)).matches()) {
            if (members.isEmpty()) leader = self;
            add(PlayerNames.clean(m.group("name")), self);
            return;
        }
        if ((m = IN_PARTY.matcher(line)).matches()) {
            for (String name : m.group("names").split(", ")) add(PlayerNames.clean(name), self);
            known = true;
            return;
        }
        if ((m = FINDER_JOIN.matcher(line)).matches()) {
            add(PlayerNames.clean(m.group("name")), self);
            return;
        }
        if ((m = OTHER_LEFT.matcher(line)).matches()) {
            drop(PlayerNames.clean(m.group("name")));
            return;
        }
        if ((m = OTHER_REMOVED.matcher(line)).matches()) {
            drop(PlayerNames.clean(m.group("name")));
            return;
        }
        if ((m = OTHER_OFFLINE.matcher(line)).matches()) {
            drop(PlayerNames.clean(m.group("name")));
            return;
        }
        if ((m = OTHER_DISCONNECTED.matcher(line)).matches()) {
            drop(PlayerNames.clean(m.group("name")));
            return;
        }
        // Skysoft: a member's connection is gone, they have a few minutes to come back - they stay in the list, remembered as absent
        if ((m = MEMBER_DISCONNECTED.matcher(line)).matches()) {
            String name = PlayerNames.clean(m.group("name"));
            if (self != null && name.equalsIgnoreCase(self)) return;
            add(name, self);
            if (PlayerNames.isName(name)) disconnected.add(key(name));
            return;
        }
        if ((m = MEMBER_REJOINED.matcher(line)).matches()) {
            disconnected.remove(key(PlayerNames.clean(m.group("name"))));
            return;
        }
        if ((m = TRANSFER_ON_LEAVE.matcher(line)).matches()) {
            leader = PlayerNames.clean(m.group("owner"));
            drop(PlayerNames.clean(m.group("name")));
            return;
        }
        if ((m = TRANSFER_VOLUNTARY.matcher(line)).matches()) {
            leader = PlayerNames.clean(m.group("owner"));
            return;
        }
        if (DISBANDED.matcher(line).matches() || DISBANDED_ANY.matcher(line).matches() || YOU_KICKED.matcher(line).matches() || LEFT_THE_PARTY.contains(line)
                || NOT_IN_PARTY.contains(line)) {
            endParty();
            return;
        }
        if (LIST_START.matcher(line).matches()) {
            members.clear();
            known = true;
            return;
        }
        if ((m = LIST_LINE.matcher(line)).matches()) {
            boolean isLeader = m.group("kind").equals("Leader");
            for (String entry : m.group("names").split("●")) {
                String name = PlayerNames.clean(entry);
                if (name.isEmpty()) continue;
                add(name, self);
                if (isLeader) leader = name;
            }
            return;
        }
        if ((m = PARTY_CHAT.matcher(line)).matches()) {
            add(m.group("name"), self);
        }
    }

    private void add(String name, String self) {
        if (!PlayerNames.isName(name)) return;
        if (self != null && name.equalsIgnoreCase(self)) return;
        for (String known : members) {
            if (known.equalsIgnoreCase(name)) return;
        }
        members.add(name);
    }
}
