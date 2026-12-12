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
 * A book that is named differently in the game than in the Bazaar (1.12.2026, feedback with picture: "Pyroclasm 6 x2 ?" in the profit tracker, "has a different name in the BZ"):
 * Hypixel calls the book "Pyroclasm", the Bazaar still lists it as ENCHANTMENT_MAGMARIZER_6 (Skyblocker also writes "Pyroclasm" for "magmarizer").
 */
class RenamedBooksTest {

    // ------------------------------------------------------------------ the table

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

    // ------------------------------------------------------------------ from the name (Order helper, search, price lines)

    @Test
    void theNameFromTheGameGivesTheBazaarIdFirst() {
        List<String> ids = BazaarIds.derived("Pyroclasm VI");
        assertEquals("ENCHANTMENT_MAGMARIZER_6", ids.get(0));
        assertTrue(ids.contains("ENCHANTMENT_ULTIMATE_MAGMARIZER_6"));
        assertTrue(ids.contains("ENCHANTMENT_PYROCLASM_6"), "the spelling from the game remains as a fallback");
    }

    @Test
    void anOrdinaryBookIsNotTouched() {
        List<String> ids = BazaarIds.derived("Sharpness VI");
        assertEquals("ENCHANTMENT_SHARPNESS_6", ids.get(0));
        assertFalse(ids.stream().anyMatch(id -> id.contains("MAGMARIZER")));
    }

    // ------------------------------------------------------------------ from a stored ID (profit tracker, sack, recipe)

    @Test
    void aStoredIdWithTheGameNameIsPricedUnderTheBazaarId() {
        List<String> candidates = SkyBlockItems.priceCandidates("ENCHANTMENT_PYROCLASM_6");
        assertEquals("ENCHANTMENT_MAGMARIZER_6", candidates.get(0));
        assertTrue(candidates.contains("ENCHANTMENT_PYROCLASM_6"), "the own ID stays included");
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
        assertNull(SkyBlockItems.bazaarBookId("ENCHANTMENT_MAGMARIZER_6"), "already the Bazaar's ID");
    }

    // ------------------------------------------------------------------ the name in the box

    @Test
    void bothIdsAreShownWithTheNameFromTheGame() {
        assertEquals("Pyroclasm 6", SkyBlockItems.readableName("ENCHANTMENT_MAGMARIZER_6"));
        assertEquals("Pyroclasm 6", SkyBlockItems.readableName("ENCHANTMENT_PYROCLASM_6"));
        assertEquals("Sharpness 6", SkyBlockItems.readableName("ENCHANTMENT_SHARPNESS_6"));
    }

    // ------------------------------------------------------------------ from the drop line

    @Test
    void theDropLineGivesTheBazaarIdFirst() {
        Drop drop = RareLootParser.parse("RARE DROP! Enchanted Book (Pyroclasm VI)");
        assertNotNull(drop);
        assertEquals("ENCHANTMENT_MAGMARIZER_6", drop.itemIdCandidates().get(0));
        assertTrue(drop.itemIdCandidates().contains("ENCHANTMENT_PYROCLASM_6"));
        assertEquals("Pyroclasm VI", drop.displayName(), "the banner shows the name from the game");
    }

    @Test
    void theDropLineOfAnOrdinaryBookIsNotTouched() {
        Drop drop = RareLootParser.parse("RARE DROP! Enchanted Book (Sharpness VI)");
        assertNotNull(drop);
        assertEquals("ENCHANTMENT_SHARPNESS_6", drop.itemIdCandidates().get(0));
    }

    // ------------------------------------------------------------------ Looting VII (2.8.18): in the Bazaar ENCHANTMENT_LOOTING_NEW_7, the old ID has no price there

    @Test
    void lootingIsInTheTableToo() {
        assertEquals("LOOTING_NEW", BazaarIds.idKeyOfBook("LOOTING"));
        assertEquals("LOOTING", BazaarIds.gameKeyOfBook("LOOTING_NEW"));
        assertEquals("PYROCLASM", BazaarIds.gameKeyOfBook("MAGMARIZER"), "the entry from 2.8.15 still applies");
    }

    @Test
    void theNameLootingVIIGivesTheBazaarIdFirstAndTheOldOneAsFallback() {
        List<String> ids = BazaarIds.derived("Looting VII");
        assertEquals("ENCHANTMENT_LOOTING_NEW_7", ids.get(0));
        assertTrue(ids.contains("ENCHANTMENT_LOOTING_7"), "the old ID remains as a fallback (levels that do not exist under the new name)");
    }

    @Test
    void aStoredLootingIdIsPricedUnderTheNewBazaarId() {
        List<String> candidates = SkyBlockItems.priceCandidates("ENCHANTMENT_LOOTING_7");
        assertEquals("ENCHANTMENT_LOOTING_NEW_7", candidates.get(0));
        assertTrue(candidates.contains("ENCHANTMENT_LOOTING_7"));
        assertEquals(List.of("ENCHANTMENT_LOOTING_NEW_7"), SkyBlockItems.priceCandidates("ENCHANTMENT_LOOTING_NEW_7"), "the Bazaar's ID stays as it is");
    }

    @Test
    void lootingIsShownAndSearchedUnderItsNameFromTheGame() {
        assertEquals("Looting 7", SkyBlockItems.readableName("ENCHANTMENT_LOOTING_NEW_7"), "without the New");
        assertEquals("Looting 7", SkyBlockItems.readableName("ENCHANTMENT_LOOTING_7"));
        assertEquals("Looting VII", BazaarFlips.bookSearchName("ENCHANTMENT_LOOTING_NEW_7"), "this is how you type it after /bz, and this is what it is called in the Bazaar");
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
