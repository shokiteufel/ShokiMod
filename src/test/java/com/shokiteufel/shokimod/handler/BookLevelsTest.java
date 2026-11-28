package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Book level: woher die Stufe eines Buches kommt - Kennung, Name oder Beschreibung - und wann es keine gibt */
class BookLevelsTest {

    // ------------------------------------------------------------------ aus der Kennung

    @Test
    void theLevelIsTheNumberAtTheEndOfTheIdOfABook() {
        assertEquals(5, BookLevels.levelOfId("ENCHANTMENT_SHARPNESS_5"));
        assertEquals(1, BookLevels.levelOfId("ENCHANTMENT_SUNSET_1"));
        assertEquals(10, BookLevels.levelOfId("ENCHANTMENT_EFFICIENCY_10"));
        assertEquals(5, BookLevels.levelOfId("ENCHANTMENT_ULTIMATE_WISE_5"), "auch ein Ultimate");
    }

    @Test
    void anIdThatIsNoBookOrHasNoLevelGivesNone() {
        assertEquals(0, BookLevels.levelOfId(null));
        assertEquals(0, BookLevels.levelOfId(""));
        assertEquals(0, BookLevels.levelOfId("ENCHANTED_BOOK"), "mehrere Verzauberungen: keine einzelne Stufe");
        assertEquals(0, BookLevels.levelOfId("ASPECT_OF_THE_END"));
        assertEquals(0, BookLevels.levelOfId("ENCHANTMENT_SHARPNESS_"), "keine Zahl am Ende");
        assertEquals(0, BookLevels.levelOfId("ENCHANTMENT_SHARPNESS_FIVE"));
        assertEquals(0, BookLevels.levelOfId("ENCHANTMENT_SHARPNESS_0"), "Stufe 0 gibt es nicht");
        assertEquals(0, BookLevels.levelOfId("ENCHANTMENT_SHARPNESS_123"), "dreistellig ist keine Stufe");
    }

    // ------------------------------------------------------------------ aus dem Namen

    @Test
    void theLevelIsTheLastWordOfTheNameRomanOrArabic() {
        assertEquals(5, BookLevels.levelOfName("Sunset V"));
        assertEquals(1, BookLevels.levelOfName("Sunset I"));
        assertEquals(7, BookLevels.levelOfName("Sharpness VII"));
        assertEquals(10, BookLevels.levelOfName("Efficiency X"));
        assertEquals(5, BookLevels.levelOfName("Sunset 5"), "so steht es in der Liste des Basars");
        assertEquals(9, BookLevels.levelOfName("Ultimate Wise IX"));
        assertEquals(5, BookLevels.levelOfName("  Sunset V  "), "Rand stoert nicht");
    }

    @Test
    void aNameWithoutALevelGivesNone() {
        assertEquals(0, BookLevels.levelOfName(null));
        assertEquals(0, BookLevels.levelOfName(""));
        assertEquals(0, BookLevels.levelOfName("Enchanted Book"));
        assertEquals(0, BookLevels.levelOfName("V"), "ein einziges Wort ist ein Name");
        assertEquals(0, BookLevels.levelOfName("Hyperion"));
        assertEquals(0, BookLevels.levelOfName("Aspect of the Void"), "Kleinbuchstaben und Woerter sind keine roemische Zahl");
        assertEquals(0, BookLevels.levelOfName("Sunset 0"));
        assertEquals(0, BookLevels.levelOfName("Sunset 123"));
        assertEquals(0, BookLevels.levelOfName("Mix MIX"), "kein sauber geschriebenes roemisches Zahlwort");
    }

