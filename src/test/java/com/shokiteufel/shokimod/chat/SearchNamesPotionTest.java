package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Die Vorschläge von {@code /ahs} nennen auch Tränke (Meldung des Users, 10.12.): Die Item-Liste von Hypixel führt sie nicht, die Auktionsliste schon, unter Schlüsseln wie
 * {@code HARVEST_HARBINGER_POTION_5}.
 */
class SearchNamesPotionTest {

    @Test
    void ausDemSchluesselWirdDerNameImSpiel() {
        assertEquals(List.of("Harvest Harbinger V Potion"), SearchNames.potionNamesOf(List.of("HARVEST_HARBINGER_POTION_5")));
        assertEquals(List.of("Speed VII Potion"), SearchNames.potionNamesOf(List.of("SPEED_POTION_7")));
        assertEquals(List.of("Mana Regen X Potion"), SearchNames.potionNamesOf(List.of("MANA_REGEN_POTION_10")));
    }

    @Test
    void zusaetzeAendernDenNamenNicht() {
        List<String> keys = List.of("SPEED_POTION_7", "SPEED_POTION_7_ENHANCED", "SPEED_POTION_7_ENHANCED_EXTENDED_SPLASH", "SPEED_POTION_7_SPLASH");
        assertEquals(List.of("Speed VII Potion"), SearchNames.potionNamesOf(keys), "dieselbe Stufe, ein Name");
    }

    @Test
    void jedeStufeBleibtEinEigenerName() {
        assertEquals(List.of("Speed V Potion", "Speed VII Potion"), SearchNames.potionNamesOf(List.of("SPEED_POTION_7", "SPEED_POTION_5")));
    }

    @Test
    void wasKeinTrankMitStufeIstFaelltWeg() {
        assertTrue(SearchNames.potionNamesOf(List.of("WISP_POTION", "HYPERION", "POTION_SPEED;7", "SPEED_POTION_0", "ENCHANTED_DIAMOND", "")).isEmpty());
        assertTrue(SearchNames.potionNamesOf(List.of()).isEmpty());
    }

    @Test
    void dieListeIstAlphabetischUndOhneDoppelte() {
        List<String> out = SearchNames.potionNamesOf(List.of("SPEED_POTION_7", "ABSORPTION_POTION_5", "HARVEST_HARBINGER_POTION_5", "ABSORPTION_POTION_5_EXTENDED"));
        assertEquals(List.of("Absorption V Potion", "Harvest Harbinger V Potion", "Speed VII Potion"), out);
    }

    @Test
    void dieNamenWerdenMitDerItemListeZusammengelegt() {
        List<String> merged = SearchNames.mergeNames(List.of("Aspect of the End", "Hyperion"), List.of("Harvest Harbinger V Potion", "hyperion"));
        assertEquals(List.of("Aspect of the End", "Harvest Harbinger V Potion", "Hyperion"), merged, "Groß und Klein egal, die erste Schreibweise bleibt");
        assertEquals(List.of("Speed VII Potion"), SearchNames.mergeNames(List.of(), List.of("Speed VII Potion")));
        assertTrue(SearchNames.mergeNames(List.of(), List.of()).isEmpty());
    }
}
