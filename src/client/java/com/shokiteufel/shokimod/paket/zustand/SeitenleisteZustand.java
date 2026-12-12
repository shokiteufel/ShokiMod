package com.shokiteufel.shokimod.paket.zustand;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The sidebar, reconstructed from the packets: which objective is displayed, its title, the scores per entry and the
 * teams that supply the visible text ({@link TeamZustand}). Replaces polling the sidebar every tick:
 * a packet says directly <i>what</i> has changed, and the listener receives exactly the changed lines.
 *
 * <p>Rules as in vanilla: lines by score descending, on a tie by name (case-insensitive);
 * entries whose name starts with {@code #} are hidden; at most 15 lines. If a score has its own
 * display text, that applies, otherwise prefix, name and suffix of the team.
 *
 * <p>Pure logic without Minecraft types (testable), main thread only. The texts are without color codes.
 */
public final class SeitenleisteZustand {
    public static final int MAX_ZEILEN = 15;

    /** What has changed in the visible sidebar. */
    public record Aenderung(String titelAlt, String titelNeu, List<String> alt, List<String> neu, List<Integer> geaenderteZeilen) {
    }

    @FunctionalInterface
    public interface Hoerer {
        void geaendert(Aenderung aenderung);
    }

    private record Eintrag(String name, int punkte, String anzeigeText) {
    }

    private static final Comparator<Eintrag> ANZEIGE = Comparator.comparingInt(Eintrag::punkte).reversed()
            .thenComparing(Eintrag::name, String.CASE_INSENSITIVE_ORDER);

    private final TeamZustand teams;
    private final Map<String, String> titel = new HashMap<>();
    private final Map<String, Map<String, Eintrag>> ziele = new HashMap<>();
    private final List<Hoerer> hoerer = new ArrayList<>();
    private String anzeigeZiel;
    private String sichtbarerTitel = "";
    private List<String> zeilen = List.of();

    public SeitenleisteZustand(TeamZustand teams) {
        this.teams = teams;
    }

    public void hoeren(Hoerer h) {
        hoerer.add(h);
    }

    public void hoererLeeren() {
        hoerer.clear();
    }

    /** Title of the sidebar (empty if none is displayed). */
    public String titel() {
        return sichtbarerTitel;
    }

    /** The visible lines, top to bottom, without color codes. */
    public List<String> zeilen() {
        return zeilen;
    }

    // ------------------------------------------------------------------ Inputs

    /** The objective displayed in the sidebar; null or empty = none. */
    public void anzeigeZiel(String name) {
        anzeigeZiel = name == null || name.isEmpty() ? null : name;
        neuBerechnen();
    }

    /** Create (0), remove (1) or change (2) an objective. */
    public void ziel(String name, String titelText, int methode) {
        if (methode == 1) {
            titel.remove(name);
            ziele.remove(name);
            if (name.equals(anzeigeZiel)) {
                anzeigeZiel = null;
            }
        } else {
            titel.put(name, Klartext.entfernen(titelText));
            ziele.computeIfAbsent(name, k -> new HashMap<>());
        }
        neuBerechnen();
    }

    /** Set a score; {@code anzeigeText} is the entry's own text or null. */
    public void punkte(String ziel, String eintrag, int wert, String anzeigeText) {
        ziele.computeIfAbsent(ziel, k -> new HashMap<>()).put(eintrag, new Eintrag(eintrag, wert,
                anzeigeText == null ? null : Klartext.entfernen(anzeigeText)));
        if (ziel.equals(anzeigeZiel)) {
            neuBerechnen();
        }
    }

    /** Delete a score, in one objective or (null) in all. */
    public void punkteLoeschen(String eintrag, String ziel) {
        boolean sichtbar = false;
        for (Map.Entry<String, Map<String, Eintrag>> e : ziele.entrySet()) {
            if ((ziel == null || ziel.equals(e.getKey())) && e.getValue().remove(eintrag) != null && e.getKey().equals(anzeigeZiel)) {
                sichtbar = true;
            }
        }
        if (sichtbar) {
            neuBerechnen();
        }
    }

    /** The teams have changed for these members: recompute only if one of them is in the sidebar. */
    public void teamGeaendert(Collection<String> betroffeneMitglieder) {
        if (anzeigeZiel == null || betroffeneMitglieder.isEmpty()) {
            return;
        }
        Map<String, Eintrag> eintraege = ziele.get(anzeigeZiel);
        if (eintraege == null) {
            return;
        }
        Set<String> sichtbar = eintraege.keySet();
        for (String m : betroffeneMitglieder) {
            if (sichtbar.contains(m)) {
                neuBerechnen();
                return;
            }
        }
    }

    public void leeren() {
        titel.clear();
        ziele.clear();
        anzeigeZiel = null;
        neuBerechnen();
    }

    // ------------------------------------------------------------------ Computing

    private void neuBerechnen() {
        String neuerTitel = anzeigeZiel == null ? "" : titel.getOrDefault(anzeigeZiel, "");
        List<String> neu = List.of();
        if (anzeigeZiel != null) {
            Map<String, Eintrag> eintraege = ziele.get(anzeigeZiel);
            if (eintraege != null && !eintraege.isEmpty()) {
                List<Eintrag> sortiert = new ArrayList<>(eintraege.size());
                for (Eintrag e : eintraege.values()) {
                    if (!e.name().startsWith("#")) {
                        sortiert.add(e);
                    }
                }
                sortiert.sort(ANZEIGE);
                List<String> texte = new ArrayList<>(Math.min(MAX_ZEILEN, sortiert.size()));
                for (int i = 0; i < sortiert.size() && i < MAX_ZEILEN; i++) {
                    Eintrag e = sortiert.get(i);
                    texte.add(e.anzeigeText() != null ? e.anzeigeText() : teams.anzeige(e.name()));
                }
                neu = List.copyOf(texte);
            }
        }
        if (neu.equals(zeilen) && neuerTitel.equals(sichtbarerTitel)) {
            return;
        }
        List<Integer> geaendert = new ArrayList<>();
        int n = Math.max(zeilen.size(), neu.size());
        for (int i = 0; i < n; i++) {
            String a = i < zeilen.size() ? zeilen.get(i) : null;
            String b = i < neu.size() ? neu.get(i) : null;
            if (a == null ? b != null : !a.equals(b)) {
                geaendert.add(i);
            }
        }
        Aenderung aenderung = new Aenderung(sichtbarerTitel, neuerTitel, zeilen, neu, List.copyOf(geaendert));
        zeilen = neu;
        sichtbarerTitel = neuerTitel;
        for (Hoerer h : hoerer) {
            try {
                h.geaendert(aenderung);
            } catch (Throwable t) {
                HoererFehler.melden("Seitenleiste", t);
            }
        }
    }
}
