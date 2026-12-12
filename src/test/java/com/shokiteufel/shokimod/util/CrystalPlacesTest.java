package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.CrystalPlaces.Place;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.DyeColor;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mining > Map (30.11.2026): the 13 places of the Crystal Hollows with the names and colors of Skyblocker ("so that you do not have to get used to something new"), recognizing a name, the
 * chat lines that prove a place, the borders of the world and the conversion to the map.
 */
class CrystalPlacesTest {

    /** Skyblocker takes the colors of Purple and Orange from the game - here too, so that they are the same */
    @BeforeAll
    static void minecraftStarten() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static int rgb(Color c) {
        return c.getRGB() & 0xFFFFFF;
    }

    // ------------------------------------------------------------------ the list

    @Test
    void thereAreThirteenPlacesInTheOrderOfSkyblocker() {
        List<String> labels = java.util.Arrays.stream(Place.values()).map(p -> p.label).toList();
        assertEquals(List.of("Unknown", "Jungle Temple", "Mines of Divan", "Goblin Queen's Den", "Lost Precursor City", "Khazad-dûm", "Fairy Grotto",
                "Dragon's Lair", "Corleone", "King Yolkar", "Odawa", "Key Guardian", "Xalx"), labels);
    }

    @Test
    void theColoursAreTheOnesSkyblockerUses() {
        assertEquals(rgb(Color.WHITE), Place.UNKNOWN.rgb);
        // Skyblocker takes Purple and Orange from the game (DyeColor#getTextColor); check both values together so that a deviation shows both
        org.junit.jupiter.api.Assertions.assertAll(
                () -> assertEquals(DyeColor.PURPLE.getTextColor() & 0xFFFFFF, Place.JUNGLE_TEMPLE.rgb, "Jungle Temple = DyeColor.PURPLE"),
                () -> assertEquals(DyeColor.ORANGE.getTextColor() & 0xFFFFFF, Place.GOBLIN_QUEENS_DEN.rgb, "Goblin Queen's Den = DyeColor.ORANGE"));
        assertEquals(rgb(Color.GREEN), Place.MINES_OF_DIVAN.rgb);
        assertEquals(rgb(Color.CYAN), Place.LOST_PRECURSOR_CITY.rgb);
        assertEquals(rgb(Color.YELLOW), Place.KHAZAD_DUM.rgb);
        assertEquals(rgb(Color.PINK), Place.FAIRY_GROTTO.rgb);
        assertEquals(0xFFAA00, Place.DRAGONS_LAIR.rgb, "Gold");
        assertEquals(rgb(Color.WHITE), Place.CORLEONE.rgb);
        assertEquals(rgb(Color.RED), Place.KING_YOLKAR.rgb);
        assertEquals(rgb(Color.MAGENTA), Place.ODAWA.rgb);
        assertEquals(rgb(Color.LIGHT_GRAY), Place.KEY_GUARDIAN.rgb);
        assertEquals(rgb(Color.GREEN), Place.XALX.rgb);
    }

    @Test
    void theSmallPlacesAreTheOnesSkyblockerDrawsHalfSize() {
        // Skyblocker's SMALL_LOCATIONS: Fairy Grotto, King Yolkar, Corleone, Odawa, Key Guardian, Xalx, Unknown
        List<Place> small = java.util.Arrays.stream(Place.values()).filter(p -> p.small).toList();
        assertEquals(List.of(Place.UNKNOWN, Place.FAIRY_GROTTO, Place.CORLEONE, Place.KING_YOLKAR, Place.ODAWA, Place.KEY_GUARDIAN, Place.XALX), small);
    }

    @Test
    void onlyUnknownIsNotARealPlace() {
        assertFalse(Place.UNKNOWN.real());
        for (Place place : Place.values()) if (place != Place.UNKNOWN) assertTrue(place.real(), place.label);
    }

