package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Book level: where a book's level comes from - ID, name or description - and when there is none */
class BookLevelsTest {

    // ------------------------------------------------------------------ from the ID

    @Test
    void theLevelIsTheNumberAtTheEndOfTheIdOfABook() {
        assertEquals(5, BookLevels.levelOfId("ENCHANTMENT_SHARPNESS_5"));
        assertEquals(1, BookLevels.levelOfId("ENCHANTMENT_SUNSET_1"));
        assertEquals(10, BookLevels.levelOfId("ENCHANTMENT_EFFICIENCY_10"));
        assertEquals(5, BookLevels.levelOfId("ENCHANTMENT_ULTIMATE_WISE_5"), "an Ultimate too");
    }

    @Test
    void anIdThatIsNoBookOrHasNoLevelGivesNone() {
        assertEquals(0, BookLevels.levelOfId(null));
        assertEquals(0, BookLevels.levelOfId(""));
        assertEquals(0, BookLevels.levelOfId("ENCHANTED_BOOK"), "several enchantments: no single level");
        assertEquals(0, BookLevels.levelOfId("ASPECT_OF_THE_END"));
        assertEquals(0, BookLevels.levelOfId("ENCHANTMENT_SHARPNESS_"), "no number at the end");
        assertEquals(0, BookLevels.levelOfId("ENCHANTMENT_SHARPNESS_FIVE"));
        assertEquals(0, BookLevels.levelOfId("ENCHANTMENT_SHARPNESS_0"), "level 0 does not exist");
        assertEquals(0, BookLevels.levelOfId("ENCHANTMENT_SHARPNESS_123"), "three digits is not a level");
    }

    // ------------------------------------------------------------------ from the name

    @Test
    void theLevelIsTheLastWordOfTheNameRomanOrArabic() {
        assertEquals(5, BookLevels.levelOfName("Sunset V"));
        assertEquals(1, BookLevels.levelOfName("Sunset I"));
        assertEquals(7, BookLevels.levelOfName("Sharpness VII"));
        assertEquals(10, BookLevels.levelOfName("Efficiency X"));
        assertEquals(5, BookLevels.levelOfName("Sunset 5"), "this is how it appears in the Bazaar list");
        assertEquals(9, BookLevels.levelOfName("Ultimate Wise IX"));
        assertEquals(5, BookLevels.levelOfName("  Sunset V  "), "padding does not matter");
    }

    @Test
    void aNameWithoutALevelGivesNone() {
        assertEquals(0, BookLevels.levelOfName(null));
        assertEquals(0, BookLevels.levelOfName(""));
        assertEquals(0, BookLevels.levelOfName("Enchanted Book"));
        assertEquals(0, BookLevels.levelOfName("V"), "a single word is a name");
        assertEquals(0, BookLevels.levelOfName("Hyperion"));
        assertEquals(0, BookLevels.levelOfName("Aspect of the Void"), "lowercase letters and words are not a Roman numeral");
        assertEquals(0, BookLevels.levelOfName("Sunset 0"));
        assertEquals(0, BookLevels.levelOfName("Sunset 123"));
        assertEquals(0, BookLevels.levelOfName("Mix MIX"), "not a cleanly written Roman numeral");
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
        assertEquals(0, BookLevels.romanValue("v"), "uppercase letters only");
        assertEquals(0, BookLevels.romanValue(""));
        assertEquals(0, BookLevels.romanValue(null));
    }

    // ------------------------------------------------------------------ the order

    @Test
    void theIdComesFirstThenTheNameThenTheDescription() {
        assertEquals(5, BookLevels.levelOf("ENCHANTMENT_SHARPNESS_5", "Enchanted Book", () -> "Sharpness VII"), "the ID takes precedence over everything");
        assertEquals(7, BookLevels.levelOf(null, "Sharpness VII", () -> "Sharpness V"), "without an ID the name");
        assertEquals(6, BookLevels.levelOf(null, "Enchanted Book", () -> "Sharpness VI"), "name without a level: the description");
        assertEquals(3, BookLevels.levelOf("SOMETHING", "Enchanted Book", () -> "Sunset 3"));
    }

    @Test
    void aBookWithSeveralEnchantmentsGetsNoNumber() {
        // ID ENCHANTED_BOOK: several enchantments, the first line would be only one of them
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
        // Reading the description costs more: if the ID or the name already states the level, it is not asked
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

    // ------------------------------------------------------------------ the text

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
