package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.ItemSearch.Search;
import com.shokiteufel.shokimod.util.BazaarFlips;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The search in the Bazaar for a book whose name carries a punctuation mark in the game (11.12.2026, report with picture: {@code /bz Bobbin Time III} opened an empty Bazaar, the book is called
 * "Bobbin' Time"). The path is always the same: ID, {@link BazaarFlips#searchName}, {@link ItemSearch#plan}, the command.
 */
class ItemSearchBookNameTest {

    private static String command(String id) {
        Search search = ItemSearch.plan(List.of(id), candidate -> true, BazaarFlips::searchName, "unused");
        return search.command();
    }

    @Test
    void bobbinTimeKeepsItsApostropheOnTheWayToTheCommand() {
        assertEquals("bz Bobbin' Time III", command("ENCHANTMENT_ULTIMATE_BOBBIN_TIME_3"), "the ID from the report: level 3");
        assertEquals("bz Bobbin' Time V", command("ENCHANTMENT_ULTIMATE_BOBBIN_TIME_5"));
        assertEquals("Bobbin' Time I", BazaarFlips.searchName("ENCHANTMENT_BOBBIN_TIME_1"), "also without ULTIMATE in the ID");
    }

    @Test
    void theStrikeBooksCarryTheirHyphen() {
        assertEquals("Counter-Strike V", BazaarFlips.searchName("ENCHANTMENT_COUNTER_STRIKE_5"));
        assertEquals("Triple-Strike IV", BazaarFlips.searchName("ENCHANTMENT_TRIPLE_STRIKE_4"));
    }

    @Test
    void theTurboBooksCarryTheirHyphen() {
        assertEquals("Turbo-Wheat V", BazaarFlips.searchName("ENCHANTMENT_TURBO_WHEAT_5"), "that is how it appears in the Bazaar");
        assertEquals("Turbo-Cacti I", BazaarFlips.searchName("ENCHANTMENT_TURBO_CACTI_1"));
        assertEquals("bz Turbo-Pumpkin V", command("ENCHANTMENT_TURBO_PUMPKIN_5"));
    }

    @Test
    void otherBooksStayAsTheyWere() {
        assertEquals("Chimera V", BazaarFlips.searchName("ENCHANTMENT_ULTIMATE_CHIMERA_5"));
        assertEquals("Sunset I", BazaarFlips.searchName("ENCHANTMENT_SUNSET_1"));
        assertEquals("First Strike V", BazaarFlips.searchName("ENCHANTMENT_FIRST_STRIKE_5"), "First Strike has no hyphen - the rule only applies to the table");
        assertEquals("Pyroclasm VI", BazaarFlips.searchName("ENCHANTMENT_MAGMARIZER_6"), "the renamed name stays as it was");
        assertEquals("Looting VII", BazaarFlips.searchName("ENCHANTMENT_LOOTING_NEW_7"));
    }
}
