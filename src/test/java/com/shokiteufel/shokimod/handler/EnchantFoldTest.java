package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Inventory > Toggle Enchants: finding the enchantments in a description, and the tap on Shift. The lines are the two items of the user's screenshots (19 December). */
class EnchantFoldTest {

    private static final Set<String> ROD = Set.of("ultimate_flash", "angler", "caster", "corruption", "expertise", "frail", "impaling", "looting", "lure", "magnet", "piscary",
            "quick_bite", "spiked_hook", "tabasco");

    @Test
    void severalEnchantmentsPerLineAreOneParagraph() {
        List<String> plain = List.of("Stiff Giant Fishing Rod", "Damage: +33 (+30)", "Magic Find: +25", "",
                "Flash 5, Angler 6, Caster 6", "Corruption 5, Expertise 10, Frail 7", "Impaling 5, Looting 7, Lure 6", "Magnet 6, Piscary 7, Quick Bite 5", "Spiked Hook 7, Tabasco 3",
                "", "MYTHIC FISHING ROD");
        EnchantFold.Found found = EnchantFold.find(plain, ROD);
        assertEquals(4, found.from());
        assertEquals(9, found.to());
        assertEquals(new EnchantFold.Piece(4, 0, 7, "flash"), found.ultimate());
    }

    @Test
    void oneEnchantmentPerLineWithItsExplanationIsOneParagraphToo() {
        List<String> plain = List.of("Chestplate", "Health: +465 (+60)", "Gemstones: [x] [x]", "",
                "Bobbin' Time 5", "Grants the following stats for each", "bobber within 30 blocks, up to 5", "Growth 5", "Grants +75 Health.", "True Protection 1", "Grants +5 True Defense.",
                "", "Mana Pool III, Mana Regeneration VII", "", "Tiered Bonus: Fireproof (2/2)");
        EnchantFold.Found found = EnchantFold.find(plain, Set.of("ultimate_bobbin_time", "growth", "true_protection", "protection", "rejuvenate"));
        assertEquals(4, found.from());
        assertEquals(11, found.to());
        assertEquals(new EnchantFold.Piece(4, 0, 14, "bobbintime"), found.ultimate());
    }

    /** The user's screenshot, 19 December: another mod writes one enchantment per line, without explanations and without stats above */
    @Test
    void aListRewrittenByAnotherModIsFoldedToo() {
        List<String> plain = List.of("Festive Magma Lord Boots", "", "Bobbin\u2019 Time 5", "Depth Strider 3", "Feather Falling 10", "Growth 5", "Protection 5", "Rejuvenate 5",
                "Vampiric Vitality 4", "", "Blazing Fortune II, Mana Pool I");
        EnchantFold.Found found = EnchantFold.find(plain,
                Set.of("ultimate_bobbin_time", "depth_strider", "feather_falling", "growth", "protection", "rejuvenate", "vampiric_vitality"));
        assertEquals(2, found.from());
        assertEquals(9, found.to());
        assertEquals("bobbintime", found.ultimate().name());
    }

    @Test
    void romanLevelsAnUltimateInTheMiddleAndNoneAtAll() {
        List<String> plain = List.of("Sword", "", "Sharpness VII, Ultimate Wise V", "Looting IV", "", "LEGENDARY SWORD");
        EnchantFold.Found found = EnchantFold.find(plain, Set.of("sharpness", "ultimate_wise", "looting"));
        assertEquals(new EnchantFold.Piece(2, 15, 30, "ultimatewise"), found.ultimate());
        EnchantFold.Found none = EnchantFold.find(plain, Set.of("sharpness", "looting"));
        assertEquals(2, none.from());
        assertNull(none.ultimate());
    }

    @Test
    void anUltimateUnderAnotherNameIsTheFirstPiece() {
        List<String> plain = List.of("Bow", "", "Duplex V, Power VII", "", "RARE BOW");
        assertEquals(new EnchantFold.Piece(2, 0, 8, "duplex"), EnchantFold.find(plain, Set.of("ultimate_reiterate", "power")).ultimate());
    }

    @Test
    void otherParagraphsAreNotEnchantments() {
        assertNull(EnchantFold.find(List.of("Item", "Damage: +5", "", "Ability: Leap V", "Jump far 5", "", "RARE"), Set.of("sharpness", "looting")));
        assertTrue(EnchantFold.pieces("Tiered Bonus: Fireproof (2/2)", 0).isEmpty());
        assertTrue(EnchantFold.pieces("Grants +75 Health.", 0).isEmpty());
        assertEquals(3, EnchantFold.pieces("Flash 5, Angler 6, Caster 6,", 0).size(), "a comma at the end of the line");
    }

    @Test
    void onlyATapOnShiftToggles() {
        EnchantFold.Tap tap = new EnchantFold.Tap();
        assertFalse(tap.update(false, false, 1000));
        assertFalse(tap.update(false, false, 1020));
        assertFalse(tap.update(true, false, 1040), "pressed: nothing yet");
        assertTrue(tap.update(false, false, 1060), "released: a tap");
        assertFalse(tap.update(false, false, 1080));
        // Shift click to move an item
        assertFalse(tap.update(true, false, 1100));
        assertFalse(tap.update(true, true, 1120));
        assertFalse(tap.update(false, false, 1140), "a mouse button in between: not a tap");
        // Arriving over an item with Shift already held
        assertFalse(tap.update(true, false, 5000));
        assertFalse(tap.update(false, false, 5020), "it was held before the pointer came");
    }
}
