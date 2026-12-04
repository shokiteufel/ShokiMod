package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Edelsteine in Saecken und Listen (2.9.14, Wunsch des Users zu Sack value in einem Edelstein-Sack: "alles in Fine Gemstones rechnen lassen, damit der Wert stimmt"): Rough und Flawed
 * sind auf dem Basar zu duenn gehandelt, ihr Wert kommt aus dem Fine-Preis - 6.400 Rough oder 80 Flawed sind ein Fine.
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
        // Die zwoelf Edelsteine, die in einem Edelstein-Sack liegen
        for (String gem : new String[] {"RUBY", "AMBER", "AMETHYST", "JADE", "SAPPHIRE", "TOPAZ", "JASPER", "OPAL", "AQUAMARINE", "CITRINE", "ONYX", "PERIDOT"}) {
            assertEquals(1.0, ItemValue.gemPerUnit("ROUGH_" + gem + "_GEM", 6_400.0), 1e-9, gem);
        }
    }

    @Test
    void aFineGemKeepsItsOwnPrice() {
        assertEquals(-1.0, ItemValue.gemPerUnit("FINE_SAPPHIRE_GEM", 28_160.0), "Fine hat einen eigenen Kurs, kein Teiler");
        assertEquals(-1.0, ItemValue.gemPerUnit("FLAWLESS_SAPPHIRE_GEM", 28_160.0));
        assertEquals(-1.0, ItemValue.gemPerUnit("PERFECT_SAPPHIRE_GEM", 28_160.0));
    }

    @Test
    void whatIsNoGemIsLeftAlone() {
        assertEquals(-1.0, ItemValue.gemPerUnit(null, 1_000.0));
        assertEquals(-1.0, ItemValue.gemPerUnit("", 1_000.0));
        assertEquals(-1.0, ItemValue.gemPerUnit("ENCHANTED_COAL", 1_000.0));
        assertEquals(-1.0, ItemValue.gemPerUnit("ROUGH_GEM", 1_000.0), "ohne Namen des Edelsteins");
        assertEquals(-1.0, ItemValue.gemPerUnit("rough_ruby_gem", 1_000.0), "die Kennung steht gross");
        assertEquals(-1.0, ItemValue.gemPerUnit("ROUGH_RUBY_GEM;1", 1_000.0));
    }

    @Test
    void withoutAFinePriceThereIsNothingToDivide() {
        assertEquals(-1.0, ItemValue.gemPerUnit("ROUGH_SAPPHIRE_GEM", 0.0));
        assertEquals(-1.0, ItemValue.gemPerUnit("ROUGH_SAPPHIRE_GEM", -5.0));
        assertEquals(-1.0, ItemValue.gemPerUnit("ROUGH_SAPPHIRE_GEM", Double.NaN));
    }
}
