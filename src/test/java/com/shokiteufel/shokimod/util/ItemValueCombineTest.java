package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.ItemValue.BazaarPrice;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The fresh Bazaar price (2.4.17): the tops of the order book no longer get lost in the averages. */
class ItemValueCombineTest {

    @Test
    void theExactTopsReplaceTheAverages() {
        // Middle: instant buy 720, instant sell 540; tops: cheapest offer 694.1, highest order 549.9
        BazaarPrice p = ItemValue.combine(new long[] {720, 540}, 694.1, 549.9);
        assertEquals(540.0, p.instantSell());
        assertEquals(720.0, p.sellOrder());
        assertEquals(694.1, p.cheapestOffer());
        assertEquals(549.9, p.highestBid());
    }

    @Test
    void withoutTopsTheAveragesStandIn() {
        BazaarPrice p = ItemValue.combine(new long[] {720, 540}, 0.0, 0.0);
        assertEquals(720.0, p.cheapestOffer());
        assertEquals(540.0, p.highestBid());
    }

    @Test
    void eachSideIsDecidedOnItsOwn() {
        BazaarPrice p = ItemValue.combine(new long[] {720, 540}, 694.1, 0.0);
        assertEquals(694.1, p.cheapestOffer());
        assertEquals(540.0, p.highestBid());
    }
}