    @Test
    void theLabelsForSuggestionsLeaveOutUnknownOnRequest() {
        assertEquals(13, CrystalPlaces.labels(true).size());
        assertEquals(12, CrystalPlaces.labels(false).size());
        assertFalse(CrystalPlaces.labels(false).contains("Unknown"));
        assertEquals("Jungle Temple", CrystalPlaces.labels(false).get(0));
    }

    // ------------------------------------------------------------------ Names

    @Test
    void normalizingDropsAccentsApostrophesAndSymbols() {
        assertEquals("khazad-dum", CrystalPlaces.normalize("Khazad-dûm"));
        assertEquals("goblin queens den", CrystalPlaces.normalize("Goblin Queen's Den"));
        assertEquals("goblin queens den", CrystalPlaces.normalize("Goblin Queen’s Den"));
        assertEquals("jungle temple", CrystalPlaces.normalize("⏣ Jungle Temple"));
        assertEquals("jungle temple", CrystalPlaces.normalize("  JUNGLE   temple "));
        assertEquals("", CrystalPlaces.normalize(null));
    }

    @Test
    void aPlaceIsFoundByItsNameInAnySpelling() {
        assertSame(Place.KHAZAD_DUM, CrystalPlaces.byLabel("Khazad-dûm"));
        assertSame(Place.KHAZAD_DUM, CrystalPlaces.byLabel("khazad-dum"));
        assertSame(Place.GOBLIN_QUEENS_DEN, CrystalPlaces.byLabel("Goblin Queens Den"));
        assertSame(Place.DRAGONS_LAIR, CrystalPlaces.byLabel("Dragon’s Lair"));
        assertSame(Place.UNKNOWN, CrystalPlaces.byLabel("unknown"));
        assertNull(CrystalPlaces.byLabel("Crystal Nucleus"));
        assertNull(CrystalPlaces.byLabel(""));
        assertNull(CrystalPlaces.byLabel(null));
    }

    @Test
    void everyPlaceIsFoundByItsOwnLabel() {
        for (Place place : Place.values()) assertSame(place, CrystalPlaces.byLabel(place.label), place.label);
    }

    @Test
    void theZoneInTheSidebarIsAPlaceExceptUnknown() {
        assertSame(Place.JUNGLE_TEMPLE, CrystalPlaces.placeOfZone("⏣ Jungle Temple"));
        assertSame(Place.KHAZAD_DUM, CrystalPlaces.placeOfZone("⏣ Khazad-dûm"));
        assertSame(Place.GOBLIN_QUEENS_DEN, CrystalPlaces.placeOfZone("⏣ Goblin Queen’s Den"));
        assertNull(CrystalPlaces.placeOfZone("⏣ Unknown"), "a zone named Unknown is not a find");
        assertNull(CrystalPlaces.placeOfZone("⏣ Crystal Nucleus"));
        assertNull(CrystalPlaces.placeOfZone("⏣ Jungle"), "only the whole name counts, not a part");
    }

    // ------------------------------------------------------------------ Chat lines that prove a place

    @Test
    void anNpcLineOrACrystalLineConfirmsThePlace() {
        assertTrue(CrystalPlaces.linkedLine(Place.JUNGLE_TEMPLE, "[NPC] Kalhuiki Door Guardian: Only the worthy may pass."));
        assertTrue(CrystalPlaces.linkedLine(Place.DRAGONS_LAIR, "[NPC] Golden Dragon: You dare enter?"));
        assertTrue(CrystalPlaces.linkedLine(Place.KING_YOLKAR, "[NPC] King Yolkar: Welcome."));
        assertTrue(CrystalPlaces.linkedLine(Place.ODAWA, "[NPC] Odawa: Hello."));
        assertTrue(CrystalPlaces.linkedLine(Place.XALX, "[NPC] Xalx: Ah, a visitor."));
        assertTrue(CrystalPlaces.linkedLine(Place.MINES_OF_DIVAN, "Jade Crystal"));
        assertTrue(CrystalPlaces.linkedLine(Place.GOBLIN_QUEENS_DEN, "Amber Crystal"));
        assertTrue(CrystalPlaces.linkedLine(Place.LOST_PRECURSOR_CITY, "Sapphire Crystal"));
        assertTrue(CrystalPlaces.linkedLine(Place.KHAZAD_DUM, "Topaz Crystal"));
    }

