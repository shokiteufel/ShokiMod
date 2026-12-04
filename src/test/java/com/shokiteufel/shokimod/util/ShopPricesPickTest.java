package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.util.ItemValue.BazaarPrice;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Der Preis fuer Saecke (2.10.9, Meldung des Users mit dem Bild des Bait Sack: "50,990x Whale Bait 12b, warum? sieht falsch aus"): Der Basar zaehlt immer, die niedrigste BIN der Auktion nur auf
 * Wunsch.
 */
class ShopPricesPickTest {

    @Test
    void theBazaarCountsAndTheChosenSideComesFirst() {
        BazaarPrice bazaar = new BazaarPrice(90.0, 110.0);
        assertEquals(110.0, ShopPrices.pick(true, false, bazaar, null), "Sell Order");
        assertEquals(90.0, ShopPrices.pick(false, false, bazaar, null), "Insta Sell");
    }

    @Test
    void aMissingSideIsFilledFromTheOtherOne() {
        assertEquals(90.0, ShopPrices.pick(true, false, new BazaarPrice(90.0, 0.0), null));
        assertEquals(110.0, ShopPrices.pick(false, false, new BazaarPrice(0.0, 110.0), null));
    }

    @Test
    void theBazaarBeatsTheAuctionEvenWhenTheAuctionIsAllowed() {
        assertEquals(90.0, ShopPrices.pick(false, true, new BazaarPrice(90.0, 110.0), 5_000.0));
    }

    @Test
    void withoutABazaarPriceTheLowestBinCountsOnlyOnRequest() {
        // Das Bild des Users: Whale Bait ohne Basarkurs, niedrigste BIN 235.000
        assertEquals(-1.0, ShopPrices.pick(true, false, null, 235_000.0), "Vorgabe: kein Preis, die Ware steht unter 'without a price'");
        assertEquals(235_000.0, ShopPrices.pick(true, true, null, 235_000.0), "mit 'Auction House prices' an wie bisher");
    }

    @Test
    void aBazaarEntryWithoutAnyPriceFallsToTheAuctionOnRequest() {
        assertEquals(-1.0, ShopPrices.pick(false, false, new BazaarPrice(0.0, 0.0), 500.0));
        assertEquals(500.0, ShopPrices.pick(false, true, new BazaarPrice(0.0, 0.0), 500.0));
    }

    @Test
    void nothingKnownGivesNoPrice() {
        assertEquals(-1.0, ShopPrices.pick(true, true, null, null));
        assertEquals(-1.0, ShopPrices.pick(true, true, null, 0.0));
        assertEquals(-1.0, ShopPrices.pick(true, true, null, -5.0));
    }
}
