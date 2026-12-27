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

    /**
     * Fuels. A permanent one is bought once and counts to the cost of the minion; a temporary one is used up, what it costs a day is taken off
     * the profit. {@code hours} 0 means permanent; {@code drops} multiplies what the minion makes.
     */
    public enum Fuel {
        NONE("No fuel", null, 0, 1, 0),
        BEST("Best fuel", null, 0, 1, 0),
        ENCHANTED_LAVA("Ench. Lava Bucket", "ENCHANTED_LAVA_BUCKET", 25, 1, 0),
        MAGMA("Magma Bucket", "MAGMA_BUCKET", 30, 1, 0),
        PLASMA("Plasma Bucket", "PLASMA_BUCKET", 35, 1, 0),
        BREAD("Enchanted Bread", "ENCHANTED_BREAD", 5, 1, 12),
        ENCHANTED_COAL("Enchanted Coal", "ENCHANTED_COAL", 10, 1, 24),
        CHARCOAL("Ench. Charcoal", "ENCHANTED_CHARCOAL", 20, 1, 36),
        HAMSTER_WHEEL("Hamster Wheel", "HAMSTER_WHEEL", 50, 1, 24),
        FOUL_FLESH("Foul Flesh", "FOUL_FLESH", 90, 1, 5),
        CHEESE("Tasty Cheese", "CHEESE_FUEL", 0, 2, 1),
        CATALYST("Catalyst", "CATALYST", 0, 3, 3),
        HYPER_CATALYST("Hyper Catalyst", "HYPER_CATALYST", 0, 4, 6);

        public final String label, item;
        public final double speed, drops, hours;

        Fuel(String label, String item, double speed, double drops, double hours) {
            this.label = label;
            this.item = item;
            this.speed = speed;
            this.drops = drops;
            this.hours = hours;
        }

        public boolean temporary() {
            return hours > 0;
        }
    }

    public record Settings(int tier, Fuel fuel, boolean compactor, int count) {
    }

    /** One drop in a day: what is sold, how many, and what that brings */
    public record Sale(String item, double amount, double coins) {
    }

    /**
     * @param fuel     the fuel counted with, for "best fuel" the one that was picked
     * @param perDay   coins of all minions in a day, a temporary fuel already taken off
     * @param fuelDay  what the temporary fuel costs a day, 0 otherwise
     * @param gain     what the fuel brings a day compared with none
     * @param cost     what all of them cost up to the tier, as far as it has a price
     * @param unpriced what has no price; then the cost and the days are only the lower bound
     * @param days     until the minions have paid for themselves; infinite if they bring nothing
     */
    public record Row(MinionData.Minion minion, int tier, Fuel fuel, double perDay, double fuelDay, double gain, double cost,
                      List<String> unpriced, double days, List<Sale> sales, Map<String, Double> materials) {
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
        Row none = with(minion, settings, Fuel.NONE, sell, buy, 0);
        if (settings.fuel() == Fuel.NONE) return none;
        if (settings.fuel() != Fuel.BEST) return with(minion, settings, settings.fuel(), sell, buy, none.perDay());
        Row best = none;
        for (Row row : fuels(minion, settings, sell, buy)) {
            if (row.perDay() > best.perDay()) best = row;
        }
        return best;
    }

    /** Every fuel that has a price for this minion, the one that brings most first */
    public static List<Row> fuels(MinionData.Minion minion, Settings settings, ToDoubleFunction<String> sell, ToDoubleFunction<String> buy) {
        double none = with(minion, settings, Fuel.NONE, sell, buy, 0).perDay();
        List<Row> rows = new ArrayList<>();
        for (Fuel fuel : Fuel.values()) {
            if (fuel.item != null && buy.applyAsDouble(fuel.item) > 0) rows.add(with(minion, settings, fuel, sell, buy, none));
        }
        rows.sort(Comparator.comparingDouble(Row::perDay).reversed());
        return rows;
    }

    private static Row with(MinionData.Minion minion, Settings settings, Fuel fuel, ToDoubleFunction<String> sell,
                            ToDoubleFunction<String> buy, double withoutFuel) {
        int tier = Math.clamp(settings.tier(), 1, minion.maxTier());
        int count = Math.max(1, settings.count());
        double seconds = minion.speed[tier - 1] / (1 + fuel.speed / 100);
        double harvests = 86400 / (seconds * actionsPerHarvest(minion)) * count;

        double perDay = 0;
        List<Sale> sales = new ArrayList<>();
        for (Map.Entry<String, Double> drop : minion.drops.entrySet()) {
            String item = drop.getKey();
            double amount = harvests * drop.getValue() * fuel.drops;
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
        if (fuel.item != null && !fuel.temporary()) materials.merge(fuel.item, (double) count, Double::sum);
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
        double fuelDay = 0;
        if (fuel.temporary()) {
            double each = buy.applyAsDouble(fuel.item);
            if (each > 0) fuelDay = count * 24 / fuel.hours * each;
            else unpriced.add(fuel.item);
        }
        perDay -= fuelDay;
        double days = perDay > 0 ? cost / perDay : Double.POSITIVE_INFINITY;
        return new Row(minion, tier, fuel, perDay, fuelDay, fuel == Fuel.NONE ? 0 : perDay - withoutFuel, cost, unpriced, days, sales, materials);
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
