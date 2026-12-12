package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Gemstones in sacks and lists (2.9.14, user request about Sack value in a gemstone sack: "have everything calculated in Fine Gemstones so that the value is right"): Rough and Flawed
 * are traded too thinly on the Bazaar, their value comes from the Fine price - 6,400 Rough or 80 Flawed are one Fine.
 */
class ItemValueGemTest {

    @Test
    void aRoughGemIsASixThousandFourHundredthOfAFine() {
        assertEquals(4.4, ItemValue.gemPerUnit("ROUGH_SAPPHIRE_GEM", 28_160.0), 1e-9);
        assertEquals(1.0, ItemValue.gemPerUnit("ROUGH_RUBY_GEM", 6_400.0), 1e-9);
    }

    @Test
    void aFlawedGemIsAnEightiethOfAFine() {
        assertEquals(352.0, ItemValue.gemPerUnit("FLAWED_SAPPHIRE_GEM", 28_160.0), 1e-9);
        assertEquals(1.0, ItemValue.gemPerUnit("FLAWED_JADE_GEM", 80.0), 1e-9);
    }

    @Test
    void everyGemstoneOfTheSackIsRecognised() {
        // The twelve gemstones that are in a gemstone sack
        for (String gem : new String[] {"RUBY", "AMBER", "AMETHYST", "JADE", "SAPPHIRE", "TOPAZ", "JASPER", "OPAL", "AQUAMARINE", "CITRINE", "ONYX", "PERIDOT"}) {
            assertEquals(1.0, ItemValue.gemPerUnit("ROUGH_" + gem + "_GEM", 6_400.0), 1e-9, gem);
        }
    }

    @Test
    void aFineGemKeepsItsOwnPrice() {
        assertEquals(-1.0, ItemValue.gemPerUnit("FINE_SAPPHIRE_GEM", 28_160.0), "Fine has its own rate, no divisor");
        assertEquals(-1.0, ItemValue.gemPerUnit("FLAWLESS_SAPPHIRE_GEM", 28_160.0));
        assertEquals(-1.0, ItemValue.gemPerUnit("PERFECT_SAPPHIRE_GEM", 28_160.0));
    }

    @Test
    void whatIsNoGemIsLeftAlone() {
        assertEquals(-1.0, ItemValue.gemPerUnit(null, 1_000.0));
        assertEquals(-1.0, ItemValue.gemPerUnit("", 1_000.0));
        assertEquals(-1.0, ItemValue.gemPerUnit("ENCHANTED_COAL", 1_000.0));
        assertEquals(-1.0, ItemValue.gemPerUnit("ROUGH_GEM", 1_000.0), "without the name of the gemstone");
        assertEquals(-1.0, ItemValue.gemPerUnit("rough_ruby_gem", 1_000.0), "the ID is written in uppercase");
        assertEquals(-1.0, ItemValue.gemPerUnit("ROUGH_RUBY_GEM;1", 1_000.0));
    }

    @Test
    void withoutAFinePriceThereIsNothingToDivide() {
        assertEquals(-1.0, ItemValue.gemPerUnit("ROUGH_SAPPHIRE_GEM", 0.0));
        assertEquals(-1.0, ItemValue.gemPerUnit("ROUGH_SAPPHIRE_GEM", -5.0));
        assertEquals(-1.0, ItemValue.gemPerUnit("ROUGH_SAPPHIRE_GEM", Double.NaN));
    }
}
