package com.shokiteufel.shokimod.garden;

import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Since 2.5.15: "Visitors' Gratitude" blocked nothing although the reward and the blocking were on (report from the user with a picture of "Accept Offer"). Two things
 * were possible causes and both are fixed: the heart after the reward ("Visitors' Gratitude ♥") was only recognized as U+2764, not as U+2665 or with
 * variation characters; and whoever turned the reward on only after the first read of the visitor waited until the text changed.
 */
class VisitorRewardHeartTest {

    private static final String HEART_BLACK_HEART = "❤";
    private static final String HEART_SUIT = "♥";
    private static final String HEART_WITH_VARIANT = "❤️";

    /** The text of "Accept Offer" in the user's picture, without color codes; {@code heart} is placed after the three rewards with a heart */
    private static List<String> lore(String heart) {
        return List.of("Items Required:", "Enchanted Baked Potato x9", "", "Rewards:", "+68.5k Farming XP", "+75 Garden Experience", "+476 Copper " + heart,
                "+10 Bits", "Visitors' Gratitude " + heart, "Hypercharge Chip " + heart, "", "Missing items to accept!");
    }

    private static final double NO_PRICE = -1.0;

    // ---- the character ----

    @Test
    void aHeartInAnySpellingIsNotPartOfTheRewardName() {
        for (String heart : List.of(HEART_BLACK_HEART, HEART_SUIT, HEART_WITH_VARIANT, "♥️", "♡", "❣")) {
            assertSame(VisitorReward.VISITORS_GRATITUDE, VisitorReward.byName("Visitors' Gratitude " + heart), "Heart U+" + Integer.toHexString(heart.codePointAt(0)));
            assertSame(VisitorReward.HYPERCHARGE_CHIP, VisitorReward.byName("Hypercharge Chip " + heart));
            assertSame(VisitorReward.VISITORS_GRATITUDE, VisitorReward.byName("Visitors' Gratitude" + heart), "also without a space before it");
        }
    }

    @Test
    void colourCodesProtectedSpacesAndSeveralMarkersDoNotDisturb() {
        assertSame(VisitorReward.VISITORS_GRATITUDE, VisitorReward.byName("§fVisitors' Gratitude §d" + HEART_SUIT));
        assertSame(VisitorReward.VISITORS_GRATITUDE, VisitorReward.byName("Visitors' Gratitude " + HEART_SUIT + " "));
        assertSame(VisitorReward.VISITORS_GRATITUDE, VisitorReward.byName("Visitors' Gratitude " + HEART_SUIT + " " + HEART_BLACK_HEART));
        assertSame(VisitorReward.VISITORS_GRATITUDE, VisitorReward.byName("Visitors’ Gratitude " + HEART_SUIT), "the typographic apostrophe still counts");
    }

    @Test
    void realNamesAreLeftAlone() {
        assertSame(VisitorReward.DEDICATION, VisitorReward.byName("Dedication IV"));
        assertSame(VisitorReward.HARVEST_HARBINGER, VisitorReward.byName("Harvest Harbinger V"));
        assertSame(VisitorReward.VOTER_BADGE, VisitorReward.byName("Voter's Badge"));
        assertSame(VisitorReward.OVERGROWN_GRASS, VisitorReward.byName("Overgrown Grass"));
        assertNull(VisitorReward.byName("Enchanted Carrot " + HEART_SUIT), "a heart does not turn a name into a reward");
    }

    @Test
    void stripMarkerOnlyTakesSymbolsFromTheEnd() {
        assertEquals("Click to give!", VisitorOffer.stripMarker("Click to give!"));
        assertEquals("Rewards:", VisitorOffer.stripMarker("Rewards:"));
        assertEquals("Items Required:", VisitorOffer.stripMarker("Items Required:"));
        assertEquals("+476 Copper", VisitorOffer.stripMarker("+476 Copper " + HEART_SUIT));
        assertEquals("Enchanted Baked Potato x9", VisitorOffer.stripMarker("Enchanted Baked Potato x9"));
        assertEquals("", VisitorOffer.stripMarker(HEART_SUIT));
        assertEquals("", VisitorOffer.stripMarker(""));
        assertEquals("", VisitorOffer.stripMarker(null));
        // A heart in the middle of the text stays (only the end counts)
        assertEquals("A " + HEART_SUIT + " B", VisitorOffer.stripMarker("A " + HEART_SUIT + " B"));
    }

    // ---- the offer from the picture ----

