package com.shokiteufel.shokimod.scanner;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The item a pet holds (2.9.12, user report with a picture of the tab list: "the pet item copied the name of a player"): Below the pet's name was the line of a
 * player ("[308] kenche_"), and the box showed it as the held item. A line only counts as an item name if it looks like one.
 */
class PetStateItemLineTest {

    @BeforeEach
    void forget() {
        PetState.reset();
    }

    @AfterEach
    void cleanUp() {
        PetState.reset();
    }

    // ------------------------------------------------------------------ what looks like an item name

    @Test
    void theNamesOfPetItemsAreItemNames() {
        for (String name : new String[] {"Lucky Clover", "Tier Boost", "Reinforced Scales", "Textbook", "Hardened Scales", "Washed-up Souvenir", "Spooky Cupcake", "Yellow Bandana",
                "All Skills Exp Boost", "Minos Relic", "Dwarf Turtle Shelmet"}) {
            assertTrue(PetState.looksLikeItemName(name), name);
        }
    }

    @Test
    void theLineOfAPlayerIsNoItemName() {
        // The lines from the user's picture: players of the list with their level in square brackets, followed by symbols
        assertFalse(PetState.looksLikeItemName("[308] kenche_ ♣☃"));
        assertFalse(PetState.looksLikeItemName("[308] kenche_"));
        assertFalse(PetState.looksLikeItemName("[592] SchiggyMobil"));
        assertFalse(PetState.looksLikeItemName("[119] _Luffyiriku"));
        assertFalse(PetState.looksLikeItemName("[641★] Ammonite ✦"));
        assertFalse(PetState.looksLikeItemName("  [308] kenche_  "), "whitespace at the edge changes nothing");
    }

    @Test
    void thePetLineOfAnotherPetIsNoItemName() {
        assertFalse(PetState.looksLikeItemName("[Lvl 100] Tiger"));
    }

    @Test
    void aLineOfAnotherWidgetIsNoItemName() {
        assertFalse(PetState.looksLikeItemName("Gems: 513"));
        assertFalse(PetState.looksLikeItemName("Server: mini1200DD"));
        assertFalse(PetState.looksLikeItemName("Crystals:"));
        assertFalse(PetState.looksLikeItemName("Bank: 1B / 11.4B"));
    }

    @Test
    void emptyAndOddLinesAreNoItemNames() {
        assertFalse(PetState.looksLikeItemName(null));
        assertFalse(PetState.looksLikeItemName(""));
        assertFalse(PetState.looksLikeItemName("   "));
        assertFalse(PetState.looksLikeItemName("x".repeat(41)), "a name does not have 41 characters");
        assertTrue(PetState.looksLikeItemName("x".repeat(40)));
    }

    // ------------------------------------------------------------------ the tab list

    private static void read(List<String> lines) {
        PetState.processTabList(lines, lines);
    }

    @Test
    void aPlayerLineUnderThePetIsNotTakenAsItsItem() {
        // The pet is there, the experience is missing, and the next line is that of a player - as in the picture
        read(List.of("Info", "Pet:", "[Lvl 100] [641*] Ammonite ✦", "[308] kenche_ ♣☃", "[119] _Luffyiriku"));
        assertEquals("", PetState.heldItem(), "the name of a player is not an item");
    }

    @Test
    void theRealItemLineIsStillRead() {
        read(List.of("Info", "Pet:", "[Lvl 100] Black Cat", "Lucky Clover", "+31,545,449.2 XP", "Crystals:"));
        assertEquals("Lucky Clover", PetState.heldItem());
    }

    @Test
    void aPetWithoutAnItemStillGivesNone() {
        read(List.of("Info", "Pet:", "[Lvl 100] Black Cat", "+31,545,449.2 XP", "Crystals:"));
        assertEquals("", PetState.heldItem());
    }

    @Test
    void thePlayerLineBehindTheItemLineDoesNotReplaceIt() {
        read(List.of("Pet:", "[Lvl 100] Black Cat", "Lucky Clover", "[308] kenche_ ♣☃"));
        assertEquals("Lucky Clover", PetState.heldItem());
    }
}
