package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.data.RareLootParser;
import com.shokiteufel.shokimod.data.RareLootParser.Drop;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ein Buch, das im Spiel anders heisst als im Basar (1.12.2026, Rueckmeldung mit Bild: "Pyroclasm 6 x2 ?" im Profit Tracker, "hat einen anderen Namen im BZ"):
 * Hypixel nennt das Buch "Pyroclasm", der Basar fuehrt es weiter als ENCHANTMENT_MAGMARIZER_6 (Skyblocker schreibt zu "magmarizer" ebenfalls "Pyroclasm").
 */
class RenamedBooksTest {

    // ------------------------------------------------------------------ die Tabelle

    @Test
    void theGameNameAndTheBazaarNameAreMappedBothWays() {
        assertEquals("MAGMARIZER", BazaarIds.idKeyOfBook("PYROCLASM"));
        assertEquals("PYROCLASM", BazaarIds.gameKeyOfBook("MAGMARIZER"));
    }

    @Test
    void everyOtherBookKeepsItsName() {
        assertEquals("SHARPNESS", BazaarIds.idKeyOfBook("SHARPNESS"));
        assertEquals("SHARPNESS", BazaarIds.gameKeyOfBook("SHARPNESS"));
        assertEquals("", BazaarIds.idKeyOfBook(null));
        assertEquals("", BazaarIds.gameKeyOfBook(null));
    }

    // ------------------------------------------------------------------ aus dem Namen (Order helper, Suche, Preiszeilen)

    @Test
    void theNameFromTheGameGivesTheBazaarIdFirst() {
        List<String> ids = BazaarIds.derived("Pyroclasm VI");
        assertEquals("ENCHANTMENT_MAGMARIZER_6", ids.get(0));
        assertTrue(ids.contains("ENCHANTMENT_ULTIMATE_MAGMARIZER_6"));
        assertTrue(ids.contains("ENCHANTMENT_PYROCLASM_6"), "die Schreibweise aus dem Spiel bleibt als Reserve");
    }

    @Test
    void anOrdinaryBookIsNotTouched() {
        List<String> ids = BazaarIds.derived("Sharpness VI");
        assertEquals("ENCHANTMENT_SHARPNESS_6", ids.get(0));
        assertFalse(ids.stream().anyMatch(id -> id.contains("MAGMARIZER")));
    }

    // ------------------------------------------------------------------ aus einer gespeicherten Kennung (Profit Tracker, Sack, Rezept)

    @Test
    void aStoredIdWithTheGameNameIsPricedUnderTheBazaarId() {
        List<String> candidates = SkyBlockItems.priceCandidates("ENCHANTMENT_PYROCLASM_6");
        assertEquals("ENCHANTMENT_MAGMARIZER_6", candidates.get(0));
        assertTrue(candidates.contains("ENCHANTMENT_PYROCLASM_6"), "die eigene Kennung bleibt dabei");
    }

    @Test
    void anUltimateKeepsItsPrefix() {
        assertEquals("ENCHANTMENT_ULTIMATE_MAGMARIZER_6", SkyBlockItems.priceCandidates("ENCHANTMENT_ULTIMATE_PYROCLASM_6").get(0));
    }

    @Test
    void theBazaarIdAndOrdinaryBooksStayAsTheyWere() {
        assertEquals(List.of("ENCHANTMENT_MAGMARIZER_6"), SkyBlockItems.priceCandidates("ENCHANTMENT_MAGMARIZER_6"));
        assertEquals(List.of("ENCHANTMENT_SHARPNESS_5"), SkyBlockItems.priceCandidates("ENCHANTMENT_SHARPNESS_5"));
        assertNull(SkyBlockItems.bazaarBookId("ENCHANTMENT_SHARPNESS_5"));
        assertNull(SkyBlockItems.bazaarBookId("ENCHANTED_DIAMOND"));
        assertNull(SkyBlockItems.bazaarBookId("ENCHANTMENT_MAGMARIZER_6"), "schon die Kennung des Basars");
    }

    // ------------------------------------------------------------------ der Name im Kasten

