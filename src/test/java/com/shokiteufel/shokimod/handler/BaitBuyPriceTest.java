package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ein verbrauchter Köder zählt zum Preis des Sofortkaufs (User 10.12.: "Köder als Insta-Buy-Preis rechnen"). Der Sofortverkauf taugt bei Ködern nicht: Rare Bait brachte 0,9
 * Coins, ein neuer kostet rund 3.000.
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
        assertFalse(ProfitTracker.valueAtBuyPrice("RARE_BAIT", 3, false), "ein Fund (Menge über null) ist ein Plus");
        assertFalse(ProfitTracker.valueAtBuyPrice("RARE_BAIT", 0, false));
        assertFalse(ProfitTracker.valueAtBuyPrice("RARE_BAIT", 1, false), "auch die Abfrage ohne Menge");
    }

    @Test
    void eineEigeneVerkaufsartDesUsersBleibt() {
        assertFalse(ProfitTracker.valueAtBuyPrice("RARE_BAIT", -12, true), "Items-Liste: Sell Order, NPC Sell oder Custom gelten");
    }

    @Test
    void nurKoederUndKeineAndereWare() {
        assertFalse(ProfitTracker.valueAtBuyPrice("ENCHANTED_DIAMOND", -5, false));
        assertFalse(ProfitTracker.valueAtBuyPrice("UMBER_KEY", -1, false), "Schlüssel haben ihren eigenen Weg");
        assertFalse(ProfitTracker.valueAtBuyPrice("BAIT_RING", -1, false), "Bait Ring ist kein Köder");
        assertFalse(ProfitTracker.valueAtBuyPrice("LARGE_BAIT_SACK", -1, false));
        assertFalse(ProfitTracker.valueAtBuyPrice(null, -1, false));
    }
}
