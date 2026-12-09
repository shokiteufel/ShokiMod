package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Die Schleifen liefern genau dasselbe wie die Muster, die sie ersetzen */
class TextCodesTest {

    private static final String LEGACY_REGEX = "(?i)§[0-9A-FK-OR]";
    private static final String ANY_REGEX = "§.";
    // Codes, Buchstaben außerhalb der Codes, Zeilenenden, Leerzeichen und ein Zeichen jenseits der Basisebene (Ersatzpaar)
    private static final String[] PIECES = {"§", "§", "§", "a", "K", "z", "0", "r", "R", "g", "x", "l", " ", "\n", "\r", "\u0085", " ", " ", "😀", "\uD83D"};

    @Test
    void knownTexts() {
        assertEquals("Visitor Shopping List:", TextCodes.strip("§7Visitor Shopping List:"));
        assertEquals("Total: 5", TextCodes.strip("§6§lTotal: §f5"));
        assertEquals("a§", TextCodes.strip("a§"));
        assertEquals("a", TextCodes.stripLegacy("§aa"));
        assertEquals("§gtext", TextCodes.stripLegacy("§gtext"));
    }

    @Test
    void aTextWithoutParagraphComesBackAsItIs() {
        String text = "Enchanted Brown Mushroom";

        assertSame(text, TextCodes.strip(text));
        assertSame(text, TextCodes.stripLegacy(text));
    }

    @Test
    void sameAsThePatternsOnRandomTexts() {
        Random random = new Random(20261209L);
        for (int run = 0; run < 40_000; run++) {
            StringBuilder text = new StringBuilder();
            int parts = random.nextInt(13);
            for (int i = 0; i < parts; i++) text.append(PIECES[random.nextInt(PIECES.length)]);
            String s = text.toString();

            assertEquals(s.replaceAll(ANY_REGEX, ""), TextCodes.strip(s), "strip: " + escaped(s));
            assertEquals(s.replaceAll(LEGACY_REGEX, ""), TextCodes.stripLegacy(s), "stripLegacy: " + escaped(s));
        }
    }

    private static String escaped(String s) {
        StringBuilder out = new StringBuilder();
        for (char c : s.toCharArray()) out.append(c < 0x20 || c > 0x7e ? String.format("\\u%04x", (int) c) : String.valueOf(c));
        return out.toString();
    }
}
