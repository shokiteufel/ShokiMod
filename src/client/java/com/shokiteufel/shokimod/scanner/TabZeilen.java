package com.shokiteufel.shokimod.scanner;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.TextColor;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/**
 * The cheap operations behind reading the tab list ({@link TabListScanner}).
 *
 * The list is read every tick, eighty lines long. What was recomputed per line or per comparison although it
 * is fixed (which code belongs to which color) or does not change during sorting (the team of an entry) is kept
 * here once. It changes nothing about the result: the same lines in the same order.
 */
final class TabZeilen {

    private TabZeilen() {
    }

    // ------------------------------------------------------------------ Color codes

    /**
     * Color -> code ("§c"), built once. Before, for every colored piece of a line a loop ran over all ChatFormatting,
     * which asked TextColor.fromLegacyFormat() every time. The order is the same as there: the first code with this color applies.
     */
    private static final Map<Integer, String> CODE_JE_FARBE = codesJeFarbe();

    private static Map<Integer, String> codesJeFarbe() {
        Map<Integer, String> codes = new HashMap<>();
        for (ChatFormatting f : ChatFormatting.values()) {
            // For non-colors (bold, italic) there is null; the code itself is in toString() ("§c")
            TextColor legacy = TextColor.fromLegacyFormat(f);
            if (legacy != null) codes.putIfAbsent(legacy.getValue(), f.toString());
        }
        return codes;
    }

    /** The color code for this color ("§c"), or null if it is none of the sixteen colors of the game. */
    static String farbcode(int rgb) {
        return CODE_JE_FARBE.get(rgb);
    }

    /**
     * The line without color and format codes: the same as the pattern {@code (?i)§[0-9A-FK-OR]}, replaced by nothing - only without
     * running the pattern per line and tick. Most lines without "§" come back unchanged.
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
                // The character after the "§" belongs to the code and cannot itself begin a new one
                i++;
                ab = i + 1;
            }
        }
        if (sb == null) return zeile;
        return sb.append(zeile, ab, laenge).toString();
    }

    /** 0-9, a-f, k-o and r, upper or lower case. */
    private static boolean istCode(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F')
                || (c >= 'k' && c <= 'o') || (c >= 'K' && c <= 'O') || c == 'r' || c == 'R';
    }

    // ------------------------------------------------------------------ Order

    /**
     * An entry with what the tab list is ordered by. The team is looked up once per entry instead of in every
     * comparison of the sort (with eighty entries about a thousand lookups per tick).
     */
    record Platz<T>(String team, String name, T eintrag) {
    }

    /** First the team name (Hypixel controls the order through it), then the profile name ignoring case. */
    private static final Comparator<Platz<?>> ORDNUNG = Comparator
            .comparing((Platz<?> p) -> p.team())
            .thenComparing(Platz::name, String.CASE_INSENSITIVE_ORDER);

    /** Orders the places like the tab list on the screen. Equal keys keep their order. */
    static void ordnen(Platz<?>[] plaetze) {
        Arrays.sort(plaetze, ORDNUNG);
    }
}
