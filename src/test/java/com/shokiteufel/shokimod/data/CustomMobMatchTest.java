package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The name rules of the custom mobs: the name of a name tag is prepared once ({@link CustomMob#haystack}) and then only compared per
 * rule ({@link CustomMob#matchesNormalized}). The result per rule is the same as with {@link CustomMob#matches}.
 */
class CustomMobMatchTest {

    /** The rule as it was in one piece before the split: prepare both sides, then search for whole words. */
    private static boolean matchesAlt(String pattern, String rawName) {
        String needle = CustomMob.normalize(pattern == null ? "" : pattern).toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return false;
        String hay = CustomMob.normalize(rawName).toLowerCase(Locale.ROOT);
        char first = needle.charAt(0);
        char last = needle.charAt(needle.length() - 1);
        int from = 0;
        while (true) {
            int at = hay.indexOf(needle, from);
            if (at < 0) return false;
            int end = at + needle.length();
            boolean startOk = at == 0 || !Character.isLetterOrDigit(first) || !Character.isLetterOrDigit(hay.charAt(at - 1));
            boolean endOk = end >= hay.length() || !Character.isLetterOrDigit(last) || !Character.isLetterOrDigit(hay.charAt(end));
            if (startOk && endOk) return true;
            from = at + 1;
        }
    }

    private static final String[] MUSTER = {
            "Rat", "rat", "Graveyard Zombie", "§cRat", " Rat ", "[Lv", "Zombie]", "(", "", "   ", "§a", null, "Lift Operator", "Operator",
            "Rat", "Rat​", "Old Wolf", "wolf", "100", "❤", "Sea  Walker", "Voidgloom Seraph", "ı", "İ",
    };

    private static final String[] NAMEN = {
            null, "", "Rat", "§8[§7Lv1§8] §cRat §a100§f/§a100§c❤", "Lift Operator", "[Lv5] Graveyard Zombie 100/100❤", "§c☠ §bOld Wolf §a15k§c❤",
            "RAT", "rats", "a rat!", "Brat", "Rat2", "2Rat", "Rat-King", " Rat ", "Sea Walker", "Sea   Walker 1.2M❤",
            "[Lv100] Zombie] x", "(boss)", "Voidgloom  Seraph", "§6§lVoidgloom Seraph IV", "wolfwolf wolf", "I", "i", "100/100", "§", "§§cRat",
            "Lift\tOperator", "  ",
    };

    @Test
    void jedeRegelSiehtAmAufbereitetenNamenDasselbeWieAmRohen() {
        for (String muster : MUSTER) {
            CustomMob regel = CustomMob.byName(muster, 0xFF5555);
            for (String name : NAMEN) {
                boolean alt = matchesAlt(muster, name);
                String hay = CustomMob.haystack(name);
                assertEquals(alt, regel.matchesNormalized(hay), "normalized: \"" + muster + "\" against \"" + name + "\"");
                assertEquals(alt, regel.matches(name), "raw: \"" + muster + "\" against \"" + name + "\"");
            }
        }
    }

    @Test
    void einAufbereiteterNameReichtFuerMehrereRegelnNacheinander() {
        CustomMob ratte = CustomMob.byName("Rat", 1);
        CustomMob zombie = CustomMob.byName("Graveyard Zombie", 2);
        CustomMob wolf = CustomMob.byName("old wolf", 3);
        String hay = CustomMob.haystack("§8[§7Lv5§8] §cGraveyard Zombie §a100§f/§a100§c❤");
        assertFalse(ratte.matchesNormalized(hay));
        assertTrue(zombie.matchesNormalized(hay));
        assertFalse(wolf.matchesNormalized(hay));
        // And once more in a different order: no rule changes what the next one sees
        assertFalse(wolf.matchesNormalized(hay));
        assertTrue(zombie.matchesNormalized(hay));
        assertFalse(ratte.matchesNormalized(hay));
    }

    @Test
    void ganzeWoerterNichtTeileDavon() {
        CustomMob ratte = CustomMob.byName("Rat", 1);
        assertTrue(ratte.matchesNormalized(CustomMob.haystack("[Lv1] Rat 100/100❤")));
        assertFalse(ratte.matchesNormalized(CustomMob.haystack("Lift Operator")));
        assertFalse(ratte.matches("Lift Operator"));
    }

    @Test
    void derAufbereiteteNameIstOhneCodesUndKlein() {
        assertEquals("[lv1] rat 100/100❤", CustomMob.haystack("§8[§7Lv1§8] §cRat §a100§f/§a100§c❤"));
        assertEquals("sea walker", CustomMob.haystack("  Sea  Walker "));
        assertEquals("", CustomMob.haystack(null));
        assertEquals("", CustomMob.haystack(""));
    }

    @Test
    void dasMusterFolgtEinerAenderungInDenEinstellungen() {
        CustomMob regel = CustomMob.byName("Rat", 1);
        String hay = CustomMob.haystack("Old Wolf 15k❤");
        assertFalse(regel.matchesNormalized(hay));
        regel.pattern = "Old Wolf";
        assertTrue(regel.matchesNormalized(hay));
        regel.pattern = "";
        assertFalse(regel.matchesNormalized(hay));
        regel.pattern = null;
        assertFalse(regel.matchesNormalized(hay));
        assertFalse(regel.matches("Old Wolf"));
    }

    @Test
    void brauchbarIstEineNamensregelMitMusterDasNachDemAufbereitenNichtLeerIst() {
        for (String muster : MUSTER) {
            CustomMob regel = CustomMob.byName(muster, 1);
            // The rule before: pattern != null && !normalize(pattern).isEmpty()
            boolean alt = muster != null && !CustomMob.normalize(muster).isEmpty();
            assertEquals(alt, regel.isUsable(), "\"" + muster + "\"");
            regel.enabled = false;
            assertFalse(regel.isUsable(), "disabled: \"" + muster + "\"");
        }
        CustomMob regel = CustomMob.byName("Rat", 1);
        assertTrue(regel.isUsable());
        regel.pattern = "§a";
        assertFalse(regel.isUsable());
        regel.pattern = "Wolf";
        assertTrue(regel.isUsable());
        // Rules by type do not ask about the pattern
        assertTrue(CustomMob.byType("entity.minecraft.zombie", "Zombie", false, "", 1).isUsable());
        assertFalse(CustomMob.byType("", "Zombie", false, "", 1).isUsable());
    }
}
