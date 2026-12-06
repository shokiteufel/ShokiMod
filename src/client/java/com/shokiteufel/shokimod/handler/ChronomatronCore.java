package com.shokiteufel.shokimod.handler;

import java.util.ArrayList;
import java.util.List;

/**
 * Der Zustandsautomat des Chronomatron (Experimentation Table; Idee und Regeln von Skyblocker, ChronomatronSolver). Das Spiel zeigt eine Folge von Farben, jede Runde eine
 * mehr; man muss sie in derselben Reihenfolge anklicken. Der Automat merkt sich die Farben, waehrend sie aufleuchten, und weiss danach, welche als naechste kommt - und ob ein
 * Klick der richtige ist.
 *
 * <p>Vier Zustaende: {@code REMEMBER} (das Spiel zeigt die Folge; ein Platz der mittleren Reihe leuchtet - mit Glanz), {@code WAIT} (die neue Farbe ist gemerkt, das Spiel
 * wartet auf die Uhr), {@code SHOW} (die Uhr laeuft: Man ist dran), {@code END} (alle Farben angeklickt; die Runde ist vorbei).
 *
 * <p>Rein und ohne Spiel pruefbar: Er bekommt nur Platznummern, Farbnamen, ob ein Stueck glaenzt, und Namen. Die Farbe eines Stuecks ergibt sich aus seinem Namen im
 * Register ("red_terracotta" leuchtet auf, "red_stained_glass" klickt man - beides ist "red").
 */
final class ChronomatronCore {

    enum State {
        REMEMBER, WAIT, SHOW, END
    }

    /** Was ein Klick bedeutet: nicht dran (ignoriert), der richtige oder ein falscher */
    enum Verdict {
        IGNORED, CORRECT, WRONG
    }

    /** Die Plaetze, auf die es ankommt: ab 17 bis 25 (eine Reihe) oder 34 (zwei Reihen), und die Anzeige in Platz 49 (Uhr, "Remember the pattern!") */
    static final int FIRST_SLOT = 17;
    static final int LAST_SLOT_SINGLE_ROW = 25;
    static final int LAST_SLOT_TWO_ROWS = 34;
    static final int STATUS_SLOT = 49;

    private State state = State.REMEMBER;
    /** Die Farben der Folge, der Reihe nach */
    private final List<String> colours = new ArrayList<>();
    /** Wie viele Farben in dieser Runde schon gezeigt wurden (die bekannten werden nur gezaehlt, die neue haengt sich an) */
    private int chainLength = 0;
    /** Der Platz, der gerade leuchtet (0: keiner) - das Ende des Leuchtens wird daran erkannt */
    private int currentSlot = 0;
    /** Die naechste Farbe der Folge, die man anklicken muss */
    private int ordinal = 0;
    private boolean singleRow = false;

    State state() {
        return state;
    }

    List<String> colours() {
        return colours;
    }

    int ordinal() {
        return ordinal;
    }

    /** Ein neues Fenster: alles vergessen; die ersten drei Stufen haben eine Reihe, die zwei hoechsten zwei */
    void start(boolean singleRow) {
        reset();
        this.singleRow = singleRow;
    }

    /** Alles vergessen (Ende des Spiels, anderes Fenster) */
    void reset() {
        state = State.REMEMBER;
        colours.clear();
        chainLength = 0;
        currentSlot = 0;
        ordinal = 0;
    }

    /** Die Farbe zu einem Stueck aus seinem Namen im Register; null, wenn es keine der beiden Sorten ist (Terrakotta, gefaerbtes Glas) */
    static String colourOf(String itemPath) {
        if (itemPath == null) return null;
        String colour = null;
        if (itemPath.endsWith("_stained_glass")) {
            colour = itemPath.substring(0, itemPath.length() - "_stained_glass".length());
        } else if (itemPath.endsWith("_terracotta") && !itemPath.endsWith("_glazed_terracotta")) {
            colour = itemPath.substring(0, itemPath.length() - "_terracotta".length());
        }
        return colour == null || colour.isEmpty() ? null : colour;
    }

