package com.shokiteufel.shokimod.util;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What one item really costs via a buy order.
 *
 * <p>The highest open order is only a price if someone also sells into the orders. For the Enchanted Ink Puddle (user report, Dec 8) it was at 2.1m, but in seven days
 * not a single item went into it, and crafting from 160 Enchanted Ink Sacs costs around 31m - the calculation "16.8m for eight items" was never attainable. Therefore: if in the week
 * less went into the orders than is needed, the cheaper way of crafting yourself (crafting table, the ingredients by the same rule) and instant buying counts.
 */
public final class BuyOrderPrice {

    /** Where the price comes from */
    public enum Via {
        /** The buy order itself (or, where the Bazaar carries nothing, the lowest BIN) */
        MARKET,
        /** The instant buy, because no order would be filled */
        OFFER,
        /** Crafted yourself, because no order would be filled */
        CRAFT
    }

    /** The price per item (0: none) and where it comes from */
    public record Price(long unit, Via via) {
    }

    /** A crafting table recipe: the ingredients with their count, and how many items come out of it */
    public record Craft(String[] ids, int[] counts, int amount) {
    }

    /** What the calculation needs to know - to be swapped out in the test */
    public interface Market {
        /** What a buy order costs today, otherwise the lowest BIN; 0: unknown */
        long bid(String id);

        /** What the instant buy costs; 0: nothing on offer */
        long offer(String id);

        /** How many items were sold into the buy orders in seven days; -1: unknown or no Bazaar */
        long weekSold(String id);

        /** The recipes that yield this item */
        List<Craft> crafts(String id);
    }

    /** This is how deep the calculation goes through recipes of ingredients - nothing in crafting that is worthwhile is nested any deeper */
    static final int MAX_DEPTH = 4;

    private BuyOrderPrice() {
    }

    /** The price per item if you need {@code amount} items */
    public static Price of(String id, long amount, Market market) {
        return of(id, Math.max(1L, amount), market, new HashSet<>(), 0);
    }

    private static Price of(String id, long amount, Market market, Set<String> path, int depth) {
        long bid = market.bid(id);
        long sold = market.weekSold(id);
        if (sold < 0 || sold >= amount) return new Price(bid, Via.MARKET);
        long offer = market.offer(id);
        long craft = craftCost(id, amount, market, path, depth);
        if (craft > 0 && (offer <= 0 || craft < offer)) return new Price(craft, Via.CRAFT);
        if (offer > 0) return new Price(offer, Via.OFFER);
        // Nothing else known: the order is then the only number there is
        return new Price(bid, Via.MARKET);
    }

    /** What one item costs when crafted yourself (rounded up), the cheapest recipe; 0: no recipe, or an ingredient without a price */
    private static long craftCost(String id, long amount, Market market, Set<String> path, int depth) {
        // A recipe that needs itself via detours (blocks and breaking them down) leads nowhere
        if (depth >= MAX_DEPTH || !path.add(id)) return 0L;
        long best = 0L;
        for (Craft craft : market.crafts(id)) {
            if (craft.amount() <= 0 || craft.ids().length == 0) continue;
            long times = (amount + craft.amount() - 1) / craft.amount();
            long sum = 0L;
            boolean complete = true;
            for (int i = 0; i < craft.ids().length && complete; i++) {
                long unit = of(craft.ids()[i], Math.max(1L, craft.counts()[i] * times), market, path, depth + 1).unit();
                if (unit <= 0) complete = false;
                else sum += unit * craft.counts()[i];
            }
            if (!complete || sum <= 0) continue;
            long each = (sum + craft.amount() - 1) / craft.amount();
            if (best == 0L || each < best) best = each;
        }
        path.remove(id);
        return best;
    }
}
