package com.shokiteufel.shokimod.util;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.shokiteufel.shokimod.util.ItemValue.BazaarPrice;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Instant sell comes from the buy orders, not from quick_status.sellPrice (2.13.17, Packmaster Shard). */
class BazaarBookTest {

    /** The API's response for the Packmaster Shard of 8.12.2026 (the top rows) */
    private static final String PACKMASTER = """
            {"products":{"SHARD_PACKMASTER":{
              "sell_summary":[
                {"amount":23,"pricePerUnit":4330852.4},{"amount":1,"pricePerUnit":4330852.3},{"amount":20,"pricePerUnit":4330852.2},{"amount":19,"pricePerUnit":4330851.8},
                {"amount":1,"pricePerUnit":4243001.9},{"amount":1,"pricePerUnit":4243001.7},{"amount":1,"pricePerUnit":4243001.5},{"amount":2,"pricePerUnit":4243001.3}],
              "buy_summary":[{"amount":1,"pricePerUnit":9999999.7},{"amount":2,"pricePerUnit":9999999.8}],
              "quick_status":{"sellPrice":235381.1,"buyPrice":9999999.7}}}}
            """;

    private static BazaarPrice parsed(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        return ItemValue.parseBazaar(root).values().iterator().next();
    }

    @Test
    void thePackmasterShardIsWorthWhatTheTopOrdersPay() {
        BazaarPrice p = parsed(PACKMASTER);
        assertEquals(4_330_852.4, p.instantSell(), 0.001, "previously the average 235,381 was here");
        assertEquals(4_330_852.4, p.instantSellFor(2), 0.001, "two pieces fit into the top order");
        assertEquals(8_661_704.8, p.instantSellFor(2) * 2, 0.01);
        assertEquals(4_330_852.4, p.highestBid(), 0.001);
        assertEquals(9_999_999.7, p.sellOrder(), 0.001, "the sell order stays as it was");
    }

    @Test
    void aLargeAmountDoesNotGetTheTopPriceForEveryPiece() {
        BazaarPrice p = parsed(PACKMASTER);
        double perUnit = p.instantSellFor(1000);
        assertTrue(perUnit < 600_000, "68 pieces at over 4 million, the rest far cheaper: " + perUnit);
        assertTrue(perUnit > 235_381.1, "but more than the average: " + perUnit);
    }

    @Test
    void theOrdersAreWalkedFromTheTopDown() {
        BazaarBook book = BazaarBook.of(new double[] {100, 60, 20}, new long[] {2, 3, 5}, 0);
        assertNotNull(book);
        assertEquals(100.0, book.top());
        assertEquals(100.0, book.perUnit(0), "without an amount the highest order");
        assertEquals(100.0, book.perUnit(1));
        assertEquals(100.0, book.perUnit(2));
        assertEquals((200 + 60) / 3.0, book.perUnit(3), 0.0001);
        assertEquals((200 + 180 + 100) / 10.0, book.perUnit(10), 0.0001);
    }

    @Test
    void whatGoesBeyondTheLinesCountsAtMostAtTheAverage() {
        BazaarBook cheaperAverage = BazaarBook.of(new double[] {100, 60}, new long[] {1, 1}, 10);
        assertEquals((100 + 60 + 2 * 10) / 4.0, cheaperAverage.perUnit(4), 0.0001);
        BazaarBook higherAverage = BazaarBook.of(new double[] {100, 60}, new long[] {1, 1}, 90);
        assertEquals((100 + 60 + 2 * 60) / 4.0, higherAverage.perUnit(4), 0.0001, "never more than the last row");
    }

    @Test
    void linesWithoutPriceOrAmountAreSkipped() {
        BazaarBook book = BazaarBook.of(new double[] {0, 100, 60}, new long[] {5, 0, 3}, 0);
        assertNotNull(book);
        assertEquals(60.0, book.top());
        assertNull(BazaarBook.of(new double[0], new long[0], 50));
        assertNull(BazaarBook.of(new double[] {0}, new long[] {1}, 50));
    }

    @Test
    void withoutBuyOrdersTheAverageStandsIn() {
        BazaarPrice p = parsed("{\"products\":{\"THING\":{\"sell_summary\":[],\"buy_summary\":[],\"quick_status\":{\"sellPrice\":42.0,\"buyPrice\":50.0}}}}");
        assertEquals(42.0, p.instantSell());
        assertEquals(42.0, p.instantSellFor(500));
        assertNull(p.bids());
    }

    @Test
    void aFreshPriceTakesTheOrdersToo() {
        BazaarBook book = BazaarBook.of(new double[] {549.9, 500}, new long[] {1, 10}, 540);
        BazaarPrice p = ItemValue.combine(new long[] {720, 550}, 694.1, 549.9, book);
        assertEquals(549.9, p.instantSell(), "unrounded from the orders");
        assertEquals((549.9 + 500) / 2, p.instantSellFor(2), 0.0001);
    }

    @Test
    void sackPricesFollowTheAmount() {
        BazaarPrice p = parsed(PACKMASTER);
        double two = ShopPrices.priceAcross(List.of("SHARD_PACKMASTER"), false, false, id -> p, id -> null, id -> -1.0, 2);
        double many = ShopPrices.priceAcross(List.of("SHARD_PACKMASTER"), false, false, id -> p, id -> null, id -> -1.0, 1000);
        assertEquals(4_330_852.4, two, 0.001);
        assertTrue(many < two);
        assertEquals(9_999_999.7, ShopPrices.pick(true, false, p, null, 1000), 0.001, "Sell Order does not depend on the amount");
    }
}