    /** Hat die Stufe im Titel eine Reihe? Der Titel heisst "Chronomatron (High)" usw.; High, Grand und Supreme haben eine */
    static boolean singleRowTitle(String title) {
        return title != null && (title.endsWith("(High)") || title.endsWith("(Grand)") || title.endsWith("(Supreme)"));
    }

    /**
     * Ein Platz des Fensters hat sich geaendert (oder kam neu).
     *
     * @param slotId nummer des Platzes
     * @param colour die Farbe des Stuecks darin, oder null
     * @param foil   ob das Stueck glaenzt (so leuchtet im Spiel die Farbe auf, die gezeigt wird)
     * @param name   der Name des Stuecks ohne Farbcodes (fuer die Anzeige in Platz 49)
     */
    void onSlot(int slotId, String colour, boolean foil, String name) {
        if (slotId < FIRST_SLOT || (slotId > (singleRow ? LAST_SLOT_SINGLE_ROW : LAST_SLOT_TWO_ROWS) && slotId != STATUS_SLOT)) return;
        String text = name == null ? "" : name;
        switch (state) {
            case REMEMBER -> {
                if (slotId == STATUS_SLOT) return;
                if (currentSlot == 0) {
                    // Es leuchtet gerade nichts: Glaenzt jetzt ein Platz, ist das die naechste Farbe der Folge
                    if (foil && colour != null) {
                        if (colours.size() <= chainLength) {
                            // Eine Farbe mehr als beim letzten Mal: die neue. Danach wartet das Spiel auf die Uhr
                            colours.add(colour);
                            state = State.WAIT;
                        } else {
                            // Eine bekannte Farbe wird noch einmal gezeigt
                            chainLength++;
                        }
                        currentSlot = slotId;
                    }
                } else if (currentSlot == slotId && !foil) {
                    // Das Leuchten ist vorbei
                    currentSlot = 0;
                }
            }
            case WAIT -> {
                if (slotId == STATUS_SLOT && text.startsWith("Timer: ")) state = State.SHOW;
            }
            case END -> {
                if (slotId == STATUS_SLOT && !text.startsWith("Timer: ")) {
                    if (text.equals("Remember the pattern!")) {
                        // Die naechste Runde: dieselbe Folge, eine Farbe mehr. Der Platz vom letzten Leuchten gilt nicht mehr (Abweichung von Skyblocker: Dort bleibt er stehen
                        // und die erste Farbe der neuen Runde geht verloren, wenn der alte Platz nicht noch einmal gemeldet wird)
                        chainLength = 0;
                        ordinal = 0;
                        currentSlot = 0;
                        state = State.REMEMBER;
                    } else {
                        reset();
                    }
                }
            }
            default -> {
                // SHOW: Die Uhr laeuft; es kommt nichts, was die Folge aendert. Das Ende kommt mit dem letzten richtigen Klick
            }
        }
    }

    /** Die Farbe, die man als naechste anklicken muss; null, wenn man nicht dran ist */
    String nextColour() {
        return state == State.SHOW && ordinal < colours.size() ? colours.get(ordinal) : null;
    }

    /**
     * Ein Klick auf einen Platz. Nur wenn man dran ist (SHOW) zaehlt er: Ist es die erwartete Farbe, rueckt die Folge vor (nach der letzten ist die Runde zu Ende), sonst
     * ist er falsch und aendert nichts.
     *
     * @param clickedColour die Farbe des angeklickten Stuecks oder null (zum Beispiel eine Rahmenscheibe)
     */
    Verdict onClick(String clickedColour) {
        if (state != State.SHOW || ordinal >= colours.size()) return Verdict.IGNORED;
        if (clickedColour != null && clickedColour.equals(colours.get(ordinal))) {
            if (++ordinal >= colours.size()) state = State.END;
            return Verdict.CORRECT;
        }
        return Verdict.WRONG;
    }
}
