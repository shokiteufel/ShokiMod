package com.shokiteufel.shokimod.util;

/**
 * Farb- und Formatcodes ("§a", "§l") aus einem Text nehmen, ohne ein Muster je Aufruf zu bauen.
 *
 * <p>{@code String.replaceAll} übersetzt sein Muster bei jedem Aufruf neu. Fenstertitel, Seitenleistenzeilen und Beschreibungszeilen werden aber in jedem Tick
 * gesäubert, von bis zu zehn Handlern je Tick (Prüfung der Tick-Handler, 09.12.2026). Die Schleifen hier liefern genau dasselbe wie die Muster, die sie ersetzen
 * (der Test vergleicht sie an Zufallstexten), und geben einen Text ohne "§" unverändert zurück - ohne etwas anzulegen.
 */
public final class TextCodes {

    private TextCodes() {
    }

    /**
     * Dasselbe wie {@code text.replaceAll("§.", "")}: jedes "§" samt dem Zeichen dahinter, gleich welchem (außer einem Zeilenende, auf das der Punkt eines Musters
     * nicht passt). Wie das Muster zählt ein Zeichen jenseits der Basisebene (ein Ersatzpaar) als ein Zeichen. Ein "§" am Ende bleibt stehen.
     */
    public static String strip(String text) {
        int first = text.indexOf('§');
        if (first < 0) return text;
        int length = text.length();
        StringBuilder out = null;
        int from = 0;
        for (int i = first; i < length - 1; i++) {
            if (text.charAt(i) != '§') continue;
            char next = text.charAt(i + 1);
            if (isLineEnd(next)) continue;
            int skip = Character.isHighSurrogate(next) && i + 2 < length && Character.isLowSurrogate(text.charAt(i + 2)) ? 2 : 1;
            if (out == null) out = new StringBuilder(length);
            out.append(text, from, i);
            i += skip;
            from = i + 1;
        }
        return out == null ? text : out.append(text, from, length).toString();
    }

    /**
     * Dasselbe wie {@code text.replaceAll("(?i)§[0-9A-FK-OR]", "")}: nur echte Farb- und Formatcodes (0-9, a-f, k-o, r, groß oder klein), jeder andere
     * Buchstabe hinter einem "§" bleibt.
     */
    public static String stripLegacy(String text) {
        int first = text.indexOf('§');
        if (first < 0) return text;
        int length = text.length();
        StringBuilder out = null;
        int from = 0;
        for (int i = first; i < length - 1; i++) {
            if (text.charAt(i) == '§' && isLegacyCode(text.charAt(i + 1))) {
                if (out == null) out = new StringBuilder(length);
                out.append(text, from, i);
                // Das Zeichen hinter dem "§" gehört zum Code und kann nicht selbst einen neuen beginnen
                i++;
                from = i + 1;
            }
        }
        return out == null ? text : out.append(text, from, length).toString();
    }

    /** 0-9, a-f, k-o und r, groß oder klein */
    private static boolean isLegacyCode(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F')
                || (c >= 'k' && c <= 'o') || (c >= 'K' && c <= 'O') || c == 'r' || c == 'R';
    }

    /** Worauf der Punkt eines Musters nicht passt: Zeilenenden */
    private static boolean isLineEnd(char c) {
        return c == '\n' || c == '\r' || c == '\u0085' || c == ' ' || c == ' ';
    }
}
