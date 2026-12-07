package com.shokiteufel.shokimod.chat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wer in der Party ist, soweit die Mod es aus dem Chat weiss - fuer die Vorschlaege von {@code /p kick ...} und die Zeile "Party (3 members)" im Kasten
 * "Current Chat Display". Rein: keine Minecraft-Typen.
 *
 * Herkunft der Idee: SkyHanni (LGPL-2.1, {@code PartyApi}). Von dort stammen die Zeilen, an denen Hypixel Beitritt, Austritt, Rauswurf, Uebergabe und Ende der
 * Party meldet, und die Liste von {@code /party list} ("Party Members (2)" und "Party Leader: ...", "Party Moderators: ...", "Party Members: ..." mit "●" hinter
 * jedem Namen); die Beispielzeilen der Tests sind SkyHannis {@code REGEX-TEST}-Zeilen ohne Farbcodes. Die Umsetzung ist eigene Arbeit: Java, im Klartext; ein
 * Name darf hier keinen Doppelpunkt enthalten, damit eine Zeile, die ein Spieler schreibt und die so aussieht wie eine Meldung, nichts verstellt.
 *
 * <p>Die Mod kennt nur, was sie gesehen hat: Wer vor dem Start der Mod in einer Party war, fehlt, bis {@code /party list} gelaufen ist. Die Liste enthaelt einen
 * selbst nicht.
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

    /** Hypixels Antworten, wenn man in keiner Party ist */
    private static final List<String> NOT_IN_PARTY = List.of(
            "You are not currently in a party.",
            "You are not in a party.",
            "You are not in a party right now.");

    /** Die laufende Party der Mod: ein Spiel, eine Party */
    public static final PartyRoster INSTANCE = new PartyRoster();

    private final List<String> members = new ArrayList<>();
    private final Set<String> disconnected = new HashSet<>();
    private String leader;
    /** Weiss die Mod, wie es um die Party steht - aus einer Liste, einem Beitritt, einem Ende? Ohne das ist "keine Mitglieder" nur "nichts gesehen" */
    private boolean known = false;

    /** Die anderen Mitglieder, in der Reihenfolge, in der sie gesehen wurden (ohne einen selbst) */
    public List<String> members() {
        return List.copyOf(members);
    }

    /** Der Leiter, soweit bekannt, sonst null */
    public String leader() {
        return leader;
    }

    public boolean inParty() {
        return !members.isEmpty();
    }

    /** Weiss die Mod, wie es um die Party steht? Nein heisst: Sie hat seit dem Start (oder der Verbindung) nichts Eindeutiges gesehen - die Liste kann leer sein, obwohl man in einer Party ist */
    public boolean isKnown() {
        return known;
    }

    /** Die Mitglieder, deren Verbindung weg ist ("has disconnected, they have 5 minutes to rejoin"), kleingeschrieben - nur solche, die noch in der Party stehen */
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

    /** Ist dieser Spieler in der Party (Gross- und Kleinschreibung zaehlt nicht)? Einen selbst fuehrt die Liste nicht - dafuer ist die Frage nicht gedacht */
    public boolean contains(String name) {
        if (name == null || members.isEmpty()) return false;
        for (String known : members) {
            if (known.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    /** Alles vergessen: Die Party ist unbekannt (neue Verbindung, Start). Kommt die Mod nach einem Ende der Party zu dem Schluss "keine Party", ist das {@link #isKnown() bekannt} */
    public void clear() {
        members.clear();
        disconnected.clear();
        leader = null;
        known = false;
    }

    /** Hypixel hat gesagt, dass man in keiner Party ist (oder sie endete): leer, und das ist bekannt */
    private void endParty() {
        clear();
        known = true;
    }

    /**
     * Aus Hypixels Mod API (Party from Hypixel): ersetzt die anderen Mitglieder (ohne einen selbst) und den Leiter durch das, was Hypixel gesagt hat. Die Abwesenden bleiben nur fuer Namen, die noch in
     * der Liste stehen. Danach ist die Party {@link #isKnown() bekannt}. Die Chatzeilen lesen weiter mit und aendern die Liste, bis Hypixel den naechsten Stand nennt.
     *
     * @param others     die Namen der anderen Mitglieder (der Leiter dabei, wenn er ein anderer ist); was kein Name ist, wird uebergangen
     * @param leaderName der Leiter (bei einem selbst der eigene Name) oder null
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

    /** Aus Hypixels Mod API: man ist in keiner Party - leer, und das ist bekannt */
    public void applyApiEnd() {
        endParty();
    }

    private boolean containsName(String name) {
        for (String member : members) {
            if (member.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    /** Ein Mitglied geht (Austritt, Rauswurf, Verbindung weg): aus der Liste und aus den Abwesenden */
    private void drop(String name) {
        members.removeIf(member -> member.equalsIgnoreCase(name));
        disconnected.remove(key(name));
    }

    /** Ist das Hypixels Antwort, wenn man in keiner Party ist? */
    public static boolean isNotInPartyLine(String line) {
        return line != null && NOT_IN_PARTY.contains(line.trim());
    }

    /** Gehoert die Zeile zur Antwort auf {@code /party list} (die Ueberschrift "Party Members (3)" und die Zeilen mit den Namen)? */
    public static boolean isPartyListLine(String line) {
        if (line == null) return false;
        String text = line.trim();
        return LIST_START.matcher(text).matches() || LIST_LINE.matcher(text).matches();
    }

    /** Ist an der Zeile etwas, das die Party betrifft? Ein billiger Blick, damit nicht jede Chatzeile durch alle Muster geht */
    public static boolean mightConcern(String plain) {
        return plain != null && (plain.contains("arty") || plain.contains("Kicked ") || plain.contains("group!") || plain.contains("rejoined"));
    }

    /**
     * Eine Chatzeile lesen (Klartext). Enthaelt der Text mehrere Zeilen, wird jede einzeln gelesen.
     *
     * @param self der eigene Name: er steht nie in der Liste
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
        // Skysoft: Die Verbindung eines Mitglieds ist weg, es hat ein paar Minuten, um zurueckzukommen - es bleibt in der Liste, als abwesend gemerkt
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
