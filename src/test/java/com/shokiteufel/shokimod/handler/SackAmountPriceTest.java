package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.ShopValue;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Sack value und Sack overview geben die Menge an die Preise weiter (2.13.17): Der höchste Kaufauftrag reicht nur für seine Menge. */
class SackAmountPriceTest {

    /** Bis zehn Stück 100 je Stück, darüber 40 */
    private static final ShopValue.Prices SHOP = new ShopValue.Prices() {
        @Override
        public double valueOfItem(List<String> candidates) {
            return 100;
        }

        @Override
        public double valueOfStack(List<String> candidates, long amount) {
            return amount > 10 ? 40 : 100;
        }

        @Override
        public double valueOfName(String name) {
            return -1;
        }
    };

    @Test
    void sackValueAsksForTheWholeStack() {
        SackValue.Result result = SackValue.rank(List.of(
                new SackValue.Stack(0, "Few", "", 2, List.of("FEW")),
                new SackValue.Stack(1, "Many", "", 1000, List.of("MANY"))), SackValue.pricesFrom(SHOP), 10);
        assertEquals(2 * 100 + 1000 * 40, result.total());
        assertEquals(40.0, result.rows().get(0).unit());
        assertEquals(100.0, result.rows().get(1).unit());
    }

    @Test
    void sackOverviewAsksForTheWholeStack() {
        List<SackOverview.Row> rows = SackOverview.rankByAmount(List.of(
                new SackOverview.Entry("Few", "", 2, List.of("FEW")),
                new SackOverview.Entry("Many", "", 1000, List.of("MANY"))), SHOP::valueOfStack, true);
        assertEquals(40_000, rows.get(0).value());
        assertEquals(200, rows.get(1).value());
    }
}