    @Test
    void theLeadingSpacesOfACrystalLineDoNotCount() {
        assertTrue(CrystalPlaces.linkedLine(Place.MINES_OF_DIVAN, " ".repeat(32) + "Jade Crystal"));
        assertTrue(CrystalPlaces.linkedLine(Place.MINES_OF_DIVAN, "Jade Crystal placed!"));
    }

    @Test
    void anotherPlayersMessageNeverConfirmsAPlace() {
        assertFalse(CrystalPlaces.linkedLine(Place.JUNGLE_TEMPLE, "[MVP+] Someone: [NPC] Kalhuiki Door Guardian: hello"));
        assertFalse(CrystalPlaces.linkedLine(Place.MINES_OF_DIVAN, "Someone: I found a Jade Crystal"));
    }

    @Test
    void placesWithoutAConfirmingLineNeverAnswerYes() {
        for (Place place : new Place[] {Place.UNKNOWN, Place.FAIRY_GROTTO, Place.CORLEONE, Place.KEY_GUARDIAN}) {
            assertNull(place.linked, place.label);
            assertFalse(CrystalPlaces.linkedLine(place, "[NPC] Anything: hi"), place.label);
        }
        assertFalse(CrystalPlaces.linkedLine(null, "[NPC] Xalx:"));
        assertFalse(CrystalPlaces.linkedLine(Place.XALX, null));
    }

    // ------------------------------------------------------------------ World and map

    @Test
    void theWorldOfTheHollowsHasItsEdgesInside() {
        assertTrue(CrystalPlaces.inHollows(202, 31, 202));
        assertTrue(CrystalPlaces.inHollows(823, 188, 823));
        assertTrue(CrystalPlaces.inHollows(512, 100, 512));
        assertFalse(CrystalPlaces.inHollows(201, 100, 512));
        assertFalse(CrystalPlaces.inHollows(824, 100, 512));
        assertFalse(CrystalPlaces.inHollows(512, 100, 201));
        assertFalse(CrystalPlaces.inHollows(512, 100, 824));
        assertFalse(CrystalPlaces.inHollows(512, 30, 512));
        assertFalse(CrystalPlaces.inHollows(512, 189, 512));
    }

    @Test
    void aWorldValueIsPlacedOnTheMapFromEdgeToEdge() {
        assertEquals(0, CrystalPlaces.mapPos(202, 100));
        assertEquals(100, CrystalPlaces.mapPos(823, 100));
        assertEquals(50, CrystalPlaces.mapPos(512.5, 100));
        assertEquals(31, CrystalPlaces.mapPos(202 + 621 * 0.31, 100));
    }

    @Test
    void aValueOutsideTheWorldIsPressedToTheEdgeOfTheMap() {
        assertEquals(0, CrystalPlaces.mapPos(-500, 100));
        assertEquals(0, CrystalPlaces.mapPos(100, 100));
        assertEquals(100, CrystalPlaces.mapPos(5000, 100));
    }

    @Test
    void theSameWorldValueScalesWithTheSizeOfTheMap() {
        assertEquals(CrystalPlaces.mapPos(700, 200), 2 * CrystalPlaces.mapPos(700, 100), 1);
    }

    // ------------------------------------------------------------------ Sharing

    @Test
    void theSharedMessageIsShortAndHasTheFormOtherModsRead() {
        assertEquals("Jungle Temple: 500, 70, 400", CrystalPlaces.shareText(Place.JUNGLE_TEMPLE, 500, 70, 400));
        assertEquals("Khazad-dûm: 310, 120, 780", CrystalPlaces.shareText(Place.KHAZAD_DUM, 310, 120, 780));
    }
}
