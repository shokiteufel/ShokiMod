package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.CrystalPlaces.ChatRead;
import com.shokiteufel.shokimod.util.CrystalPlaces.Coords;
import com.shokiteufel.shokimod.util.CrystalPlaces.Place;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Mining > Map > Get Structure Coordinates from Chat (30.11.2026): read coordinates and place names from a chat line, and that the line the mod writes with
 * /shoki sharechwaypoints is read again by the mod itself.
 */
class CrystalPlacesChatTest {

    private static final Coords C = new Coords(500, 70, 400);

    // ------------------------------------------------------------------ Coordinates

    @Test
    void coordinatesAreReadInTheCommonForms() {
        assertEquals(C, CrystalPlaces.parseCoords("500, 70, 400"));
        assertEquals(C, CrystalPlaces.parseCoords("500 70 400"));
        assertEquals(C, CrystalPlaces.parseCoords("500,70,400"));
        assertEquals(C, CrystalPlaces.parseCoords("x: 500, y: 70, z: 400"));
        assertEquals(C, CrystalPlaces.parseCoords("x: 500 y: 70 z: 400"));
        assertEquals(C, CrystalPlaces.parseCoords("x500 y70 z400"));
        assertEquals(C, CrystalPlaces.parseCoords("X=500 Y=70 Z=400"));
        assertEquals(C, CrystalPlaces.parseCoords("(500, 70, 400)"));
        assertEquals(C, CrystalPlaces.parseCoords("Jungle Temple: 500, 70, 400!"));
    }

    @Test
    void yMayHaveThreeDigits() {
        assertEquals(new Coords(310, 120, 780), CrystalPlaces.parseCoords("310, 120, 780"));
    }

    @Test
    void aLongerNumberAroundItIsNoCoordinate() {
        assertNull(CrystalPlaces.parseCoords("1500, 70, 400"));
        assertNull(CrystalPlaces.parseCoords("500, 70, 4000"));
        assertNull(CrystalPlaces.parseCoords("-500, 70, 400"), "the world only has positive numbers");
    }

    @Test
    void numbersOutsideTheHollowsAreNoCoordinates() {
        assertNull(CrystalPlaces.parseCoords("100, 70, 400"), "X below 202");
        assertNull(CrystalPlaces.parseCoords("900, 70, 400"), "X above 823");
        assertNull(CrystalPlaces.parseCoords("500, 70, 100"), "Z below 202");
        assertNull(CrystalPlaces.parseCoords("500, 20, 400"), "Y below 31");
        assertNull(CrystalPlaces.parseCoords("500, 200, 400"), "Y above 188");
    }

    @Test
    void theFirstTripleInsideTheHollowsCounts() {
        assertEquals(C, CrystalPlaces.parseCoords("100, 70, 100 and then 500, 70, 400 or 600, 80, 300"));
    }

    @Test
    void noNumbersNoCoordinates() {
        assertNull(CrystalPlaces.parseCoords("hello there"));
        assertNull(CrystalPlaces.parseCoords(""));
        assertNull(CrystalPlaces.parseCoords(null));
        assertNull(CrystalPlaces.parseCoords("500, 70"));
    }

    // ------------------------------------------------------------------ Player message

    @Test
    void theMessageIsEverythingBehindTheFirstColon() {
        assertEquals(" Jungle Temple: 500, 70, 400", CrystalPlaces.userMessage("Party > [MVP+] Name: Jungle Temple: 500, 70, 400"));
        assertEquals(" hi", CrystalPlaces.userMessage("[VIP] Name: hi"));
    }

    @Test
    void aLineWithoutAColonIsNoPlayerMessage() {
        assertNull(CrystalPlaces.userMessage("You found something at 500, 70, 400"));
        assertNull(CrystalPlaces.userMessage(null));
    }

    @Test
    void theLinesOfTheModItselfAreNeverRead() {
        assertNull(CrystalPlaces.userMessage("[ShokiMod] Mark (500 70 400) as: [Jungle Temple]"));
        assertNull(CrystalPlaces.readChat("[ShokiMod] Marked Jungle Temple at 500 70 400 (from chat)."));
    }

    @Test
    void theNameOfTheSenderIsNotRead() {
        // A player named "Xalx" or with numbers in the name must not trigger anything
        ChatRead read = CrystalPlaces.readChat("[MVP+] Xalx500: 500, 70, 400");
        assertNotNull(read);
        assertNull(read.place(), "the name of the sender does not count");
    }

    // ------------------------------------------------------------------ Place names

    @Test
    void aPlaceIsRecognisedByItsName() {
        assertSame(Place.JUNGLE_TEMPLE, CrystalPlaces.matchPlace("Jungle Temple: 500, 70, 400"));
        assertSame(Place.MINES_OF_DIVAN, CrystalPlaces.matchPlace("mines of divan at 500 70 400"));
        assertSame(Place.GOBLIN_QUEENS_DEN, CrystalPlaces.matchPlace("Goblin Queen's Den"));
        assertSame(Place.GOBLIN_QUEENS_DEN, CrystalPlaces.matchPlace("goblin queens den"));
        assertSame(Place.KHAZAD_DUM, CrystalPlaces.matchPlace("Khazad-dûm: 310, 120, 780"));
        assertSame(Place.KHAZAD_DUM, CrystalPlaces.matchPlace("khazad dum"));
        assertSame(Place.DRAGONS_LAIR, CrystalPlaces.matchPlace("Dragon’s Lair"));
    }

