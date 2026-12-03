package com.shokiteufel.shokimod.scanner;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Das Item, das ein Pet traegt (2.9.12, Meldung des Users mit Bild der Tab-Liste: "das Pet-Item hat den Namen von einem Spieler kopiert"): Unter dem Namen des Pets stand die Zeile eines
 * Spielers ("[308] kenche_"), und der Kasten zeigte sie als gehaltenes Item. Eine Zeile gilt nur als Item-Name, wenn sie wie einer aussieht.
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

    // ------------------------------------------------------------------ was wie ein Item-Name aussieht

    @Test
    void theNamesOfPetItemsAreItemNames() {
        for (String name : new String[] {"Lucky Clover", "Tier Boost", "Reinforced Scales", "Textbook", "Hardened Scales", "Washed-up Souvenir", "Spooky Cupcake", "Yellow Bandana",
                "All Skills Exp Boost", "Minos Relic", "Dwarf Turtle Shelmet"}) {
            assertTrue(PetState.looksLikeItemName(name), name);
        }
    }

    @Test
    void theLineOfAPlayerIsNoItemName() {
        // Die Zeilen aus dem Bild des Users: Spieler der Liste mit ihrer Stufe in eckigen Klammern, dahinter Symbole
        assertFalse(PetState.looksLikeItemName("[308] kenche_ ♣☃"));
        assertFalse(PetState.looksLikeItemName("[308] kenche_"));
        assertFalse(PetState.looksLikeItemName("[592] SchiggyMobil"));
        assertFalse(PetState.looksLikeItemName("[119] _Luffyiriku"));
        assertFalse(PetState.looksLikeItemName("[641★] Ammonite ✦"));
        assertFalse(PetState.looksLikeItemName("  [308] kenche_  "), "Leerraum am Rand aendert nichts");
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
        assertFalse(PetState.looksLikeItemName("x".repeat(41)), "ein Name hat keine 41 Zeichen");
        assertTrue(PetState.looksLikeItemName("x".repeat(40)));
    }

    // ------------------------------------------------------------------ die Tab-Liste

    private static void read(List<String> lines) {
        PetState.processTabList(lines, lines);
    }

    @Test
    void aPlayerLineUnderThePetIsNotTakenAsItsItem() {
        // Das Pet steht da, die Erfahrung fehlt, und die naechste Zeile ist die eines Spielers - wie auf dem Bild
        read(List.of("Info", "Pet:", "[Lvl 100] [641*] Ammonite ✦", "[308] kenche_ ♣☃", "[119] _Luffyiriku"));
        assertEquals("", PetState.heldItem(), "der Name eines Spielers ist kein Item");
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
