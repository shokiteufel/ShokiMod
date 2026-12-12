package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.garden.VisitorDecision;
import com.shokiteufel.shokimod.garden.VisitorOffer;
import com.shokiteufel.shokimod.util.ShopValue;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Garden currency has been called Brass instead of Copper since 08.12. (2.14.4). */
class BrassCurrencyTest {

    @Test
    void theAcceptOfferTooltipIsRead() {
        // The lines from the user's picture
        VisitorOffer.Parsed offer = VisitorOffer.parse(List.of("Items Required:", " Enchanted Sugar x727", "", "Rewards:",
                " +14k Farming XP", " +30 Garden Experience", " +115 Brass", " +10 Bits", " +10x Diamond Essence", " Fine Flour x3", "", "Click to give!"));
        assertTrue(offer.hasCopper());
        assertEquals(115, offer.copper());
        assertEquals(30, offer.gardenExp());
        assertEquals(6, VisitorChat.copperLineIndex(List.of("Accept Offer", "Items Required:", " Enchanted Sugar x727", "", "Rewards:", " +14k Farming XP", " +115 Brass")));
    }

    @Test
    void theRewardLineInTheChatIsRead() {
        VisitorChat.Reward reward = VisitorChat.parseReward("+115 Brass");
        assertTrue(VisitorChat.isCopper(reward));
        assertTrue(VisitorChat.isAmountOnly(reward.name()));
        assertTrue(VisitorChat.isCopper(VisitorChat.parseReward("+27 Copper")), "the old spelling still counts");
        assertFalse(VisitorChat.isCopper(VisitorChat.parseReward("Copper Dye")));
        assertTrue(VisitorChat.perCopperSuffix(6543).contains("coins/brass"));
    }

    @Test
    void theShopCurrencyIsRecognised() {
        assertTrue(ShopValue.Currency.COPPER.matches("Brass"), "'Brass' becomes 'bras' in the comparison");
        assertTrue(ShopValue.Currency.COPPER.matches("§cBrass"));
        assertTrue(ShopValue.Currency.COPPER.matches("Copper"));
        assertFalse(ShopValue.Currency.COPPER.matches("Brass Ingot"));
        assertEquals("Brass", ShopValue.Currency.COPPER.label());
    }

    @Test
    void theBlockReasonSaysBrass() {
        assertEquals("Cheap Brass", VisitorDecision.BlockReason.CHEAP_COPPER.description());
        assertEquals("Expensive Brass", VisitorDecision.BlockReason.EXPENSIVE_COPPER.description());
    }
}
