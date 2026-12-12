package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A used bait counts at the instant buy price (user 10.12.: "count bait at the insta-buy price"). The instant sell price is no good for bait: Rare Bait brought 0.9
 * coins, a new one costs about 3,000.
 */
class BaitBuyPriceTest {

    @Test
    void verbrauchterKoederZaehltZumKaufpreis() {
        assertTrue(ProfitTracker.valueAtBuyPrice("RARE_BAIT", -12, false));
        assertTrue(ProfitTracker.valueAtBuyPrice("DARK_BAIT", -1, false), "Epic Bait");
        assertTrue(ProfitTracker.valueAtBuyPrice("WHALE_BAIT", -500, false));
        assertTrue(ProfitTracker.valueAtBuyPrice("GLOWY_CHUM_BAIT", -3, false));
    }

    @Test
    void gefundenerKoederZaehltZumVerkaufspreis() {
        assertFalse(ProfitTracker.valueAtBuyPrice("RARE_BAIT", 3, false), "a find (amount above zero) is a plus");
        assertFalse(ProfitTracker.valueAtBuyPrice("RARE_BAIT", 0, false));
        assertFalse(ProfitTracker.valueAtBuyPrice("RARE_BAIT", 1, false), "also the query without an amount");
    }

    @Test
    void eineEigeneVerkaufsartDesUsersBleibt() {
        assertFalse(ProfitTracker.valueAtBuyPrice("RARE_BAIT", -12, true), "Items list: Sell Order, NPC Sell or Custom apply");
    }

    @Test
    void nurKoederUndKeineAndereWare() {
        assertFalse(ProfitTracker.valueAtBuyPrice("ENCHANTED_DIAMOND", -5, false));
        assertFalse(ProfitTracker.valueAtBuyPrice("UMBER_KEY", -1, false), "keys have their own path");
        assertFalse(ProfitTracker.valueAtBuyPrice("BAIT_RING", -1, false), "Bait Ring is not a bait");
        assertFalse(ProfitTracker.valueAtBuyPrice("LARGE_BAIT_SACK", -1, false));
        assertFalse(ProfitTracker.valueAtBuyPrice(null, -1, false));
    }
}
