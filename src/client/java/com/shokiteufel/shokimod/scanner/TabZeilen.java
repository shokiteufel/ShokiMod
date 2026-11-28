package com.shokiteufel.shokimod.scanner;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.TextColor;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/**
 * Die billigen Handgriffe hinter dem Lesen der Tab-Liste ({@link TabListScanner}).
 *
 * Die Liste wird jeden Tick gelesen, achtzig Zeilen lang. Was dabei je Zeile oder je Vergleich neu ausgerechnet wurde, obwohl es
 * feststeht (welcher Code zu welcher Farbe gehoert) oder sich waehrend des Sortierens nicht aendert (das Team eines Eintrags), steht
 * hier einmal. Am Ergebnis aendert das nichts: dieselben Zeilen in derselben Reihenfolge.
 */
final class TabZeilen {

    private TabZeilen() {
    }

    // ------------------------------------------------------------------ Farbcodes

    /**
     * Farbe -> Code ("§c"), einmal aufgebaut. Vorher lief je farbigem Stueck einer Zeile eine Schleife ueber alle ChatFormatting,
     * die jedes Mal TextColor.fromLegacyFormat() fragte. Die Reihenfolge ist dieselbe wie dort: der erste Code mit dieser Farbe gilt.
     */
    private static final Map<Integer, String> CODE_JE_FARBE = codesJeFarbe();

    private static Map<Integer, String> codesJeFarbe() {
        Map<Integer, String> codes = new HashMap<>();
        for (ChatFormatting f : ChatFormatting.values()) {
            // Fuer Nicht-Farben (fett, kursiv) gibt es null; der Code selbst steckt in toString() ("§c")
            TextColor legacy = TextColor.fromLegacyFormat(f);
            if (legacy != null) codes.putIfAbsent(legacy.getValue(), f.toString());
        }
        return codes;
    }

    /** Der Farbcode zu dieser Farbe ("§c"), oder null, wenn es keine der sechzehn Farben des Spiels ist. */
    static String farbcode(int rgb) {
        return CODE_JE_FARBE.get(rgb);
    }

    /**
     * Die Zeile ohne Farb- und Formatcodes: dasselbe wie das Muster {@code (?i)§[0-9A-FK-OR]}, durch nichts ersetzt - nur ohne das
     * Muster je Zeile und Tick anzuwerfen. Die meisten Zeilen ohne "§" kommen unveraendert zurueck.
     */
    static String ohneFarbcodes(String zeile) {
        int erster = zeile.indexOf('§');
        if (erster < 0) return zeile;
        int laenge = zeile.length();
        StringBuilder sb = null;
        int ab = 0;
        for (int i = erster; i < laenge - 1; i++) {
            if (zeile.charAt(i) == '§' && istCode(zeile.charAt(i + 1))) {
                if (sb == null) sb = new StringBuilder(laenge);
                sb.append(zeile, ab, i);
                // Das Zeichen hinter dem "§" gehoert zum Code und kann nicht selbst einen neuen beginnen
                i++;
                ab = i + 1;
            }
        }
        if (sb == null) return zeile;
        return sb.append(zeile, ab, laenge).toString();
    }

    /** 0-9, a-f, k-o und r, gross oder klein. */
    private static boolean istCode(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F')
                || (c >= 'k' && c <= 'o') || (c >= 'K' && c <= 'O') || c == 'r' || c == 'R';
    }

    // ------------------------------------------------------------------ Reihenfolge

    /**
     * Ein Eintrag mit dem, wonach die Tab-Liste geordnet wird. Das Team wird einmal je Eintrag nachgeschlagen statt in jedem
     * Vergleich des Sortierens (bei achtzig Eintraegen rund tausend Nachschlagen je Tick).
     */
    record Platz<T>(String team, String name, T eintrag) {
    }

    /** Erst der Team-Name (darueber steuert Hypixel die Reihenfolge), dann der Profilname ohne Gross-/Kleinschreibung. */
    private static final Comparator<Platz<?>> ORDNUNG = Comparator
            .comparing((Platz<?> p) -> p.team())
            .thenComparing(Platz::name, String.CASE_INSENSITIVE_ORDER);

    /** Ordnet die Plaetze wie die Tab-Liste auf dem Bildschirm. Gleiche Schluessel behalten ihre Reihenfolge. */
    static void ordnen(Platz<?>[] plaetze) {
        Arrays.sort(plaetze, ORDNUNG);
    }
}
