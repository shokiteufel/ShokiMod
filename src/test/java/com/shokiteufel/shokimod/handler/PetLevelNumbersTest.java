package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pet level number (Wunsch des Users, 1.12., Bild des Pet-Menues "(4/5) Pets"): bei Pets, die noch nicht auf der Hoechststufe sind, steht die Stufe klein im Icon. Die Regel kommt
 * von Skyblocker ({@code PetLevelAdder}) und SkyHanni ("Item Number" "Pet level"): keine Zahl bei der Hoechststufe, und die ist 100 - bei Golden, Jade und Rose Dragon 200.
 */
class PetLevelNumbersTest {

    // ------------------------------------------------------------------ die Stufe aus dem Namen

    @Test
    void theLevelIsReadFromTheNameOfAPet() {
        assertEquals(87, PetLevelNumbers.levelOfName("[Lvl 87] Enderman"));
        assertEquals(1, PetLevelNumbers.levelOfName("[Lvl 1] Squid"));
        assertEquals(100, PetLevelNumbers.levelOfName("[Lvl 100] Tiger"));
        assertEquals(150, PetLevelNumbers.levelOfName("[Lvl 150] Golden Dragon"));
        assertEquals(200, PetLevelNumbers.levelOfName("[Lvl 200] Golden Dragon"));
    }

    @Test
    void aFavouriteWithAStarInFrontIsReadToo() {
        assertEquals(100, PetLevelNumbers.levelOfName("★ [Lvl 100] Ammonite ✦"));
        assertEquals(42, PetLevelNumbers.levelOfName("★ [Lvl 42] Ender Dragon"));
    }

    @Test
    void aMarkBehindTheNumberDoesNotStop() {
        // Bei einem Pet auf Hoechststufe steht dort ein Zeichen - dasselbe, das der Pet-Menue-Leser der Mod duldet
        assertEquals(100, PetLevelNumbers.levelOfName("[Lvl 100✦] Golden Dragon"));
        assertEquals(100, PetLevelNumbers.levelOfName("[Lvl 100✦] Tiger"));
    }

    @Test
    void spacesAtTheEdgeDoNotMatter() {
        assertEquals(5, PetLevelNumbers.levelOfName("  [Lvl 5] Rabbit  "));
    }

    @Test
    void aNameThatIsNoPetGivesNone() {
        assertEquals(0, PetLevelNumbers.levelOfName(null));
        assertEquals(0, PetLevelNumbers.levelOfName(""));
        assertEquals(0, PetLevelNumbers.levelOfName("Pets"));
        assertEquals(0, PetLevelNumbers.levelOfName("Enchanted Book"));
        assertEquals(0, PetLevelNumbers.levelOfName("Golden Dragon"), "ohne Stufe im Namen");
        assertEquals(0, PetLevelNumbers.levelOfName("[Lvl ] Rabbit"), "ohne Zahl");
        assertEquals(0, PetLevelNumbers.levelOfName("[Lvl 12345] Rabbit"), "fuenfstellig ist keine Stufe");
        assertEquals(0, PetLevelNumbers.levelOfName("[Lvl 5]"), "es muss ein Name folgen");
        assertEquals(0, PetLevelNumbers.levelOfName("Sell [Lvl 5] Rabbit"), "die Stufe steht vorn");
        assertEquals(0, PetLevelNumbers.levelOfName("Close"));
    }

    @Test
    void theNameOfThePetIsTheTextBehindTheLevel() {
        assertEquals("Enderman", PetLevelNumbers.petNameOf("[Lvl 87] Enderman"));
        assertEquals("Ammonite ✦", PetLevelNumbers.petNameOf("★ [Lvl 100] Ammonite ✦"));
        assertEquals("Golden Dragon", PetLevelNumbers.petNameOf("[Lvl 100✦] Golden Dragon"));
        assertEquals("", PetLevelNumbers.petNameOf("Pets"));
        assertEquals("", PetLevelNumbers.petNameOf(null));
    }

    // ------------------------------------------------------------------ Art und Seltenheit aus der Kennung

    @Test
    void theTypeComesFromTheIdWhenItNamesOne() {
        assertEquals("GOLDEN_DRAGON", PetLevelNumbers.typeOfId("GOLDEN_DRAGON;4"));
        assertEquals("ENDER_DRAGON", PetLevelNumbers.typeOfId("ENDER_DRAGON;3"));
        assertNull(PetLevelNumbers.typeOfId("PET"), "ohne petInfo nennt die Kennung keine Art");
        assertNull(PetLevelNumbers.typeOfId(null));
        assertNull(PetLevelNumbers.typeOfId(""));
        assertNull(PetLevelNumbers.typeOfId(";4"));
    }

