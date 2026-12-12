package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pet level number (request of the user, 1.12., picture of the pet menu "(4/5) Pets"): for pets that are not yet at the maximum level, the level is shown small in the icon. The rule comes
 * from Skyblocker ({@code PetLevelAdder}) and SkyHanni ("Item Number" "Pet level"): no number at the maximum level, and that is 100 - for Golden, Jade and Rose Dragon 200.
 */
class PetLevelNumbersTest {

    // ------------------------------------------------------------------ the level from the name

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
        // A pet at maximum level has a symbol there - the same one that the mod's pet menu reader tolerates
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
        assertEquals(0, PetLevelNumbers.levelOfName("Golden Dragon"), "without a level in the name");
        assertEquals(0, PetLevelNumbers.levelOfName("[Lvl ] Rabbit"), "without a number");
        assertEquals(0, PetLevelNumbers.levelOfName("[Lvl 12345] Rabbit"), "five digits is not a level");
        assertEquals(0, PetLevelNumbers.levelOfName("[Lvl 5]"), "a name has to follow");
        assertEquals(0, PetLevelNumbers.levelOfName("Sell [Lvl 5] Rabbit"), "the level is at the front");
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

    // ------------------------------------------------------------------ type and rarity from the identifier

    @Test
    void theTypeComesFromTheIdWhenItNamesOne() {
        assertEquals("GOLDEN_DRAGON", PetLevelNumbers.typeOfId("GOLDEN_DRAGON;4"));
        assertEquals("ENDER_DRAGON", PetLevelNumbers.typeOfId("ENDER_DRAGON;3"));
        assertNull(PetLevelNumbers.typeOfId("PET"), "without petInfo the identifier names no type");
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

    // ------------------------------------------------------------------ when a number is shown

    @Test
    void belowAHundredEveryPetGetsItsNumberWithoutAskingForTheTable() {
        // Every pet goes to at least one hundred: the table does not have to be there
        assertEquals(1, PetLevelNumbers.shownLevel(1, 0));
        assertEquals(87, PetLevelNumbers.shownLevel(87, 0));
        assertEquals(99, PetLevelNumbers.shownLevel(99, 0));
        assertEquals(99, PetLevelNumbers.shownLevel(99, 100));
        assertEquals(99, PetLevelNumbers.shownLevel(99, 200));
    }

    @Test
    void aPetOnItsHighestLevelOfAHundredGetsNone() {
        assertEquals(0, PetLevelNumbers.shownLevel(100, 100), "an Ender Dragon at 100 is done");
        assertEquals(0, PetLevelNumbers.shownLevel(100, 100));
    }

    @Test
    void aDragonOnAHundredIsNotDoneAndGetsItsNumber() {
        // Golden, Jade and Rose Dragon go up to 200 - the maximum level comes from the table, not from a list of names
        assertEquals(100, PetLevelNumbers.shownLevel(100, 200), "a Golden Dragon at 100 is half done");
        assertEquals(150, PetLevelNumbers.shownLevel(150, 200));
        assertEquals(199, PetLevelNumbers.shownLevel(199, 200));
    }

    @Test
    void aPetOnItsHighestLevelOfTwoHundredGetsNone() {
        assertEquals(0, PetLevelNumbers.shownLevel(200, 200));
    }

    @Test
    void aLevelAboveTheHighestOneGetsNone() {
        assertEquals(0, PetLevelNumbers.shownLevel(150, 100), "beyond that it is overflow, not on the way");
    }

    @Test
    void fromAHundredOnItIsUnknownUntilTheTableIsThere() {
        // Better no number than a wrong one: a Golden Dragon at 100 must not be taken for done just because the table is missing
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

    // ------------------------------------------------------------------ the "Choose Pet" window (since 2.9.3)

    @Test
    void theChoosePetWindowIsRecognisedByItsTitleWithOrWithoutAPageNumber() {
        // The title comes from the user's picture: "(4/5) Choose Pet"
        assertTrue(PetLevelNumbers.isChoosePetTitle("(4/5) Choose Pet"));
        assertTrue(PetLevelNumbers.isChoosePetTitle("(1/1) Choose Pet"));
        assertTrue(PetLevelNumbers.isChoosePetTitle("Choose Pet"));
        assertTrue(PetLevelNumbers.isChoosePetTitle("  (12/20) Choose Pet  "));
    }

    @Test
    void otherWindowsAreNotTheChoosePetWindow() {
        assertFalse(PetLevelNumbers.isChoosePetTitle("(4/5) Pets"), "that is the pet menu");
        assertFalse(PetLevelNumbers.isChoosePetTitle("Pets"));
        assertFalse(PetLevelNumbers.isChoosePetTitle("Choose Pet Item"));
        assertFalse(PetLevelNumbers.isChoosePetTitle("Autopet Rules Choose Pet"));
        assertFalse(PetLevelNumbers.isChoosePetTitle("(4/5) Choose Pets"));
        assertFalse(PetLevelNumbers.isChoosePetTitle(""));
        assertFalse(PetLevelNumbers.isChoosePetTitle(null));
    }

    @Test
    void theLevelIsReadFromTheEquipLineWhenThereIsOne() {
        // As with Skyblocker: the "Equip:" line of the description takes precedence over the name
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
        // An "Equip:" line without a level does not count - then the name applies
        assertEquals("[Lvl 42] Tiger", PetLevelNumbers.choosePetText("[Lvl 42] Tiger", List.of("Equip: Tiger")));
    }

    @Test
    void anExceptionRuleGivesNoNumberBecauseTheEquipLineNamesAnotherPet() {
        // "Except if:" - the "Equip:" line names the rule's pet, not the head; the name is not read then either
        assertNull(PetLevelNumbers.choosePetText("[Lvl 42] Tiger", List.of("Equip: [Lvl 87] Enderman", "Except if:", "Holding a pickaxe")));
        assertNull(PetLevelNumbers.choosePetText("Tiger", List.of("Except if:")));
    }

    @Test
    void aHeadWithoutAnyLevelGivesNone() {
        assertNull(PetLevelNumbers.choosePetText("Close", List.of("Closes this window")));
        assertNull(PetLevelNumbers.choosePetText("Go Back", List.of()));
        assertNull(PetLevelNumbers.choosePetText("", null));
    }

    // ------------------------------------------------------------------ the text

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