    @Test
    void bothIdsAreShownWithTheNameFromTheGame() {
        assertEquals("Pyroclasm 6", SkyBlockItems.readableName("ENCHANTMENT_MAGMARIZER_6"));
        assertEquals("Pyroclasm 6", SkyBlockItems.readableName("ENCHANTMENT_PYROCLASM_6"));
        assertEquals("Sharpness 6", SkyBlockItems.readableName("ENCHANTMENT_SHARPNESS_6"));
    }

    // ------------------------------------------------------------------ aus der Drop-Zeile

    @Test
    void theDropLineGivesTheBazaarIdFirst() {
        Drop drop = RareLootParser.parse("RARE DROP! Enchanted Book (Pyroclasm VI)");
        assertNotNull(drop);
        assertEquals("ENCHANTMENT_MAGMARIZER_6", drop.itemIdCandidates().get(0));
        assertTrue(drop.itemIdCandidates().contains("ENCHANTMENT_PYROCLASM_6"));
        assertEquals("Pyroclasm VI", drop.displayName(), "im Banner steht der Name aus dem Spiel");
    }

    @Test
    void theDropLineOfAnOrdinaryBookIsNotTouched() {
        Drop drop = RareLootParser.parse("RARE DROP! Enchanted Book (Sharpness VI)");
        assertNotNull(drop);
        assertEquals("ENCHANTMENT_SHARPNESS_6", drop.itemIdCandidates().get(0));
    }

    // ------------------------------------------------------------------ Looting VII (2.8.18): im Basar ENCHANTMENT_LOOTING_NEW_7, die alte Kennung hat dort keinen Preis

    @Test
    void lootingIsInTheTableToo() {
        assertEquals("LOOTING_NEW", BazaarIds.idKeyOfBook("LOOTING"));
        assertEquals("LOOTING", BazaarIds.gameKeyOfBook("LOOTING_NEW"));
        assertEquals("PYROCLASM", BazaarIds.gameKeyOfBook("MAGMARIZER"), "der Eintrag von 2.8.15 gilt weiter");
    }

    @Test
    void theNameLootingVIIGivesTheBazaarIdFirstAndTheOldOneAsFallback() {
        List<String> ids = BazaarIds.derived("Looting VII");
        assertEquals("ENCHANTMENT_LOOTING_NEW_7", ids.get(0));
        assertTrue(ids.contains("ENCHANTMENT_LOOTING_7"), "die alte Kennung bleibt als Reserve (Stufen, die es unter dem neuen Namen nicht gibt)");
    }

    @Test
    void aStoredLootingIdIsPricedUnderTheNewBazaarId() {
        List<String> candidates = SkyBlockItems.priceCandidates("ENCHANTMENT_LOOTING_7");
        assertEquals("ENCHANTMENT_LOOTING_NEW_7", candidates.get(0));
        assertTrue(candidates.contains("ENCHANTMENT_LOOTING_7"));
        assertEquals(List.of("ENCHANTMENT_LOOTING_NEW_7"), SkyBlockItems.priceCandidates("ENCHANTMENT_LOOTING_NEW_7"), "die Kennung des Basars bleibt, wie sie ist");
    }

    @Test
    void lootingIsShownAndSearchedUnderItsNameFromTheGame() {
        assertEquals("Looting 7", SkyBlockItems.readableName("ENCHANTMENT_LOOTING_NEW_7"), "ohne das New");
        assertEquals("Looting 7", SkyBlockItems.readableName("ENCHANTMENT_LOOTING_7"));
        assertEquals("Looting VII", BazaarFlips.bookSearchName("ENCHANTMENT_LOOTING_NEW_7"), "so tippt man es hinter /bz, und so heisst es im Basar");
        assertEquals("Looting VI", BazaarFlips.bookSearchName("ENCHANTMENT_LOOTING_NEW_6"));
    }

    @Test
    void theDropLineOfLootingGivesTheBazaarIdFirst() {
        Drop drop = RareLootParser.parse("RARE DROP! Enchanted Book (Looting VII)");
        assertNotNull(drop);
        assertEquals("ENCHANTMENT_LOOTING_NEW_7", drop.itemIdCandidates().get(0));
        assertTrue(drop.itemIdCandidates().contains("ENCHANTMENT_LOOTING_7"));
    }
}
