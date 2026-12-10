package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Der Preis des Sofortkaufs: das günstigste Angebot des Basars. Bei Rare Bait (10.12.): höchstes Gebot 0,9, günstigstes Angebot 2.999,4.
 */
class InstantBuyPriceTest {

    @Test
    void dasGuenstigsteAngebotIstDerPreis() {
        ItemValue.BazaarPrice rareBait = new ItemValue.BazaarPrice(0.9, 2999.8, 2999.4, 0.9);
        assertEquals(2999.4, ItemValue.instantBuyOf(rareBait), 1e-9, "nicht das Gebot (0,9) und nicht das Mittel der Angebote");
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
        // BazaarPrice(instantSell, sellOrder): ohne Auftragsbuch tritt das Mittel der Angebote an die Stelle der Spitze
        assertEquals(8296.8, ItemValue.instantBuyOf(new ItemValue.BazaarPrice(7072.5, 8296.8)), 1e-9);
    }
}