    @Test
    void romanNumeralsAreReadStrictly() {
        assertEquals(1, BookLevels.romanValue("I"));
        assertEquals(2, BookLevels.romanValue("II"));
        assertEquals(3, BookLevels.romanValue("III"));
        assertEquals(4, BookLevels.romanValue("IV"));
        assertEquals(5, BookLevels.romanValue("V"));
        assertEquals(6, BookLevels.romanValue("VI"));
        assertEquals(8, BookLevels.romanValue("VIII"));
        assertEquals(9, BookLevels.romanValue("IX"));
        assertEquals(10, BookLevels.romanValue("X"));
        assertEquals(14, BookLevels.romanValue("XIV"));
        assertEquals(19, BookLevels.romanValue("XIX"));
        assertEquals(0, BookLevels.romanValue("IIII"));
        assertEquals(0, BookLevels.romanValue("VV"));
        assertEquals(0, BookLevels.romanValue("IC"));
        assertEquals(0, BookLevels.romanValue("v"), "nur Grossbuchstaben");
        assertEquals(0, BookLevels.romanValue(""));
        assertEquals(0, BookLevels.romanValue(null));
    }

    // ------------------------------------------------------------------ die Reihenfolge

    @Test
    void theIdComesFirstThenTheNameThenTheDescription() {
        assertEquals(5, BookLevels.levelOf("ENCHANTMENT_SHARPNESS_5", "Enchanted Book", () -> "Sharpness VII"), "die Kennung gilt vor allem");
        assertEquals(7, BookLevels.levelOf(null, "Sharpness VII", () -> "Sharpness V"), "ohne Kennung der Name");
        assertEquals(6, BookLevels.levelOf(null, "Enchanted Book", () -> "Sharpness VI"), "Name ohne Stufe: die Beschreibung");
        assertEquals(3, BookLevels.levelOf("SOMETHING", "Enchanted Book", () -> "Sunset 3"));
    }

    @Test
    void aBookWithSeveralEnchantmentsGetsNoNumber() {
        // Kennung ENCHANTED_BOOK: mehrere Verzauberungen, die erste Zeile waere nur eine von ihnen
        assertEquals(0, BookLevels.levelOf("ENCHANTED_BOOK", "Enchanted Book", () -> "Sharpness VII"));
    }

    @Test
    void nothingToSayGivesNone() {
        assertEquals(0, BookLevels.levelOf(null, "Enchanted Book", () -> null));
        assertEquals(0, BookLevels.levelOf(null, "Enchanted Book", () -> "Combinable in Anvil"));
        assertEquals(0, BookLevels.levelOf(null, null, () -> null));
    }

    @Test
    void theDescriptionIsOnlyReadWhenIdAndNameSayNothing() {
        // Die Beschreibung zu lesen kostet mehr: Sagt schon die Kennung oder der Name die Stufe, wird sie nicht gefragt
        AtomicInteger asked = new AtomicInteger();
        BookLevels.levelOf("ENCHANTMENT_SHARPNESS_5", "Enchanted Book", () -> {
            asked.incrementAndGet();
            return "x";
        });
        BookLevels.levelOf(null, "Sunset V", () -> {
            asked.incrementAndGet();
            return "x";
        });
        BookLevels.levelOf("ENCHANTED_BOOK", "Enchanted Book", () -> {
            asked.incrementAndGet();
            return "x";
        });
        assertEquals(0, asked.get());
        BookLevels.levelOf(null, "Enchanted Book", () -> {
            asked.incrementAndGet();
            return "x";
        });
        assertEquals(1, asked.get());
    }

    // ------------------------------------------------------------------ der Text

    @Test
    void theTextIsReadyForEveryLevelAndNullOutsideTheRange() {
        assertEquals("1", BookLevels.textOf(1));
        assertEquals("5", BookLevels.textOf(5));
        assertEquals("10", BookLevels.textOf(10));
        assertEquals("99", BookLevels.textOf(BookLevels.MAX_LEVEL));
        assertNull(BookLevels.textOf(0));
        assertNull(BookLevels.textOf(-1));
        assertNull(BookLevels.textOf(BookLevels.MAX_LEVEL + 1));
    }

    @Test
    void theSameTextObjectComesBackSoNothingIsBuiltWhileDrawing() {
        assertEquals(true, BookLevels.textOf(7) == BookLevels.textOf(7));
    }
}
