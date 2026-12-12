package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The price of instant buy: the cheapest offer of the Bazaar. For Rare Bait (10.12.): highest bid 0.9, cheapest offer 2,999.4.
 */
class InstantBuyPriceTest {

    @Test
    void dasGuenstigsteAngebotIstDerPreis() {
        ItemValue.BazaarPrice rareBait = new ItemValue.BazaarPrice(0.9, 2999.8, 2999.4, 0.9);
        assertEquals(2999.4, ItemValue.instantBuyOf(rareBait), 1e-9, "not the bid (0.9) and not the average of the offers");
    }

    @Test
    void ohneBasarPreisGibtEsKeinen() {
        assertEquals(-1, ItemValue.instantBuyOf(null));
    }

    @Test
    void einAngebotOhnePreisZaehltNicht() {
        assertEquals(-1, ItemValue.instantBuyOf(new ItemValue.BazaarPrice(5.0, 0.0, 0.0, 5.0)));
    }

    @Test
    void dieKurzeFormNimmtDenMittelwertDerAngebote() {
        // BazaarPrice(instantSell, sellOrder): without an order book the average of the offers takes the place of the top
        assertEquals(8296.8, ItemValue.instantBuyOf(new ItemValue.BazaarPrice(7072.5, 8296.8)), 1e-9);
    }
}
