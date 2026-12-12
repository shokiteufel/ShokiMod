package com.shokiteufel.shokimod.paket.zustand;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The tab list, reconstructed from the packets: entries with name, display name, list order, game mode and visibility,
 * plus header and footer. Hypixel places the widgets (Area, Server, Profile, Pet, Stats, ...) as entries with
 * display names into the list; the order of the lines is the one in which vanilla draws them.
 *
 * <p>Sorting as in vanilla (PlayerTabOverlay): higher list order first, spectators last, then team name, then
 * name case-insensitively; only listed entries, at most 80. The text of a line is the display name,
 * otherwise prefix, name and suffix of the team ({@link TeamZustand}).
 *
 * <p>Partial updates: a packet carries only the fields of its actions; the others must not change anything. Therefore
 * there is a separate input per action. Pure logic without Minecraft types (testable), main thread only.
 */
public final class TabListeZustand {
    public static final int MAX_ZEILEN = 80;

    /** An entry of the tab list. */
    public static final class Eintrag {
        private final UUID id;
        private String name = "";
        private boolean gelistet;
        private boolean zuschauer;
        private int ordnung;
        private String anzeigename;      // plain text or null

        private Eintrag(UUID id) {
            this.id = id;
        }

        public UUID id() {
            return id;
        }

        public String name() {
            return name;
        }

        public boolean gelistet() {
            return gelistet;
        }

        public int ordnung() {
            return ordnung;
        }

        /** Plain text of the display name, or null if the server has not set one. */
        public String anzeigename() {
            return anzeigename;
        }
    }

    @FunctionalInterface
    public interface Hoerer {
        /** The display name of an entry has changed ({@code alt} or {@code neu} is null if none was set). */
        void anzeigenameGeaendert(UUID id, String name, String alt, String neu);
    }

    private final TeamZustand teams;
    private final Map<UUID, Eintrag> eintraege = new HashMap<>();
    private final List<Hoerer> hoerer = new ArrayList<>();
    private String kopf = "";
    private String fuss = "";
    private List<String> zeilen;     // cache, null = recompute

    public TabListeZustand(TeamZustand teams) {
        this.teams = teams;
    }

    public void hoeren(Hoerer h) {
        hoerer.add(h);
    }

    public void hoererLeeren() {
        hoerer.clear();
    }

    // ------------------------------------------------------------------ Inputs, per action

    public void hinzufuegen(UUID id, String name) {
        Eintrag e = eintraege.computeIfAbsent(id, Eintrag::new);
        e.name = name == null ? "" : name;
        zeilen = null;
    }

    public void gelistet(UUID id, boolean gelistet) {
        Eintrag e = eintraege.get(id);
        if (e != null) {
            e.gelistet = gelistet;
            zeilen = null;
        }
    }

    public void spielmodus(UUID id, boolean zuschauer) {
        Eintrag e = eintraege.get(id);
        if (e != null) {
            e.zuschauer = zuschauer;
            zeilen = null;
        }
    }

    public void ordnung(UUID id, int ordnung) {
        Eintrag e = eintraege.get(id);
        if (e != null) {
            e.ordnung = ordnung;
            zeilen = null;
        }
    }

    /** Set the display name; null deletes it. Reports a real change to the listeners. */
    public void anzeigename(UUID id, String klartext) {
        Eintrag e = eintraege.get(id);
        if (e == null) {
            return;
        }
        String alt = e.anzeigename;
        if (alt == null ? klartext == null : alt.equals(klartext)) {
            return;
        }
        e.anzeigename = klartext;
        zeilen = null;
        for (Hoerer h : hoerer) {
            try {
                h.anzeigenameGeaendert(id, e.name, alt, klartext);
            } catch (Throwable t) {
                HoererFehler.melden("Tab-Liste", t);
            }
        }
    }

    public void entfernen(UUID id) {
        if (eintraege.remove(id) != null) {
            zeilen = null;
        }
    }

    public void kopfUndFuss(String kopfText, String fussText) {
        kopf = kopfText == null ? "" : kopfText;
        fuss = fussText == null ? "" : fussText;
    }

    /** Teams have changed: order and texts may have changed. */
    public void teamsGeaendert() {
        zeilen = null;
    }

    // ------------------------------------------------------------------ Information

    public String kopf() {
        return kopf;
    }

    public String fuss() {
        return fuss;
    }

    public int anzahl() {
        return eintraege.size();
    }

    public Eintrag eintrag(UUID id) {
        return eintraege.get(id);
    }

    /** The lines of the tab list in drawing order, without color codes. Only recomputed on changes. */
    public List<String> zeilen() {
        if (zeilen == null) {
            List<Eintrag> sichtbar = new ArrayList<>();
            for (Eintrag e : eintraege.values()) {
                if (e.gelistet) {
                    sichtbar.add(e);
                }
            }
            Comparator<Eintrag> reihenfolge = Comparator.<Eintrag>comparingInt(e -> -e.ordnung)
                    .thenComparingInt(e -> e.zuschauer ? 1 : 0)
                    .thenComparing(e -> teams.teamName(e.name))
                    .thenComparing(e -> e.name, String::compareToIgnoreCase);
            sichtbar.sort(reihenfolge);
            List<String> texte = new ArrayList<>(Math.min(MAX_ZEILEN, sichtbar.size()));
            for (int i = 0; i < sichtbar.size() && i < MAX_ZEILEN; i++) {
                Eintrag e = sichtbar.get(i);
                texte.add(e.anzeigename != null ? e.anzeigename : teams.anzeige(e.name));
            }
            zeilen = List.copyOf(texte);
        }
        return zeilen;
    }

    public void leeren() {
        eintraege.clear();
        kopf = "";
        fuss = "";
        zeilen = null;
    }
}