    @Test
    void theRarityComesFromTheId() {
        assertEquals("COMMON", PetLevelNumbers.rarityOfId("TIGER;0"));
        assertEquals("UNCOMMON", PetLevelNumbers.rarityOfId("TIGER;1"));
        assertEquals("RARE", PetLevelNumbers.rarityOfId("TIGER;2"));
        assertEquals("EPIC", PetLevelNumbers.rarityOfId("TIGER;3"));
        assertEquals("LEGENDARY", PetLevelNumbers.rarityOfId("GOLDEN_DRAGON;4"));
        assertEquals("MYTHIC", PetLevelNumbers.rarityOfId("BAL;5"));
    }

    @Test
    void withoutARarityInTheIdItIsCommon() {
        assertEquals("COMMON", PetLevelNumbers.rarityOfId(null));
        assertEquals("COMMON", PetLevelNumbers.rarityOfId("PET"));
        assertEquals("COMMON", PetLevelNumbers.rarityOfId("TIGER;"));
        assertEquals("COMMON", PetLevelNumbers.rarityOfId("TIGER;x"));
        assertEquals("COMMON", PetLevelNumbers.rarityOfId("TIGER;9"));
    }

    // ------------------------------------------------------------------ wann eine Zahl steht

    @Test
    void belowAHundredEveryPetGetsItsNumberWithoutAskingForTheTable() {
        // Jedes Pet geht mindestens bis hundert: die Tabelle muss nicht da sein
        assertEquals(1, PetLevelNumbers.shownLevel(1, 0));
        assertEquals(87, PetLevelNumbers.shownLevel(87, 0));
        assertEquals(99, PetLevelNumbers.shownLevel(99, 0));
        assertEquals(99, PetLevelNumbers.shownLevel(99, 100));
        assertEquals(99, PetLevelNumbers.shownLevel(99, 200));
    }

    @Test
    void aPetOnItsHighestLevelOfAHundredGetsNone() {
        assertEquals(0, PetLevelNumbers.shownLevel(100, 100), "ein Ender Dragon auf 100 ist fertig");
        assertEquals(0, PetLevelNumbers.shownLevel(100, 100));
    }

    @Test
    void aDragonOnAHundredIsNotDoneAndGetsItsNumber() {
        // Golden, Jade und Rose Dragon gehen bis 200 - die Hoechststufe kommt aus der Tabelle, nicht aus einer Namensliste
        assertEquals(100, PetLevelNumbers.shownLevel(100, 200), "ein Golden Dragon auf 100 ist halb fertig");
        assertEquals(150, PetLevelNumbers.shownLevel(150, 200));
        assertEquals(199, PetLevelNumbers.shownLevel(199, 200));
    }

    @Test
    void aPetOnItsHighestLevelOfTwoHundredGetsNone() {
        assertEquals(0, PetLevelNumbers.shownLevel(200, 200));
    }

    @Test
    void aLevelAboveTheHighestOneGetsNone() {
        assertEquals(0, PetLevelNumbers.shownLevel(150, 100), "darueber hinaus ist es Ueberschuss, nicht unterwegs");
    }

    @Test
    void fromAHundredOnItIsUnknownUntilTheTableIsThere() {
        // Lieber keine Zahl als eine falsche: ein Golden Dragon auf 100 darf nicht fuer fertig gehalten werden, nur weil die Tabelle fehlt
        assertEquals(PetLevelNumbers.UNKNOWN, PetLevelNumbers.shownLevel(100, 0));
        assertEquals(PetLevelNumbers.UNKNOWN, PetLevelNumbers.shownLevel(150, 0));
        assertEquals(PetLevelNumbers.UNKNOWN, PetLevelNumbers.shownLevel(200, 0));
        assertEquals(PetLevelNumbers.UNKNOWN, PetLevelNumbers.shownLevel(100, -1));
    }

    @Test
    void noLevelGivesNoNumber() {
        assertEquals(0, PetLevelNumbers.shownLevel(0, 100));
        assertEquals(0, PetLevelNumbers.shownLevel(-5, 100));
        assertEquals(0, PetLevelNumbers.shownLevel(PetLevelNumbers.MAX_TEXT + 1, 100000));
    }

    // ------------------------------------------------------------------ das Fenster "Choose Pet" (seit 2.9.3)

    @Test
    void theChoosePetWindowIsRecognisedByItsTitleWithOrWithoutAPageNumber() {
        // Der Titel stammt vom Bild des Users: "(4/5) Choose Pet"
        assertTrue(PetLevelNumbers.isChoosePetTitle("(4/5) Choose Pet"));
        assertTrue(PetLevelNumbers.isChoosePetTitle("(1/1) Choose Pet"));
        assertTrue(PetLevelNumbers.isChoosePetTitle("Choose Pet"));
        assertTrue(PetLevelNumbers.isChoosePetTitle("  (12/20) Choose Pet  "));
    }

