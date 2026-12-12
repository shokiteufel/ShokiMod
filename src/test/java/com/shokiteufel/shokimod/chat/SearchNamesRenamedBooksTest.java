package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.util.BazaarFlips;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Tab Complete after /bz (report from the user, 1.12.2026: "Looting VII is not picked up by Tab Complete"): the Bazaar lists the book as ENCHANTMENT_LOOTING_NEW_7, and the mod's list
 * only knows goods with a price - the suggestion was "Looting New VII", under "Looting VII" you found nothing.
 */
class SearchNamesRenamedBooksTest {

    @Test
    void lootingVIIIsOfferedUnderItsNameFromTheGame() {
        List<String> names = SearchNames.namesOf(List.of("ENCHANTMENT_LOOTING_NEW_7", "ENCHANTMENT_LOOTING_NEW_6"), BazaarFlips::searchName);
        assertEquals(List.of("Looting VI", "Looting VII"), names);
        assertFalse(names.stream().anyMatch(n -> n.contains("New")), "no 'New' in the suggestion");
    }

    @Test
    void theOldAndTheNewIdGiveOneSuggestionNotTwo() {
        List<String> names = SearchNames.namesOf(List.of("ENCHANTMENT_LOOTING_7", "ENCHANTMENT_LOOTING_NEW_7"), BazaarFlips::searchName);
        assertEquals(List.of("Looting VII"), names);
    }

    @Test
    void pyroclasmIsOfferedUnderItsNameFromTheGameToo() {
        assertEquals(List.of("Pyroclasm VI"), SearchNames.namesOf(List.of("ENCHANTMENT_MAGMARIZER_6"), BazaarFlips::searchName),
                "in the Bazaar Magmarizer, in the game and when typing Pyroclasm");
    }
}
