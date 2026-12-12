package com.shokiteufel.shokimod.paket.zustand;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The server's teams, reconstructed from the team packets. Hypixel delivers the visible text of the sidebar and the
 * names of the tab list via teams: the entry only has an invisible name, the text is in the prefix and suffix
 * of the team it belongs to.
 *
 * <p>Pure logic without Minecraft types (testable). Every input returns the members whose display may have
 * changed because of it, so that dependents only recompute when it concerns them. Main thread only.
 */
public final class TeamZustand {

    private static final class Team {
        String praefix = "";
        String suffix = "";
        final Set<String> mitglieder = new HashSet<>();
    }

    private final Map<String, Team> teams = new HashMap<>();
    private final Map<String, String> teamVon = new HashMap<>();

    /** Create a team (or create it anew) with members. */
    public Set<String> anlegen(String name, String praefix, String suffix, Collection<String> mitglieder) {
        Set<String> betroffen = new HashSet<>();
        Team alt = teams.remove(name);
        if (alt != null) {
            for (String m : alt.mitglieder) {
                teamVon.remove(m);
                betroffen.add(m);
            }
        }
        Team neu = new Team();
        neu.praefix = Klartext.entfernen(praefix);
        neu.suffix = Klartext.entfernen(suffix);
        teams.put(name, neu);
        betroffen.addAll(hinzuInnen(name, neu, mitglieder));
        return betroffen;
    }

    /** Change prefix and suffix of a team. Unknown team: nothing. */
    public Set<String> aendern(String name, String praefix, String suffix) {
        Team team = teams.get(name);
        if (team == null) {
            return Set.of();
        }
        team.praefix = Klartext.entfernen(praefix);
        team.suffix = Klartext.entfernen(suffix);
        return new HashSet<>(team.mitglieder);
    }

    public Set<String> entfernen(String name) {
        Team team = teams.remove(name);
        if (team == null) {
            return Set.of();
        }
        for (String m : team.mitglieder) {
            teamVon.remove(m);
        }
        return team.mitglieder;
    }

    /** Add members; a member always belongs to only one team and is removed from its old one. */
    public Set<String> hinzu(String name, Collection<String> mitglieder) {
        Team team = teams.get(name);
        return team == null ? Set.of() : hinzuInnen(name, team, mitglieder);
    }

    public Set<String> weg(String name, Collection<String> mitglieder) {
        Team team = teams.get(name);
        if (team == null) {
            return Set.of();
        }
        Set<String> betroffen = new HashSet<>();
        for (String m : mitglieder) {
            if (team.mitglieder.remove(m)) {
                teamVon.remove(m, name);
                betroffen.add(m);
            }
        }
        return betroffen;
    }

    private Set<String> hinzuInnen(String name, Team team, Collection<String> mitglieder) {
        Set<String> betroffen = new HashSet<>();
        for (String m : mitglieder) {
            String vorher = teamVon.put(m, name);
            if (vorher != null && !vorher.equals(name)) {
                Team alt = teams.get(vorher);
                if (alt != null) {
                    alt.mitglieder.remove(m);
                }
            }
            team.mitglieder.add(m);
            betroffen.add(m);
        }
        return betroffen;
    }

    /** Name of the team the member belongs to; empty if it is in none. */
    public String teamName(String mitglied) {
        return teamVon.getOrDefault(mitglied, "");
    }

    /** The text that the game shows for the member: prefix, name, suffix (without color codes). */
    public String anzeige(String mitglied) {
        Team team = teams.get(teamVon.get(mitglied));
        return team == null ? Klartext.entfernen(mitglied) : team.praefix + Klartext.entfernen(mitglied) + team.suffix;
    }

    public int anzahl() {
        return teams.size();
    }

    public void leeren() {
        teams.clear();
        teamVon.clear();
    }
}
