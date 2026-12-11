package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.ItemSearch.Search;
import com.shokiteufel.shokimod.util.BazaarFlips;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Die Suche im Basar nach einem Buch, dessen Name im Spiel ein Satzzeichen trägt (11.12.2026, Meldung mit Bild: {@code /bz Bobbin Time III} öffnete einen leeren Basar, das Buch heißt
 * "Bobbin' Time"). Der Weg ist immer derselbe: Kennung, {@link BazaarFlips#searchName}, {@link ItemSearch#plan}, der Befehl.
 */
class ItemSearchBookNameTest {

    private static String command(String id) {
        Search search = ItemSearch.plan(List.of(id), candidate -> true, BazaarFlips::searchName, "unused");
        return search.command();
    }

    @Test
    void bobbinTimeKeepsItsApostropheOnTheWayToTheCommand() {
        assertEquals("bz Bobbin' Time III", command("ENCHANTMENT_ULTIMATE_BOBBIN_TIME_3"), "die Kennung aus der Meldung: Stufe 3");
        assertEquals("bz Bobbin' Time V", command("ENCHANTMENT_ULTIMATE_BOBBIN_TIME_5"));
        assertEquals("Bobbin' Time I", BazaarFlips.searchName("ENCHANTMENT_BOBBIN_TIME_1"), "auch ohne ULTIMATE in der Kennung");
    }

    @Test
    void theStrikeBooksCarryTheirHyphen() {
        assertEquals("Counter-Strike V", BazaarFlips.searchName("ENCHANTMENT_COUNTER_STRIKE_5"));
        assertEquals("Triple-Strike IV", BazaarFlips.searchName("ENCHANTMENT_TRIPLE_STRIKE_4"));
    }

    @Test
    void theTurboBooksCarryTheirHyphen() {
        assertEquals("Turbo-Wheat V", BazaarFlips.searchName("ENCHANTMENT_TURBO_WHEAT_5"), "so steht es im Basar");
        assertEquals("Turbo-Cacti I", BazaarFlips.searchName("ENCHANTMENT_TURBO_CACTI_1"));
        assertEquals("bz Turbo-Pumpkin V", command("ENCHANTMENT_TURBO_PUMPKIN_5"));
    }

    @Test
    void otherBooksStayAsTheyWere() {
        assertEquals("Chimera V", BazaarFlips.searchName("ENCHANTMENT_ULTIMATE_CHIMERA_5"));
        assertEquals("Sunset I", BazaarFlips.searchName("ENCHANTMENT_SUNSET_1"));
        assertEquals("First Strike V", BazaarFlips.searchName("ENCHANTMENT_FIRST_STRIKE_5"), "First Strike hat keinen Bindestrich - die Regel gilt nur für die Tabelle");
        assertEquals("Pyroclasm VI", BazaarFlips.searchName("ENCHANTMENT_MAGMARIZER_6"), "der umbenannte Name bleibt, wie er war");
        assertEquals("Looting VII", BazaarFlips.searchName("ENCHANTMENT_LOOTING_NEW_7"));
    }
}