    @Test
    void theOfferOfTheScreenshotIsReadWithEitherHeart() {
        for (String heart : List.of(HEART_BLACK_HEART, HEART_SUIT, HEART_WITH_VARIANT)) {
            VisitorOffer.Parsed offer = VisitorOffer.parse(lore(heart));
            assertEquals(java.util.Map.of("Enchanted Baked Potato", 9), offer.required());
            assertEquals(476, offer.copper(), "the heart after Copper does not matter");
            assertEquals(75, offer.gardenExp());
            assertEquals(false, offer.readyToGive(), "items are missing");
            List<String> names = offer.rewards().stream().map(VisitorOffer.ItemAmount::name).toList();
            assertTrue(names.contains("Visitors' Gratitude"), names.toString());
            assertTrue(names.contains("Hypercharge Chip"), names.toString());
            assertTrue(names.stream().noneMatch(n -> n.contains(HEART_SUIT) || n.contains(HEART_BLACK_HEART)), "no heart in the name: " + names);
        }
    }

    @Test
    void bothRewardsOfTheScreenshotAreWarnedWhenChosen() {
        ModConfig.GardenRewardWarningCategory c = new ModConfig.GardenRewardWarningCategory();
        c.rewardVisitorsGratitude = true;
        c.rewardHyperchargeChip = true;
        for (String heart : List.of(HEART_BLACK_HEART, HEART_SUIT, HEART_WITH_VARIANT)) {
            VisitorOffer.Parsed offer = VisitorOffer.parse(lore(heart));
            List<String> names = offer.rewards().stream().map(VisitorOffer.ItemAmount::name).toList();
            assertEquals(List.of(VisitorReward.VISITORS_GRATITUDE, VisitorReward.HYPERCHARGE_CHIP), VisitorDecision.warnedRewards(names, c));
        }
    }

    // ---- the selection only after reading ----

    @Test
    void aRewardSwitchedOnAfterTheFirstReadingCountsAtTheNextOne() {
        ModConfig.GardenRewardWarningCategory c = new ModConfig.GardenRewardWarningCategory();
        c.preventRefusing = true;
        VisitorBook.Entry entry = new VisitorBook().getOrCreate("Jacob");
        List<String> lore = lore(HEART_SUIT);

        // First read: the reward is not selected, nothing is blocked
        entry.applyOffer(lore, VisitorOffer.parse(lore), name -> NO_PRICE, 5.0, c);
        entry.decide(VisitorDecision.rulesOf(c));
        assertTrue(entry.warned().isEmpty());
        assertNull(entry.block());

        // Now the player turns it on; same text, same window
        c.rewardVisitorsGratitude = true;
        List<VisitorReward> fresh = entry.applyOffer(lore, VisitorOffer.parse(lore), name -> NO_PRICE, 5.0, c);
        entry.decide(VisitorDecision.rulesOf(c));
        assertEquals(List.of(VisitorReward.VISITORS_GRATITUDE), entry.warned(), "the new selection applies, even if the text is the same");
        assertTrue(fresh.isEmpty(), "nothing new is reported in the process");
        assertEquals(VisitorDecision.BlockReason.RARE_REWARD, entry.block(), "declining is blocked");

        // And off again: the block goes along with it
        c.rewardVisitorsGratitude = false;
        entry.applyOffer(lore, VisitorOffer.parse(lore), name -> NO_PRICE, 5.0, c);
        entry.decide(VisitorDecision.rulesOf(c));
        assertTrue(entry.warned().isEmpty());
        assertNull(entry.block());
    }

    @Test
    void aSecondChosenRewardIsAddedToTheWarnedOnesOfTheSameOffer() {
        ModConfig.GardenRewardWarningCategory c = new ModConfig.GardenRewardWarningCategory();
        c.rewardVisitorsGratitude = true;
        VisitorBook.Entry entry = new VisitorBook().getOrCreate("Jacob");
        List<String> lore = lore(HEART_SUIT);
        entry.applyOffer(lore, VisitorOffer.parse(lore), name -> NO_PRICE, 5.0, c);
        assertEquals(List.of(VisitorReward.VISITORS_GRATITUDE), entry.warned());
        c.rewardHyperchargeChip = true;
        entry.applyOffer(lore, VisitorOffer.parse(lore), name -> NO_PRICE, 5.0, c);
        assertEquals(List.of(VisitorReward.VISITORS_GRATITUDE, VisitorReward.HYPERCHARGE_CHIP), entry.warned());
    }
}
