package com.shokiteufel.shokimod.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Die Zeilen des Party-Kastens (Guild / Party > Party > Show party panel): wer in der Party ist, der Leiter zuerst. Rein: keine Minecraft-Typen.
 *
 * <p>Wunsch des Users (6.12.): "eine Party-Anzeige"; dazu das Rechtsklick-Menue ({@link PartyActions}). Die Liste kommt aus {@link PartyRoster}
 * (die Mod kennt nur, was sie im Chat gesehen hat; einen selbst fuehrt sie nicht, deshalb kommt der eigene Name hier dazu). Reihenfolge: der Leiter, dann man selbst, dann die anderen in der
 * Reihenfolge, in der sie gesehen wurden. Ist sonst niemand in der Party, gibt es keine Zeilen - allein ist man in keiner Party.
 */
public final class PartyPanelLines {

    /** Ein Platz im Kasten; {@code offline}: die Verbindung des Mitglieds ist weg, es hat ein paar Minuten zurueckzukommen (Skysoft zeigt das auch) */
    public record Entry(String name, boolean leader, boolean self, boolean offline) {
        public Entry(String name, boolean leader, boolean self) {
            this(name, leader, self, false);
        }
    }

    private PartyPanelLines() {
    }

    /**
     * Die Plaetze im Kasten.
     *
     * @param others die anderen Mitglieder (ohne einen selbst)
     * @param leader der Leiter, soweit bekannt (kann man selbst sein), sonst null
     * @param self   der eigene Name, soweit bekannt, sonst null
     */
    public static List<Entry> entries(List<String> others, String leader, String self) {
        return entries(others, leader, self, Set.of());
    }

    /** Wie {@link #entries(List, String, String)}; {@code offline}: kleingeschriebene Namen der Mitglieder, deren Verbindung weg ist (man selbst gilt nie als abwesend) */
    public static List<Entry> entries(List<String> others, String leader, String self, Set<String> offline) {
        List<Entry> out = new ArrayList<>();
        if (others == null || others.isEmpty()) return out;
        boolean haveSelf = self != null && !self.isBlank();
        // Erst alle Namen in der Reihenfolge: man selbst, dann die anderen (ohne Doppelte, ohne den eigenen noch einmal)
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

    /** Die Ueberschrift: "Party (3)" */
    public static String title(int count) {
        return "Party (" + count + ")";
    }

    /**
     * Der Text einer Zeile mit Farbcodes - nur der Name, nichts dahinter (Wunsch des Users, 7.12.: "alle Member gleiche Farbe, nur der Leader Orange und offline Rot, und nicht mehr das Zeug hinter
     * dem Namen"). Alle in Weiss, der Leiter in Orange (Gold), wer abwesend ist in Rot. Ist der Leiter abwesend, gilt Rot: das ist die Meldung, die man sehen muss. Man selbst hat keine eigene Farbe.
     */
    public static String text(Entry entry) {
        String colour = entry.offline() ? "§c" : entry.leader() ? "§6" : "§f";
        return colour + entry.name();
    }

    /** Welcher Spieler steht in dieser Zeile des Kastens? Zeile 0 ist die Ueberschrift; null, wo keiner steht */
    public static String nameAtRow(List<Entry> entries, int row) {
        if (entries == null || row < 1 || row > entries.size()) return null;
        return entries.get(row - 1).name();
    }

    /** Ist man selbst der Leiter? Nur wenn der Platz, der als Leiter gilt, der eigene ist - kennt die Mod den Leiter nicht, ist die Antwort nein (dann kein "Transfer") */
    public static boolean youLead(List<Entry> entries) {
        if (entries == null) return false;
        for (Entry entry : entries) {
            if (entry.leader() && entry.self()) return true;
        }
        return false;
    }

    /** Das Beispiel im HUD-Editor: ein Leiter, man selbst und einer, dessen Verbindung weg ist - alle drei Farben */
    public static List<Entry> sample() {
        return entries(List.of("Friend_One", "Friend_Two"), "Friend_One", "You", Set.of("friend_two"));
    }
}
