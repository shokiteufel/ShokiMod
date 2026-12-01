package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.util.BazaarFlips;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Tab Complete hinter /bz (Meldung des Users, 1.12.2026: "Looting VII wird bei Tab Complete nicht genommen"): Der Basar fuehrt das Buch als ENCHANTMENT_LOOTING_NEW_7, und die Liste der Mod
 * kennt nur Waren mit Preis - der Vorschlag hiess "Looting New VII", unter "Looting VII" fand man nichts.
 */
class SearchNamesRenamedBooksTest {

    @Test
    void lootingVIIIsOfferedUnderItsNameFromTheGame() {
        List<String> names = SearchNames.namesOf(List.of("ENCHANTMENT_LOOTING_NEW_7", "ENCHANTMENT_LOOTING_NEW_6"), BazaarFlips::searchName);
        assertEquals(List.of("Looting VI", "Looting VII"), names);
        assertFalse(names.stream().anyMatch(n -> n.contains("New")), "kein 'New' im Vorschlag");
    }

    @Test
    void theOldAndTheNewIdGiveOneSuggestionNotTwo() {
        List<String> names = SearchNames.namesOf(List.of("ENCHANTMENT_LOOTING_7", "ENCHANTMENT_LOOTING_NEW_7"), BazaarFlips::searchName);
        assertEquals(List.of("Looting VII"), names);
    }

    @Test
    void pyroclasmIsOfferedUnderItsNameFromTheGameToo() {
        assertEquals(List.of("Pyroclasm VI"), SearchNames.namesOf(List.of("ENCHANTMENT_MAGMARIZER_6"), BazaarFlips::searchName),
                "im Basar Magmarizer, im Spiel und beim Tippen Pyroclasm");
    }
}
