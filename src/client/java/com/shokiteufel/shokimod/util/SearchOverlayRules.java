package com.shokiteufel.shokimod.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Inventory > Search overlay: die Regeln, rein (keine Minecraft-Typen) - welches Schild ein Suchschild ist, wo es aufging, was vorgeschlagen wird, wie der Text auf die zwei Zeilen
 * des Schildes kommt und wie der Verlauf gefuehrt wird.
 *
 * <p>Herkunft der Idee: Skyblocker (LGPL-3.0, {@code SearchOverManager}, {@code LocalPlayerMixin}, am Klon gelesen, Stand 23.11.2026). Von dort stammen die Kennzeichen und
 * die Grenzen: Das Suchschild von Hypixel hat in der vierten Zeile "Enter query", die ersten beiden Zeilen nimmt die Eingabe (je bis zu fuenfzehn Zeichen); wo es aufging, sagt
 * der Titel des Fensters dahinter ("Auction", "Cosmetics", "Bazaar"). Die Umsetzung ist eigene Arbeit.
 */
public final class SearchOverlayRules {

    /** Wo gesucht wird */
    public enum Place {
        AUCTION,
        BAZAAR
    }

    /** Die Eingabe fuellt zwei Zeilen zu je so vielen Zeichen */
    public static final int SIGN_LINE = 15;
    /** So lang darf die Suche sein: zwei Zeilen des Schildes */
    public static final int MAX_SEARCH = 30;

    private static final String QUERY_PROMPT = "enter query";

    private SearchOverlayRules() {
    }

    /** Ist das ein Suchschild von SkyBlock? {@code lines} sind die vier Zeilen des Schildes; die vierte traegt "Enter query" */
    public static boolean isSearchSign(String[] lines) {
        if (lines == null || lines.length < 4 || lines[3] == null) return false;
        return QUERY_PROMPT.equalsIgnoreCase(lines[3].trim());
    }

    /**
     * Wo wurde das Schild aufgemacht - und soll das Overlay es uebernehmen?
     *
     * @param title    der Titel des Fensters hinter dem Schild (Basar, Auktionshaus ...)
     * @param bazaar   Einstellung "Enable for Bazaar"
     * @param auction  Einstellung "Enable for Auction House"
     * @param cosmetic Einstellung "Enable for Ironman Cosmetics Auction House"
     * @return der Ort, oder null, wenn das Schild unberuehrt bleibt
     */
    public static Place placeFor(String title, boolean bazaar, boolean auction, boolean cosmetic) {
        if (title == null) return null;
        if (auction && title.contains("Auction") || cosmetic && title.contains("Cosmetics")) return Place.AUCTION;
        if (bazaar && title.contains("Bazaar")) return Place.BAZAAR;
        return null;
    }

    /**
     * Die Vorschlaege zur Eingabe: Namen, in denen sie vorkommt (Gross und Klein egal) - erst die, die damit beginnen, dann die, in denen ein Wort damit beginnt, dann der Rest;
     * innerhalb einer Gruppe bleibt die Reihenfolge der Liste (die ist alphabetisch).
     *
     * @param names die Namen, alphabetisch
     * @param max   so viele hoechstens; 0 oder weniger: keine
     */
    public static List<String> suggestions(Collection<String> names, String search, int max) {
        if (names == null || search == null || max <= 0) return List.of();
        String needle = search.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return List.of();
        List<String> prefix = new ArrayList<>();
        List<String> word = new ArrayList<>();
        List<String> inside = new ArrayList<>();
        for (String name : names) {
            if (name == null) continue;
            String lower = name.toLowerCase(Locale.ROOT);
            int at = lower.indexOf(needle);
            if (at < 0) continue;
            if (at == 0) prefix.add(name);
            else if (lower.charAt(at - 1) == ' ') word.add(name);
            else inside.add(name);
        }
        List<String> out = new ArrayList<>(Math.min(max, prefix.size() + word.size() + inside.size()));
        for (List<String> group : List.of(prefix, word, inside)) {
            for (String name : group) {
                if (out.size() >= max) return out;
                out.add(name);
            }
        }
        return out;
    }

    /**
     * Die Suche auf die zwei Eingabezeilen des Schildes: bis fuenfzehn Zeichen in die erste, sonst am letzten Leerzeichen davor getrennt - nie mitten im Wort. Ein Wort ohne
     * Leerzeichen, das laenger ist, wird nach fuenfzehn Zeichen abgeschnitten. Was in die zweite Zeile nicht passt, entfaellt.
     *
     * @return zwei Zeilen: die erste und die zweite (leer, wenn eine reicht)
     */
    public static String[] splitForSign(String search) {
        String s = search == null ? "" : search;
        if (s.length() <= SIGN_LINE) return new String[] {s, ""};
        int index = s.lastIndexOf(' ', SIGN_LINE);
        if (index == -1) return new String[] {s.substring(0, SIGN_LINE), ""};
        return new String[] {s.substring(0, index), s.substring(index + 1, Math.min(index + SIGN_LINE + 1, s.length())).trim()};
    }

    /**
     * Die Suche, wie sie auf das Schild geschickt wird. Beginnt sie mit "null", setzt Skyblocker sie in Anfuehrungszeichen (sein Kommentar: die Suche gehe nicht, wenn die Eingabe
     * vom Schild "null" enthalte - gemeint sind Gegenstaende wie "Null Ovoid"); hier ebenso, am Spiel ungeprueft.
     */
    public static String forSign(String search) {
        String s = search == null ? "" : search.trim();
        return s.toLowerCase(Locale.ROOT).startsWith("null") ? "\"" + s + "\"" : s;
    }

    /**
     * Die Eingabe, die ein Schild schon traegt: die ersten beiden Zeilen, mit einem Leerzeichen dazwischen (Einstellung "Keep previous searches").
     */
    public static String previousSearch(String first, String second) {
        String a = first == null ? "" : first;
        String b = second == null ? "" : second;
        if (b.isEmpty()) return a;
        return a.endsWith(" ") ? a + b : a + " " + b;
    }

    /**
     * Der Verlauf nach einer Suche: die neue vorn (steht sie schon drin, rueckt sie nach vorn, statt doppelt zu stehen), nicht laenger als {@code length}. Gibt eine neue Liste
     * zurueck; die alte bleibt, wie sie ist. Eine leere Suche aendert nichts.
     */
    public static List<String> addToHistory(List<String> history, String search, int length) {
        List<String> out = new ArrayList<>();
        if (history != null) out.addAll(history);
        if (search == null || search.isBlank()) return trim(out, length);
        out.remove(search);
        out.add(0, search);
        return trim(out, length);
    }

    private static List<String> trim(List<String> list, int length) {
        int keep = Math.max(0, length);
        return list.size() > keep ? new ArrayList<>(list.subList(0, keep)) : list;
    }
}
