package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.SearchOverlayRules.Place;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Inventory > Quick search: die Regeln fuer die Knoepfe ueber dem Fenster des Basars und des Auktionshauses - rein, ohne Minecraft-Typen.
 *
 * <p>Wunsch des Users (5.12.): "ueber dem Fenster bis zu 6 Buttons, die man sich selber beschriften kann, um schnell zu suchen - mit Vervollstaendigung wie bei der neuen Item-Suche -
 * und der Button soll das Icon des Items uebernehmen"; ein leerer Platz zeigt ein "+". Je Ort (Basar, Auktionshaus) eine eigene Liste mit hoechstens {@link #MAX_BUTTONS} Namen:
 * Ein Name, der im Basar steht, gibt es im Auktionshaus nicht.
 *
 * <p>Die Liste hat keine Luecken: Zuerst kommen die Knoepfe mit Namen, dahinter - solange Platz ist - ein "+" zum Hinzufuegen ({@link #shown}). Loescht man einen, rueckt der Rest auf.
 */
public final class QuickSearchRules {

    /** So viele Knoepfe hat ein Ort hoechstens */
    public static final int MAX_BUTTONS = 6;
    /** Laenger ist kein Name, den man hier speichert; die Grenze schuetzt den Befehl, der daraus wird */
    public static final int MAX_NAME = 40;
    /** Kantenlaenge eines Knopfes in GUI-Punkten (so gross wie ein Platz im Fenster) */
    public static final int SIZE = 18;
    /** Abstand zwischen zwei Knoepfen */
    public static final int GAP = 2;

    /** Zwischen den Knoepfen und der Oberkante des Fensters */
    static final int GAP_ABOVE = 2;
    /** Zwischen der Spalte der Knoepfe und der linken Kante des Fensters (wenn ueber dem Fenster kein Platz ist) */
    static final int GAP_SIDE = 4;
    /** So nah kommt ein Knopf dem Rand des Bildschirms */
    static final int MARGIN = 2;

    /** Die linke obere Ecke eines Knopfes auf dem Bildschirm */
    public record Spot(int x, int y) {
    }

    private QuickSearchRules() {
    }

    // ------------------------------------------------------------------ Namen

    /** Ein Name, wie er gespeichert und gesucht wird: ohne Farbcodes, ohne Steuerzeichen, Leerraum auf ein Leerzeichen, nicht laenger als {@link #MAX_NAME}; "" fuer nichts */
    public static String cleanName(String name) {
        if (name == null) return "";
        String text = name.replaceAll("§.", "").replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
        if (text.length() > MAX_NAME) text = text.substring(0, MAX_NAME).trim();
        return text;
    }

    private static boolean contains(List<String> names, String clean) {
        for (String name : names) if (name.equalsIgnoreCase(clean)) return true;
        return false;
    }

    /** Die Liste, wie sie sein darf: gesaeubert, ohne leere und ohne Doppelte (Gross und Klein egal, die erste Schreibweise gilt), hoechstens {@link #MAX_BUTTONS}; eine neue Liste, nie null */
    public static List<String> normalize(List<String> names) {
        List<String> out = new ArrayList<>();
        if (names == null) return out;
        for (String name : names) {
            String clean = cleanName(name);
            if (clean.isEmpty() || contains(out, clean)) continue;
            out.add(clean);
            if (out.size() >= MAX_BUTTONS) break;
        }
        return out;
    }

    /** Einen Namen hinten anfuegen. Ein leerer Name, ein schon vorhandener und eine volle Liste aendern nichts */
    public static List<String> add(List<String> names, String name) {
        List<String> list = normalize(names);
        String clean = cleanName(name);
        if (clean.isEmpty() || list.size() >= MAX_BUTTONS || contains(list, clean)) return list;
        list.add(clean);
        return list;
    }

    /**
     * Den Namen an dieser Stelle ersetzen. Ein leerer Name loescht den Knopf; ein Name, den ein anderer Knopf schon traegt, aendert nichts; eine Stelle ausserhalb der Liste auch nicht.
     */
    public static List<String> replace(List<String> names, int index, String name) {
        List<String> list = normalize(names);
        if (index < 0 || index >= list.size()) return list;
        String clean = cleanName(name);
        if (clean.isEmpty()) {
            list.remove(index);
            return list;
        }
        for (int i = 0; i < list.size(); i++) {
            if (i != index && list.get(i).equalsIgnoreCase(clean)) return list;
        }
        list.set(index, clean);
        return list;
    }

    /** Den Knopf an dieser Stelle loeschen; die dahinter ruecken auf. Eine Stelle ausserhalb der Liste aendert nichts */
    public static List<String> remove(List<String> names, int index) {
        List<String> list = normalize(names);
        if (index >= 0 && index < list.size()) list.remove(index);
        return list;
    }

    /** Wie viele Knoepfe zu sehen sind: die mit Namen und ein "+" dahinter, solange noch Platz ist */
    public static int shown(int filled) {
        return Math.min(MAX_BUTTONS, Math.max(0, filled) + 1);
    }

    // ------------------------------------------------------------------ Suche

    /** Der Befehl (ohne Schraegstrich) zu einem Namen: {@code bz <Name>} im Basar, {@code ahs <Name>} im Auktionshaus; null, wo kein Name da ist */
    public static String commandFor(Place place, String name) {
        String clean = cleanName(name);
        if (clean.isEmpty() || place == null) return null;
        return (place == Place.BAZAAR ? "bz " : "ahs ") + clean;
    }

    /** Der Buchstabe auf einem Knopf, dessen Gegenstand die Liste nicht kennt: der erste Buchstabe oder die erste Ziffer, gross; "?" wo es keinen gibt */
    public static String letterOf(String name) {
        String clean = cleanName(name);
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if (Character.isLetterOrDigit(c)) return String.valueOf(c).toUpperCase(Locale.ROOT);
        }
        return "?";
    }

    // ------------------------------------------------------------------ Lage

    /**
     * Wo die Knoepfe stehen: in einer Reihe ueber dem Fenster, mit dessen linker Kante buendig - so bleibt jeder Knopf an seinem Platz, auch wenn einer dazukommt. Ist ueber dem
     * Fenster kein Platz (der Bildschirm ist zu klein oder die GUI zu gross), stehen sie in einer Spalte links neben dem Fenster, mit seiner Oberkante.
     *
     * @param leftPos      linke Kante des Fensters
     * @param topPos       obere Kante des Fensters
     * @param screenWidth  Breite des Bildschirms in GUI-Punkten
     * @param screenHeight Hoehe des Bildschirms in GUI-Punkten
     * @param count        wie viele Knoepfe ({@link #shown})
     * @return die Ecken der Knoepfe, der erste zuerst; leer bei {@code count <= 0}
     */
    public static List<Spot> layout(int leftPos, int topPos, int screenWidth, int screenHeight, int count) {
        List<Spot> spots = new ArrayList<>();
        if (count <= 0) return spots;
        int length = count * SIZE + (count - 1) * GAP;
        if (topPos >= SIZE + GAP_ABOVE + MARGIN) {
            int x = Math.max(MARGIN, Math.min(leftPos, screenWidth - length - MARGIN));
            int y = topPos - GAP_ABOVE - SIZE;
            for (int i = 0; i < count; i++) spots.add(new Spot(x + i * (SIZE + GAP), y));
        } else {
            int x = Math.max(MARGIN, leftPos - GAP_SIDE - SIZE);
            int y = Math.max(MARGIN, Math.min(topPos, screenHeight - length - MARGIN));
            for (int i = 0; i < count; i++) spots.add(new Spot(x, y + i * (SIZE + GAP)));
        }
        return spots;
    }
}
