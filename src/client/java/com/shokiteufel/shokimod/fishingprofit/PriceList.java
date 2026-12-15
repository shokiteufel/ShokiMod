package com.shokiteufel.shokimod.fishingprofit;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** What every item of the calculation is worth, taken down once: the calculation runs beside the game and must not look into prices that change meanwhile */
public final class PriceList {

    public static final String SELL_ORDER = "Sell Order", INSTANT = "Instant Sell", NPC = "NPC only";
    public static final List<String> MODES = List.of(SELL_ORDER, INSTANT, NPC);

    /** Where the prices come from; a negative number means there is none */
    public interface Market {
        double sellOrder(String id);

        double instantSell(String id);

        double lowestBin(String id);
    }

    public record Price(double coins, String source) {
    }

    private final Map<String, Price> market = new HashMap<>();
    private final Map<String, Double> buy = new HashMap<>();
    private final Map<String, Double> own;
    /** Is there anything from the bazaar at all, or is it still on its way? */
    public final boolean loaded;

    public PriceList(GameData data, Market from, String mode, double taxPercent, Map<String, Double> own) {
        this.own = Map.copyOf(own);
        double left = 1 - taxPercent / 100;
        int known = 0;
        for (String id : names(data).keySet()) {
            double order = from.sellOrder(id);
            if (order > 0) {
                known++;
                buy.put(id, order);
            }
            market.put(id, price(id, data.npc.getOrDefault(id, 0.0), order, mode.equals(INSTANT) ? from.instantSell(id) : order, from.lowestBin(id), mode, left));
        }
        loaded = known > 0;
    }

    private static Price price(String id, double npc, double order, double bazaar, double bin, String mode, double left) {
        if (id.equals("COINS")) return new Price(1, "Coins");
        // Selling to the NPC only: what no NPC buys is worth nothing, and there is no tax
        if (!mode.equals(NPC)) {
            if (bazaar > 0 && bazaar * left >= npc) return new Price(bazaar * left, "Bazaar");
            if (!(order > 0) && bin > 0 && bin * left >= npc) return new Price(bin * left, "BIN");
        }
        return new Price(npc, npc > 0 ? "NPC" : "no price");
    }

    /** What one brings; a price of one's own wins */
    public double value(String id) {
        Double mine = own.get(id);
        return mine != null ? mine : marketOf(id).coins;
    }

    public Price marketOf(String id) {
        return market.getOrDefault(id, new Price(0, "no price"));
    }

    /** What buying one costs; 0 if nobody knows */
    public double cost(String id) {
        Double mine = own.get(id);
        return mine != null ? mine : buy.getOrDefault(id, 0.0);
    }

    /** Everything the calculation can ask for: id to name */
    public static Map<String, String> names(GameData data) {
        Map<String, String> all = new TreeMap<>();
        all.put("CHUM", "Chum");
        for (GameData.Creature c : data.creatures) {
            for (GameData.Drop d : c.drops) all.put(d.id, d.item);
            if (!c.shard.isEmpty()) all.put(c.shard, Calc.shardName(c));
        }
        data.treasure.values().forEach(list -> list.forEach(t -> all.put(t.id, t.item)));
        data.extras.forEach((name, id) -> all.put(id, name));
        for (String bait : Calc.BAITS) {
            if (!bait.equals(Calc.NONE)) all.putIfAbsent(Calc.baitId(bait), bait);
        }
        Guide.shardIds().forEach(all::putIfAbsent);
        return all;
    }
}
