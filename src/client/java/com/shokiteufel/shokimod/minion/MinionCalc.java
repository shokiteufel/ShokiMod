package com.shokiteufel.shokimod.minion;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * What a minion brings in a day and after how many days it has paid for itself. Pure: the prices come in from outside.
 *
 * A minion needs two actions for one harvest (place, then harvest); the Fishing and the Sponge Minion bring something with every action.
 */
public final class MinionCalc {

    /** Permanent speed fuels; the item is bought once and counts to the cost */
    public enum Fuel {
        NONE("No fuel", null, 0),
        ENCHANTED_LAVA("Ench. Lava Bucket +25%", "ENCHANTED_LAVA_BUCKET", 25),
        MAGMA("Magma Bucket +30%", "MAGMA_BUCKET", 30),
        PLASMA("Plasma Bucket +35%", "PLASMA_BUCKET", 35);

        public final String label, item;
        public final double speed;

        Fuel(String label, String item, double speed) {
            this.label = label;
            this.item = item;
            this.speed = speed;
        }
    }

    public record Settings(int tier, Fuel fuel, boolean compactor, int count) {
    }

    /** One drop in a day: what is sold, how many, and what that brings */
    public record Sale(String item, double amount, double coins) {
    }

    /**
     * @param perDay coins of all minions in a day
     * @param cost   what all of them cost up to the tier, as far as it has a price
     * @param unpriced what has no price; then the cost and the days are only the lower bound
     * @param days   until the minions have paid for themselves; infinite if they bring nothing
     */
    public record Row(MinionData.Minion minion, int tier, double perDay, double cost, List<String> unpriced, double days,
                      List<Sale> sales, Map<String, Double> materials) {
    }

    /** Starter tools and the like: what they cost is not worth a price */
    private static boolean free(String item) {
        return item.startsWith("WOOD_") || item.equals("FISHING_ROD");
    }

    public static double actionsPerHarvest(MinionData.Minion minion) {
        return minion.id.equals("FISHING") || minion.id.equals("SPONGE") ? 1 : 2;
    }

    /**
     * @param sell what one piece of an item brings, 0 or less if it cannot be sold
     * @param buy  what one piece costs, 0 or less if it has no price
     */
    public static Row row(MinionData.Minion minion, Settings settings, ToDoubleFunction<String> sell, ToDoubleFunction<String> buy) {
        int tier = Math.clamp(settings.tier(), 1, minion.maxTier());
        int count = Math.max(1, settings.count());
        double seconds = minion.speed[tier - 1] / (1 + settings.fuel().speed / 100);
        double harvests = 86400 / (seconds * actionsPerHarvest(minion)) * count;

        double perDay = 0;
        List<Sale> sales = new ArrayList<>();
        for (Map.Entry<String, Double> drop : minion.drops.entrySet()) {
            String item = drop.getKey();
            double amount = harvests * drop.getValue();
            MinionData.Compact compact = settings.compactor() ? minion.compact.get(item) : null;
            if (compact != null && sell.applyAsDouble(compact.into) > 0) {
                item = compact.into;
                amount = amount / compact.per * compact.amount;
            }
            double coins = amount * Math.max(0, sell.applyAsDouble(item));
            perDay += coins;
            sales.add(new Sale(item, amount, coins));
        }

        Map<String, Double> materials = new LinkedHashMap<>();
        for (int i = 0; i < tier && i < minion.costs.size(); i++) {
            minion.costs.get(i).forEach((item, amount) -> materials.merge(item, amount * count, Double::sum));
        }
        if (settings.fuel().item != null) materials.merge(settings.fuel().item, (double) count, Double::sum);
        double cost = 0;
        List<String> unpriced = new ArrayList<>();
        for (Map.Entry<String, Double> part : materials.entrySet()) {
            if (part.getKey().equals("COIN")) cost += part.getValue();
            else if (!free(part.getKey())) {
                double each = buy.applyAsDouble(part.getKey());
                if (each > 0) cost += each * part.getValue();
                else unpriced.add(part.getKey());
            }
        }
        double days = perDay > 0 ? cost / perDay : Double.POSITIVE_INFINITY;
        return new Row(minion, tier, perDay, cost, unpriced, days, sales, materials);
    }

    /** All minions, the most profit first - or the fastest to pay for itself; those with a part without a price come after the complete ones */
    public static List<Row> ranking(List<MinionData.Minion> minions, Settings settings, ToDoubleFunction<String> sell,
                                    ToDoubleFunction<String> buy, boolean byPayback) {
        Comparator<Row> order = byPayback
                ? Comparator.<Row, Boolean>comparing(r -> !r.unpriced().isEmpty()).thenComparingDouble(Row::days)
                : Comparator.comparingDouble(Row::perDay).reversed();
        return minions.stream().map(m -> row(m, settings, sell, buy)).sorted(order).toList();
    }
}
