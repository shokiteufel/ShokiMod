package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.ItemValue.BazaarPrice;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The price across all IDs (2.10.11): In the Bait Sack "Whale Bait" carries the ID COMMON_HOOK (one auction at 235,000, no Bazaar); WHALE_BAIT from the name has in the Bazaar 8,888
 * (instant sell) and 9,494.9 (sell order). The Bazaar of a later ID takes precedence over the BIN of an earlier one.
 */
class ShopPricesAcrossTest {

    private static final Map<String, BazaarPrice> BAZAAR = Map.of("WHALE_BAIT", new BazaarPrice(8_888.0, 9_494.9));
    private static final Map<String, Double> BIN = Map.of("COMMON_HOOK", 235_000.0, "RARE_THING", 1_000_000.0);
    private static final List<String> WHALE = List.of("COMMON_HOOK", "WHALE_BAIT");

    private static double across(List<String> ids, boolean auction, boolean sellOffer) {
        return ShopPrices.priceAcross(ids, auction, sellOffer, BAZAAR::get, BIN::get, id -> -1.0);
    }

    @Test
    void theBazaarOfALaterIdBeatsTheAuctionOfAnEarlierOneEvenWithTheAuctionAllowed() {
        assertEquals(9_494.9, across(WHALE, true, true), "Sell Order: not 235,000");
        assertEquals(8_888.0, across(WHALE, true, false), "Insta Sell");
    }

    @Test
    void itIsTheSameWithTheAuctionOff() {
        assertEquals(9_494.9, across(WHALE, false, true));
        assertEquals(8_888.0, across(WHALE, false, false));
    }

    @Test
    void theOrderOfTheIdsDoesNotMatterForTheBazaar() {
        assertEquals(9_494.9, across(List.of("WHALE_BAIT", "COMMON_HOOK"), true, true));
    }

    @Test
    void withoutAnyBazaarPriceTheAuctionCountsOnlyOnRequest() {
        assertEquals(235_000.0, across(List.of("COMMON_HOOK"), true, true));
        assertEquals(-1.0, across(List.of("COMMON_HOOK"), false, true));
    }

    @Test
    void theAuctionFallsBackInTheOrderOfTheIds() {
        assertEquals(235_000.0, across(List.of("COMMON_HOOK", "RARE_THING"), true, false));
        assertEquals(1_000_000.0, across(List.of("RARE_THING", "COMMON_HOOK"), true, false));
    }

    @Test
    void aGemPriceBeatsEverythingElse() {
        double price = ShopPrices.priceAcross(List.of("COMMON_HOOK", "ROUGH_RUBY_GEM"), true, true, BAZAAR::get, BIN::get, id -> id.equals("ROUGH_RUBY_GEM") ? 4.4 : -1.0);
        assertEquals(4.4, price);
    }

    @Test
    void emptyAndBlankIdsAreSkippedAndNothingGivesNoPrice() {
        assertEquals(-1.0, across(null, true, true));
        assertEquals(-1.0, across(List.of(), true, true));
        assertEquals(-1.0, across(java.util.Arrays.asList(null, " ", "UNKNOWN"), true, true));
        assertEquals(9_494.9, across(java.util.Arrays.asList(null, " ", "WHALE_BAIT"), true, true));
    }
}
