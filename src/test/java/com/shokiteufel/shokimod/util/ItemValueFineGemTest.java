package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Die Fine-Hilfen fuer den Edelstein-Sack (2.9.19) */
class ItemValueFineGemTest {

    @Test
    void everyOfTheThreeGradesMapsToTheFineIdOfItsKind() {
        assertEquals("FINE_RUBY_GEM", ItemValue.fineGemId("ROUGH_RUBY_GEM", null));
        assertEquals("FINE_RUBY_GEM", ItemValue.fineGemId("FLAWED_RUBY_GEM", null));
        assertEquals("FINE_RUBY_GEM", ItemValue.fineGemId("FINE_RUBY_GEM", null));
    }

    @Test
    void theIdBeatsTheName() {
        assertEquals("FINE_JADE_GEM", ItemValue.fineGemId("ROUGH_JADE_GEM", "Rough Amber Gemstone"));
    }

    @Test
    void theNameIsTheFallback() {
        assertEquals("FINE_TOPAZ_GEM", ItemValue.fineGemId(null, "Flawed Topaz Gemstone"));
        assertEquals("FINE_TOPAZ_GEM", ItemValue.fineGemId("SOMETHING", "Fine Topaz Gemstones"));
        assertEquals("FINE_ONYX_GEM", ItemValue.fineGemId(null, "  Rough Onyx Gemstone "));
    }

    @Test
    void everythingElseIsNoSackGem() {
        assertNull(ItemValue.fineGemId("ENCHANTED_COAL", "Enchanted Coal"));
        assertNull(ItemValue.fineGemId("FLAWLESS_RUBY_GEM", "Flawless Ruby Gemstone"));
        assertNull(ItemValue.fineGemId("PERFECT_RUBY_GEM", "Perfect Ruby Gemstone"));
        assertNull(ItemValue.fineGemId(null, null));
        assertNull(ItemValue.fineGemId("", ""));
    }

    @Test
    void theNameFollowsTheFineId() {
        assertEquals("Fine Amethyst Gemstone", ItemValue.fineGemName("FINE_AMETHYST_GEM"));
        assertEquals("Fine Aquamarine Gemstone", ItemValue.fineGemName("FINE_AQUAMARINE_GEM"));
        assertNull(ItemValue.fineGemName("ROUGH_AMETHYST_GEM"), "nur die Fine-Stufe hat diesen Namen");
        assertNull(ItemValue.fineGemName(null));
        assertNull(ItemValue.fineGemName("ENCHANTED_COAL"));
    }

    @Test
    void roughIsCountedInWholeFineLikeHypixelDoes() {
        assertEquals(20_040L, ItemValue.fineCountOfRough(128_261_961L));
        assertEquals(1L, ItemValue.fineCountOfRough(6_400L));
        assertEquals(0L, ItemValue.fineCountOfRough(6_399L));
        assertEquals(0L, ItemValue.fineCountOfRough(0L));
        assertEquals(0L, ItemValue.fineCountOfRough(-5L));
    }
}
