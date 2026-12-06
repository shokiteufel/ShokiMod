package com.shokiteufel.shokimod.handler;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Das Gedaechtnis fuer Superpairs (Experimentation Table; Idee und Regeln von Skyblocker, SuperpairsSolver). Das Spiel versteckt Gegenstaende hinter Knoepfen; man deckt zwei
 * auf, passen sie zusammen, bleiben sie offen, sonst werden sie wieder verdeckt. Der Helfer merkt sich, was hinter jedem schon aufgedeckten Knopf war, und faerbt die
 * verdeckten Knoepfe ein:
 * <ul>
 *   <li><b>gruen</b>: Der Gegenstand, den man gerade als ersten Knopf aufgedeckt hat, liegt auch hinter diesem Knopf - der zweite Klick gehoert hierher;</li>
 *   <li><b>gelb</b>: Beide Knoepfe dieses Paares sind bekannt (hinter beiden liegt dasselbe);</li>
 *   <li><b>rot</b>: Hier lag schon etwas, aber der Partner ist noch nicht gefunden.</li>
 * </ul>
 * Es gibt keine Sperre: Beim Suchen ist jeder Klick erlaubt.
 *
 * <p>Rein und ohne Spiel pruefbar: Er bekommt je Tick alle Plaetze des Fensters als {@link Cell} (Schluessel des Stuecks, Name, ob es ein verdeckter Knopf oder Rahmen ist) und
 * die Klicks des Spielers.
 */
final class SuperpairsCore {

    /** Ein Platz des Fensters: der Schluessel des Stuecks (gleiche Gegenstaende haben gleiche Schluessel), sein Name, und ob er einen verdeckten Knopf oder den Rahmen zeigt */
    record Cell(String key, String name, boolean hidden) {
    }

    enum Colour {
        GREEN, YELLOW, RED
    }

    /** So heisst jeder verdeckte Knopf, sobald man den ersten aufgedeckt hat (vorher "Click a button!") */
    static final String SECOND_CLICK_TEXT = "Click a second button!";

    /** Was hinter welchem Platz lag (Schluessel des Stuecks), nach Platz geordnet */
    private final Map<Integer, String> slots = new TreeMap<>();
    /** Die Plaetze, hinter denen dasselbe liegt wie hinter einem anderen bekannten Platz */
    private final Set<Integer> duplicates = new TreeSet<>();
    /** Der zuletzt angeklickte Platz: Sein Inhalt wird gemerkt, sobald er aufgedeckt ist */
    private int prevClicked = 0;
    /** Der Schluessel des zuletzt aufgedeckten Stuecks (null: seit dem letzten Klick noch keins) */
    private String current = null;

    /** Wie viele Plaetze schon bekannt sind */
    int known() {
        return slots.size();
    }

    Set<Integer> duplicates() {
        return duplicates;
    }

    /** Alles vergessen (Fenster zu) */
    void reset() {
        slots.clear();
        duplicates.clear();
        prevClicked = 0;
        current = null;
    }

    /** Ist das ein verdeckter Knopf oder der Rahmen oder nichts (Skyblocker: cyanfarbenes Glas, schwarze Scheibe, Luft)? Nach dem Namen im Register */
    static boolean hiddenPath(String itemPath) {
        return itemPath == null || itemPath.isEmpty() || itemPath.equals("cyan_stained_glass") || itemPath.equals("black_stained_glass_pane") || itemPath.equals("air");
    }

    /** Der Schluessel eines Stuecks: Gegenstand, Name und Anzahl - zwei Stuecke mit demselben Schluessel gehoeren zu einem Paar */
    static String keyOf(String itemPath, String name, int count) {
        return itemPath + "|" + (name == null ? "" : name) + "|" + count;
    }

    /** Ein Klick des Spielers auf einen Platz: Dessen Inhalt wird gemerkt, sobald er aufgedeckt ist; das zuletzt aufgedeckte Stueck gilt nicht mehr */
    void onClick(int slot) {
        prevClicked = slot;
        current = null;
    }

    /** Ein Tick: Ist der zuletzt angeklickte Platz jetzt aufgedeckt und noch unbekannt, wird sein Inhalt gemerkt (und ein zweiter Platz mit demselben Inhalt als Paar) */
    void tick(Map<Integer, Cell> display) {
        if (slots.containsKey(prevClicked)) return;
        Cell cell = display.get(prevClicked);
        if (cell == null || cell.hidden()) return;
        for (Map.Entry<Integer, String> known : slots.entrySet()) {
            if (known.getValue().equals(cell.key())) {
                duplicates.add(known.getKey());
                duplicates.add(prevClicked);
                break;
            }
        }
        slots.put(prevClicked, cell.key());
        current = cell.key();
    }

    /**
     * Die Farben der Plaetze: nur die, hinter denen etwas Bekanntes liegt, das gerade nicht zu sehen ist (der Platz zeigt etwas anderes - meist wieder den verdeckten Knopf).
     * Ein Platz, der noch zeigt, was dahinter liegt (offene Paare, der gerade aufgedeckte), bekommt keine Farbe.
     */
    Map<Integer, Colour> colours(Map<Integer, Cell> display) {
        Map<Integer, Colour> out = new TreeMap<>();
        for (Map.Entry<Integer, Cell> entry : display.entrySet()) {
            int slot = entry.getKey();
            String stored = slots.get(slot);
            if (stored == null || stored.equals(entry.getValue().key())) continue;
            if (current != null && current.equals(stored) && SECOND_CLICK_TEXT.equals(entry.getValue().name())) {
                out.put(slot, Colour.GREEN);
            } else if (duplicates.contains(slot)) {
                out.put(slot, Colour.YELLOW);
            } else {
                out.put(slot, Colour.RED);
            }
        }
        return out;
    }
}