    @Test
    void otherWindowsAreNotTheChoosePetWindow() {
        assertFalse(PetLevelNumbers.isChoosePetTitle("(4/5) Pets"), "das ist das Pet-Menue");
        assertFalse(PetLevelNumbers.isChoosePetTitle("Pets"));
        assertFalse(PetLevelNumbers.isChoosePetTitle("Choose Pet Item"));
        assertFalse(PetLevelNumbers.isChoosePetTitle("Autopet Rules Choose Pet"));
        assertFalse(PetLevelNumbers.isChoosePetTitle("(4/5) Choose Pets"));
        assertFalse(PetLevelNumbers.isChoosePetTitle(""));
        assertFalse(PetLevelNumbers.isChoosePetTitle(null));
    }

    @Test
    void theLevelIsReadFromTheEquipLineWhenThereIsOne() {
        // Wie bei Skyblocker: Die Zeile "Equip:" der Beschreibung geht dem Namen vor
        assertEquals("[Lvl 87] Enderman", PetLevelNumbers.choosePetText("Enderman", List.of("Pet rule", "Equip: [Lvl 87] Enderman", "Click to choose")));
        assertEquals(87, PetLevelNumbers.levelOfName(PetLevelNumbers.choosePetText("Enderman", List.of("Equip: [Lvl 87] Enderman"))));
        assertEquals("★ [Lvl 100] Golden Dragon", PetLevelNumbers.choosePetText("Golden Dragon", List.of("Equip: ★ [Lvl 100] Golden Dragon")));
        assertEquals("Golden Dragon", PetLevelNumbers.petNameOf(PetLevelNumbers.choosePetText("Golden Dragon", List.of("Equip: ★ [Lvl 100] Golden Dragon"))));
    }

    @Test
    void withoutAnEquipLineTheNameOfTheHeadIsRead() {
        assertEquals("[Lvl 42] Tiger", PetLevelNumbers.choosePetText("[Lvl 42] Tiger", List.of("Click to choose")));
        assertEquals("[Lvl 42] Tiger", PetLevelNumbers.choosePetText("[Lvl 42] Tiger", List.of()));
        assertEquals("[Lvl 42] Tiger", PetLevelNumbers.choosePetText("[Lvl 42] Tiger", null));
        // Eine Zeile "Equip:" ohne Stufe zaehlt nicht - dann gilt der Name
        assertEquals("[Lvl 42] Tiger", PetLevelNumbers.choosePetText("[Lvl 42] Tiger", List.of("Equip: Tiger")));
    }

    @Test
    void anExceptionRuleGivesNoNumberBecauseTheEquipLineNamesAnotherPet() {
        // "Except if:" - die Zeile "Equip:" nennt das Pet der Regel, nicht den Kopf; auch der Name wird dann nicht gelesen
        assertNull(PetLevelNumbers.choosePetText("[Lvl 42] Tiger", List.of("Equip: [Lvl 87] Enderman", "Except if:", "Holding a pickaxe")));
        assertNull(PetLevelNumbers.choosePetText("Tiger", List.of("Except if:")));
    }

    @Test
    void aHeadWithoutAnyLevelGivesNone() {
        assertNull(PetLevelNumbers.choosePetText("Close", List.of("Closes this window")));
        assertNull(PetLevelNumbers.choosePetText("Go Back", List.of()));
        assertNull(PetLevelNumbers.choosePetText("", null));
    }

    // ------------------------------------------------------------------ der Text

    @Test
    void theTextIsReadyForEveryLevelAndNullOutsideTheRange() {
        assertEquals("1", PetLevelNumbers.textOf(1));
        assertEquals("87", PetLevelNumbers.textOf(87));
        assertEquals("100", PetLevelNumbers.textOf(100));
        assertEquals("199", PetLevelNumbers.textOf(199));
        assertEquals("999", PetLevelNumbers.textOf(PetLevelNumbers.MAX_TEXT));
        assertNull(PetLevelNumbers.textOf(0));
        assertNull(PetLevelNumbers.textOf(PetLevelNumbers.UNKNOWN));
        assertNull(PetLevelNumbers.textOf(PetLevelNumbers.MAX_TEXT + 1));
    }

    @Test
    void theSameTextObjectComesBackSoNothingIsBuiltWhileDrawing() {
        assertSame(PetLevelNumbers.textOf(87), PetLevelNumbers.textOf(87));
    }
}
