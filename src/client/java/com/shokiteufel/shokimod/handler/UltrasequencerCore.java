package com.shokiteufel.shokimod.handler;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Der Zustandsautomat des Ultrasequencer (Experimentation Table; Idee und Regeln von Skyblocker, UltrasequencerSolver, und SkyHanni, ExperimentsAddonsHelper). Das Spiel zeigt
 * Zahlen auf den Plaetzen (1, 2, 3 ...), jede Runde eine mehr; wenn die Uhr laeuft, sind sie weg, und man muss die Plaetze in der Reihenfolge der Zahlen anklicken. Der
 * Automat merkt sich, wo welche Zahl stand, und weiss danach, welcher Platz als naechster dran ist - und ob ein Klick der richtige ist.
 *
 * <p>Drei Zustaende: {@code REMEMBER} (das Spiel zeigt die Zahlen; sie werden bei jedem Tick neu gelesen, bis die Uhr erscheint), {@code SHOW} (die Uhr laeuft: man ist dran),
 * {@code END} (die Runde ist vorbei - die Farbe der Scheiben hat gewechselt).
 *
 * <p>Abweichungen von Skyblocker, mit Absicht: (1) Das Merken laeuft weiter, solange das Spiel "Remember the pattern!" zeigt, statt einmal beim ersten Mal - kommen die Zahlen
 * nicht alle im selben Tick an, geht keine verloren. (2) Nach dem letzten richtigen Klick ist kein Platz mehr dran (bei Skyblocker blieb der letzte stehen). (3) <b>Gesperrt wird
 * nur, was wir beurteilen koennen</b>: Kennen wir das Muster nicht (die Zahlen wurden nie gelesen), ist kein Klick falsch - eine verpasste Anzeige darf nie dazu fuehren, dass das
 * Spiel nicht mehr zu spielen ist.
 *
 * <p>Rein und ohne Spiel pruefbar: Er bekommt je Tick nur den Text der Anzeige (Platz 49) und die Plaetze 9 bis 44 mit Namen und Scheibenfarbe.
 */
final class UltrasequencerCore {

    enum State {
        REMEMBER, SHOW, END
    }

    /** Was ein Klick bedeutet: gehoert nicht zum Spiel oder Muster unbekannt (ignoriert), der richtige oder ein falscher */
    enum Verdict {
        IGNORED, CORRECT, WRONG
    }

    /** Ein Platz des Spielfelds: Nummer, Name des Stuecks ohne Farbcodes, und die Farbe der Scheibe, wenn es eine gefaerbte Glasscheibe ist (sonst null) */
    record Cell(int slot, String name, String paneColour) {
    }

    /** Das Spielfeld liegt auf den Plaetzen 9 bis 44; Platz 49 zeigt die Uhr oder "Remember the pattern!" */
    static final int FIRST_CELL = 9;
    static final int LAST_CELL = 44;
    static final int STATUS_SLOT = 49;
    private static final String REMEMBER_TEXT = "Remember the pattern!";
    private static final String TIMER_PREFIX = "Timer: ";
    /** Eine Zahl hat hoechstens so viele Stellen: Mehr als die Spielfelder fassen (36 Plaetze) ist keine Nummer eines Platzes */
    private static final Pattern NUMBER = Pattern.compile("\\d{1,3}");

    private State state = State.REMEMBER;
    /** Welche Zahl auf welchem Platz stand (nach Platz geordnet) */
    private final Map<Integer, Integer> numbers = new TreeMap<>();
    /** Der Platz, der als naechster dran ist (0: keiner) */
    private int nextSlot = 0;
    /** Die Farbe der Scheiben in dieser Runde: Wechselt sie, ist die Runde zu Ende */
    private String lastColour = null;

    State state() {
        return state;
    }

    /** Der Platz mit der naechsten Zahl, solange man dran ist; sonst 0 */
    int nextSlot() {
        return state == State.SHOW ? nextSlot : 0;
    }

    /** Wie viele Zahlen bekannt sind */
    int known() {
        return numbers.size();
    }

    /** Alles vergessen (Fenster zu, Spiel zu Ende) */
    void reset() {
        state = State.REMEMBER;
        numbers.clear();
        nextSlot = 0;
        lastColour = null;
    }

