package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The remembered answers of the interface: same text, same answer, without a new object - and the tables stay bounded */
class TextCacheTest {

    @AfterEach
    void aufraeumen() {
        TextCache.leeren();
    }

    @Test
    void colourCodesAreTakenOutButFormattingStays() {
        assertEquals("Hello §lbold", TextCache.stripColours("§aHello §lbold"));
        assertEquals("plain", TextCache.stripColours("plain"));
        assertEquals("", TextCache.stripColours(null));
        assertEquals("a§", TextCache.stripColours("a§"));
    }

    @Test
    void theSameTextGivesTheSameAnswerObject() {
        String text = "§cRed §7grey";
        String erste = TextCache.ohneFarben(text);
        assertEquals("Red grey", erste);
        assertSame(erste, TextCache.ohneFarben(text), "the second time the same object comes back, not a new one");
        assertSame(erste, TextCache.ohneFarben(new String(text)), "also for an equal but different string");
    }

    @Test
    void aTextWithoutColourCodesComesBackAsItIs() {
        String text = "no codes here";
        assertSame(text, TextCache.ohneFarben(text));
    }

    @Test
    void aCellIsSplitOnceAndTheSplitIsShared() {
        char trenner = '\u0001';
        String zelle = "1,234" + trenner + "56%";
        String[] a = TextCache.zelle(zelle, trenner);
        assertEquals("1,234", a[0]);
        assertEquals("56%", a[1]);
        assertSame(a, TextCache.zelle(new String(zelle), trenner), "the same cell: the same parts");
    }

    @Test
    void aCellWithoutTheSeparatorHasNoParts() {
        assertNull(TextCache.zelle("no split", '\u0001'));
    }

    @Test
    void theTablesStayBounded() {
        for (int i = 0; i < TextCache.GRENZE * 3; i++) {
            TextCache.ohneFarben("§a" + i);
            TextCache.zelle("a\u0001" + i, '\u0001');
        }
        assertTrue(TextCache.groesse() <= TextCache.GRENZE * 2, "gemerkt: " + TextCache.groesse());
    }

    @Test
    void clearingForgetsEverything() {
        TextCache.ohneFarben("§aone");
        assertTrue(TextCache.groesse() > 0);
        TextCache.leeren();
        assertEquals(0, TextCache.groesse());
    }
}
