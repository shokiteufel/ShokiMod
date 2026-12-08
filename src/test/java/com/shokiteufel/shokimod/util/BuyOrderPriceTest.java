package com.shokiteufel.shokimod.util;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Ein Kaufauftrag zählt nur, wenn auch jemand in die Aufträge verkauft - sonst Selbstherstellen oder Sofortkauf */
class BuyOrderPriceTest {

    /** Ein Basar zum Hinschreiben: je Ware Auftrag, Sofortkauf, Wochenmenge, dazu die Rezepte */
    private static final class Fake implements BuyOrderPrice.Market {
        private final Map<String, long[]> prices = new HashMap<>();
        private final Map<String, List<BuyOrderPrice.Craft>> crafts = new HashMap<>();

        Fake ware(String id, long bid, long offer, long weekSold) {
            prices.put(id, new long[]{bid, offer, weekSold});
            return this;
        }

        Fake rezept(String result, int amount, String ingredient, int count) {
            crafts.put(result, List.of(new BuyOrderPrice.Craft(new String[]{ingredient}, new int[]{count}, amount)));
            return this;
        }

        @Override
        public long bid(String id) {
            return prices.containsKey(id) ? prices.get(id)[0] : 0;
        }

        @Override
        public long offer(String id) {
            return prices.containsKey(id) ? prices.get(id)[1] : 0;
        }

        @Override
        public long weekSold(String id) {
            return prices.containsKey(id) ? prices.get(id)[2] : -1;
        }

        @Override
        public List<BuyOrderPrice.Craft> crafts(String id) {
            return crafts.getOrDefault(id, List.of());
        }
    }

    private static BuyOrderPrice.Price price(Fake market, String id, long amount) {
        return BuyOrderPrice.of(id, amount, market);
    }

    @Test
    void inkPuddleFromTheReportIsCraftedInsteadOfTheDeadOrder() {
        Fake market = new Fake()
                .ware("ENCHANTED_INK_PUDDLE", 2_095_003, 46_999_900, 0)
                .ware("ENCHANTED_INK_SACK", 194_574, 330_896, 70_452)
                .rezept("ENCHANTED_INK_PUDDLE", 1, "ENCHANTED_INK_SACK", 160);

        assertEquals(new BuyOrderPrice.Price(194_574L * 160, BuyOrderPrice.Via.CRAFT), price(market, "ENCHANTED_INK_PUDDLE", 8));
    }

    @Test
    void anOrderThatFillsStaysTheOrder() {
        Fake market = new Fake().ware("ENCHANTED_INK_SACK", 194_574, 330_896, 70_452).rezept("ENCHANTED_INK_SACK", 1, "INK_SACK", 80);

        assertEquals(new BuyOrderPrice.Price(194_574, BuyOrderPrice.Via.MARKET), price(market, "ENCHANTED_INK_SACK", 512));
    }

    @Test
    void theAmountNeededDecides() {
        Fake market = new Fake().ware("A", 10, 50, 8);

        assertEquals(BuyOrderPrice.Via.MARKET, price(market, "A", 8).via());
        assertEquals(new BuyOrderPrice.Price(50, BuyOrderPrice.Via.OFFER), price(market, "A", 9));
    }

    @Test
    void instantBuyWinsWhereCraftingIsDearer() {
        Fake market = new Fake().ware("A", 10, 50, 0).ware("B", 30, 40, 1_000).rezept("A", 1, "B", 2);

        assertEquals(new BuyOrderPrice.Price(50, BuyOrderPrice.Via.OFFER), price(market, "A", 1));
    }

    @Test
    void aRecipeWithSeveralResultsIsDividedAndRoundedUp() {
        Fake market = new Fake().ware("A", 1, 0, 0).ware("B", 10, 12, 1_000).rezept("A", 3, "B", 1);

        assertEquals(new BuyOrderPrice.Price(4, BuyOrderPrice.Via.CRAFT), price(market, "A", 2));
    }

    @Test
    void ingredientsFollowTheSameRule() {
        Fake market = new Fake()
                .ware("TOP", 1, 0, 0)
                .ware("MIDDLE", 1, 0, 0)
                .ware("BASE", 5, 9, 1_000)
                .rezept("TOP", 1, "MIDDLE", 2)
                .rezept("MIDDLE", 1, "BASE", 3);

        assertEquals(new BuyOrderPrice.Price(30, BuyOrderPrice.Via.CRAFT), price(market, "TOP", 1));
    }

    @Test
    void aRecipeThatNeedsItselfEnds() {
        Fake market = new Fake().ware("BLOCK", 7, 90, 0).ware("ITEM", 1, 10, 0).rezept("BLOCK", 1, "ITEM", 9).rezept("ITEM", 9, "BLOCK", 1);

        // ITEM zählt mit seinem Sofortkauf, weil sein Rezept zurück auf BLOCK führt
        assertEquals(new BuyOrderPrice.Price(90, BuyOrderPrice.Via.OFFER), price(market, "BLOCK", 1));
    }

    @Test
    void withNothingElseTheOrderStays() {
        Fake market = new Fake().ware("A", 10, 0, 0);

        assertEquals(new BuyOrderPrice.Price(10, BuyOrderPrice.Via.MARKET), price(market, "A", 1));
    }

    @Test
    void outsideTheBazaarNothingChanges() {
        Fake market = new Fake().ware("MINION", 0, 0, -1).ware("B", 10, 12, 1_000).rezept("MINION", 1, "B", 512);

        assertEquals(new BuyOrderPrice.Price(0, BuyOrderPrice.Via.MARKET), price(market, "MINION", 1));
    }

    @Test
    void theWeeklyAmountIsReadFromTheBazaarAnswer() {
        String answer = "{\"products\":{\"X\":{\"quick_status\":{\"sellPrice\":5.0,\"buyPrice\":9.0,\"sellMovingWeek\":35}},"
                + "\"Y\":{\"quick_status\":{\"sellPrice\":5.0,\"buyPrice\":9.0}}}}";
        Map<String, ItemValue.BazaarPrice> parsed = ItemValue.parseBazaar(JsonParser.parseString(answer).getAsJsonObject());

        assertEquals(35L, parsed.get("X").weekSold());
        assertEquals(-1L, parsed.get("Y").weekSold());
    }
}