    /** Die Zahl, die ein Name nennt ("12"); null, wenn der Name keine Zahl ist */
    static Integer numberOf(String name) {
        if (name == null || !NUMBER.matcher(name).matches()) return null;
        return Integer.parseInt(name);
    }

    /** Die Farbe zu einer gefaerbten Glasscheibe aus ihrem Namen im Register ("red_stained_glass_pane" ist "red"); null bei allem anderen */
    static String paneColourOf(String itemPath) {
        if (itemPath == null || !itemPath.endsWith("_stained_glass_pane")) return null;
        String colour = itemPath.substring(0, itemPath.length() - "_stained_glass_pane".length());
        return colour.isEmpty() ? null : colour;
    }

    /** Die Farbe der ersten bunten Scheibe im Spielfeld; die schwarzen sind der Rahmen und zaehlen nicht. null, wenn keine da ist */
    private static String firstPaneColour(List<Cell> cells) {
        for (Cell cell : cells) {
            String colour = cell.paneColour();
            if (colour != null && !colour.equals("black")) return colour;
        }
        return null;
    }

    /**
     * Ein Tick: den Stand des Spiels lesen.
     *
     * @param status der Name des Stuecks in Platz 49 ohne Farbcodes ("Remember the pattern!", "Timer: 8s" ...)
     * @param cells  die Plaetze 9 bis 44 mit Namen und Scheibenfarbe
     */
    void tick(String status, List<Cell> cells) {
        String text = status == null ? "" : status;
        // Das Ende der Runde: Die Scheiben wechseln die Farbe (die erste Farbe, die man sieht, ist nur der Anfang)
        String colour = firstPaneColour(cells);
        if (colour != null && !colour.equals(lastColour)) {
            if (lastColour != null) state = State.END;
            lastColour = colour;
        }
        switch (state) {
            case REMEMBER -> remember(text, cells);
            case END -> {
                if (!text.startsWith(TIMER_PREFIX)) {
                    if (text.equals(REMEMBER_TEXT)) {
                        // Die naechste Runde: das Muster der letzten vergessen und das neue lesen
                        numbers.clear();
                        nextSlot = 0;
                        state = State.REMEMBER;
                        remember(text, cells);
                    } else {
                        reset();
                    }
                }
            }
            default -> {
                // SHOW: Die Uhr laeuft; die Klicks fuehren den naechsten Platz weiter. Das Ende kommt mit dem Wechsel der Scheibenfarbe
            }
        }
    }

    private void remember(String text, List<Cell> cells) {
        if (text.equals(REMEMBER_TEXT)) {
            // Solange das Spiel die Zahlen zeigt, immer wieder lesen - die Zeile mit der 1 muss dabei sein, sonst sind noch nicht alle Plaetze angekommen
            Map<Integer, Integer> found = new TreeMap<>();
            int one = 0;
            for (Cell cell : cells) {
                Integer n = numberOf(cell.name());
                if (n == null) continue;
                found.put(cell.slot(), n);
                if (n == 1) one = cell.slot();
            }
            if (one != 0) {
                numbers.clear();
                numbers.putAll(found);
                nextSlot = one;
            }
        } else if (text.startsWith(TIMER_PREFIX) && !numbers.isEmpty()) {
            // Die Uhr laeuft, die Zahlen sind weg: Jetzt ist man dran
            state = State.SHOW;
        }
    }

    /** Der Platz, auf dem die Zahl stand; 0, wenn es sie nicht gibt */
    private int slotOf(int number) {
        for (Map.Entry<Integer, Integer> e : numbers.entrySet()) {
            if (e.getValue() == number) return e.getKey();
        }
        return 0;
    }

    /**
     * Ein Klick auf einen Platz. Gehoert er nicht zum Spielfeld (Rahmen unten, Anzeige) oder kennen wir das Muster nicht, ist er kein Fall fuer uns. Sonst: Ist man noch nicht dran
     * (die Uhr laeuft nicht) oder ist es nicht der Platz mit der naechsten Zahl, ist er falsch; der richtige rueckt zur naechsten Zahl vor.
     */
    Verdict onClick(int slot) {
        if (numbers.isEmpty() || slot < FIRST_CELL || slot > LAST_CELL) return Verdict.IGNORED;
        if (state != State.SHOW || slot != nextSlot) return Verdict.WRONG;
        Integer number = numbers.get(slot);
        nextSlot = number == null ? 0 : slotOf(number + 1);
        return Verdict.CORRECT;
    }
}