    @Test
    void aPlaceIsRecognisedByAWordOfItsName() {
        assertSame(Place.JUNGLE_TEMPLE, CrystalPlaces.matchPlace("temple at 500 70 400"));
        assertSame(Place.MINES_OF_DIVAN, CrystalPlaces.matchPlace("divan 500 70 400"));
        assertSame(Place.LOST_PRECURSOR_CITY, CrystalPlaces.matchPlace("precursor city here"));
        assertSame(Place.LOST_PRECURSOR_CITY, CrystalPlaces.matchPlace("LPC"));
        assertSame(Place.GOBLIN_QUEENS_DEN, CrystalPlaces.matchPlace("GQD"));
        assertSame(Place.FAIRY_GROTTO, CrystalPlaces.matchPlace("fairy"));
        assertSame(Place.KING_YOLKAR, CrystalPlaces.matchPlace("yolkar"));
        assertSame(Place.KEY_GUARDIAN, CrystalPlaces.matchPlace("key guardian"));
        assertSame(Place.XALX, CrystalPlaces.matchPlace("xalx"));
        assertSame(Place.ODAWA, CrystalPlaces.matchPlace("odawa"));
        assertSame(Place.CORLEONE, CrystalPlaces.matchPlace("corleone"));
    }

    @Test
    void onlyWholeWordsCount() {
        assertNull(CrystalPlaces.matchPlace("temples are nice"), "'temples' is not 'temple'");
        assertNull(CrystalPlaces.matchPlace("xalxxx"));
        assertNull(CrystalPlaces.matchPlace("gqdx"));
    }

    @Test
    void commonWordsAreNoPlace() {
        assertNull(CrystalPlaces.matchPlace("a king of the den, lost in the city"));
        assertNull(CrystalPlaces.matchPlace("mines of something else"), "'of' alone does not make a place (in Skyblocker it does)");
        assertNull(CrystalPlaces.matchPlace(""));
        assertNull(CrystalPlaces.matchPlace(null));
    }

    @Test
    void theLongestHitWins() {
        // "king yolkar" (11) against "guardian" (8) and "dragon" (6)
        assertSame(Place.KING_YOLKAR, CrystalPlaces.matchPlace("king yolkar near the dragon guardian"));
        assertSame(Place.JUNGLE_TEMPLE, CrystalPlaces.matchPlace("jungle temple, not the lair"));
    }

    @Test
    void unknownIsNeverRecognised() {
        assertNull(CrystalPlaces.matchPlace("unknown 500 70 400"));
    }

    // ------------------------------------------------------------------ a whole line

    @Test
    void aPartyLineWithNameAndNumbersGivesBoth() {
        ChatRead read = CrystalPlaces.readChat("Party > [MVP+] Someone: Jungle Temple: 500, 70, 400");
        assertNotNull(read);
        assertEquals(C, read.coords());
        assertSame(Place.JUNGLE_TEMPLE, read.place());
    }

    @Test
    void aLineWithOnlyNumbersGivesNoPlace() {
        ChatRead read = CrystalPlaces.readChat("[VIP] Someone: x: 500, y: 70, z: 400");
        assertNotNull(read);
        assertEquals(C, read.coords());
        assertNull(read.place());
    }

    @Test
    void theShareLineOfSkyblockerIsUnderstood() {
        // Skyblocker shares "[Skyblocker] Jungle Temple: 500, 70, 400" into the chat
        ChatRead read = CrystalPlaces.readChat("[MVP+] Someone: [Skyblocker] Jungle Temple: 500, 70, 400");
        assertNotNull(read);
        assertEquals(C, read.coords());
        assertSame(Place.JUNGLE_TEMPLE, read.place());
    }

    @Test
    void aLineWithoutNumbersOrOutsideTheHollowsGivesNothing() {
        assertNull(CrystalPlaces.readChat("[VIP] Someone: where is the jungle temple?"));
        assertNull(CrystalPlaces.readChat("[VIP] Someone: Jungle Temple: 100, 70, 100"));
        assertNull(CrystalPlaces.readChat("Someone found 500, 70, 400"), "no colon: not a player message");
        assertNull(CrystalPlaces.readChat(null));
    }

    // ------------------------------------------------------------------ what the mod writes, it reads again

    @Test
    void everySharedLineIsReadBackWithItsNameAndNumbers() {
        for (Place place : Place.values()) {
            if (!place.real()) continue;
            String line = "Party > [MVP+] Name: " + CrystalPlaces.shareText(place, 500, 70, 400);
            ChatRead read = CrystalPlaces.readChat(line);
            assertNotNull(read, place.label);
            assertEquals(C, read.coords(), place.label);
            assertSame(place, read.place(), place.label);
        }
    }

    @Test
    void theFormOtherPartyMessagesOfTheModUseIsReadToo() {
        // ChatCoords.format: "x: 500, y: 70, z: 400" - the form that Skyblocker's general coordinate reader knows
        ChatRead read = CrystalPlaces.readChat("[VIP] Someone: Khazad-dûm " + ChatCoords.format(310, 120, 780));
        assertNotNull(read);
        assertEquals(new Coords(310, 120, 780), read.coords());
        assertSame(Place.KHAZAD_DUM, read.place());
    }
}
