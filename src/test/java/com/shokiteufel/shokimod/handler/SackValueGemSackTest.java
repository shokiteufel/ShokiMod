package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The gemstone sack (2.9.19): "Stored:" there names the total Rough count, whichever filter is selected. With the filter "Fine", Sack value showed 128 million "Fine Aquamarine" for 4914 billion -
 * the Rough number was multiplied by the Fine price.
 */
class SackValueGemSackTest {

    @Test
    void theNumberOfTheUserIsTwentyThousandFineNotOneHundredTwentyEightMillion() {
        SackValue.Stack stack = SackValue.fineGem(11, "FINE_AQUAMARINE_GEM", "Fine Aquamarine Gemstone", 128_261_961L);
        assertNotNull(stack);
        assertEquals(20_040L, stack.amount(), "128,261,961 Rough = 20,040 Fine, like Hypixel's Sell Sacks Now");
        assertEquals("Fine Aquamarine Gemstone", stack.name());
        assertEquals(List.of("FINE_AQUAMARINE_GEM"), stack.ids(), "the Fine price counts, without dividing");
        assertEquals("§9", stack.colour());
        assertEquals(11, stack.slot());
    }

    @Test
    void everyFilterGivesTheSameResultBecauseTheStoredNumberDoesNotChange() {
        SackValue.Stack rough = SackValue.fineGem(1, "ROUGH_SAPPHIRE_GEM", "Rough Sapphire Gemstone", 19_001_939L);
        SackValue.Stack flawed = SackValue.fineGem(1, "FLAWED_SAPPHIRE_GEM", "Flawed Sapphire Gemstone", 19_001_939L);
        SackValue.Stack fine = SackValue.fineGem(1, "FINE_SAPPHIRE_GEM", "Fine Sapphire Gemstone", 19_001_939L);
        assertEquals(rough, flawed);
        assertEquals(flawed, fine);
        assertEquals(2_969L, fine.amount());
    }

    @Test
    void withoutAnIdTheNameDecides() {
        SackValue.Stack stack = SackValue.fineGem(3, null, "Rough Ruby Gemstone", 6_400L);
        assertNotNull(stack);
        assertEquals(1L, stack.amount());
        assertEquals(List.of("FINE_RUBY_GEM"), stack.ids());
        assertEquals("Fine Ruby Gemstone", stack.name());
    }

    @Test
    void lessThanOneFineIsAmountZero() {
        assertEquals(0L, SackValue.fineGem(3, "ROUGH_JADE_GEM", "Rough Jade Gemstone", 6_399L).amount());
        assertEquals(0L, SackValue.fineGem(3, "ROUGH_JADE_GEM", "Rough Jade Gemstone", 0L).amount());
    }

    @Test
    void otherItemsAreNotTouched() {
        assertNull(SackValue.fineGem(1, "ENCHANTED_COAL", "Enchanted Coal", 1_000_000L));
        assertNull(SackValue.fineGem(1, null, "Raw Salmon", 100L));
        assertNull(SackValue.fineGem(1, null, null, 100L));
        assertNull(SackValue.fineGem(1, "PERFECT_RUBY_GEM", "Perfect Ruby Gemstone", 100L), "Perfect is not in the sack");
        assertNull(SackValue.fineGem(1, "FLAWLESS_RUBY_GEM", "Flawless Ruby Gemstone", 100L));
    }
}
