package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.ItemValue.BazaarPrice;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Der Preis ueber alle Kennungen (2.10.11): Im Bait Sack traegt "Whale Bait" die Kennung COMMON_HOOK (eine Auktion zu 235.000, kein Basar); WHALE_BAIT aus dem Namen hat im Basar 8.888
 * (Sofortverkauf) und 9.494,9 (Verkaufsorder). Der Basar einer spaeteren Kennung geht der BIN einer frueheren vor.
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
        assertEquals(9_494.9, across(WHALE, true, true), "Sell Order: nicht 235.000");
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
