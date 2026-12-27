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

    /** What goes into one of the two upgrade slots, as far as it changes what comes out */
    public enum Upgrade {
        NONE("none", null, 0),
        DIAMOND_SPREADING("Diamond Spreading", "DIAMOND_SPREADING", 0),
        EXPANDER("Minion Expander", "MINION_EXPANDER", 5),
        FLYCATCHER("Flycatcher", "FLYCATCHER_UPGRADE", 20),
        POTATO_SPREADING("Potato Spreading", "POTATO_SPREADING", 0),
        SHEARS("Enchanted Shears", "ENCHANTED_SHEARS", 0),
        FLINT_SHOVEL("Flint Shovel", "FLINT_SHOVEL", 0);

        public final String label, item;
        public final double speed;

        Upgrade(String label, String item, double speed) {
            this.label = label;
            this.item = item;
            this.speed = speed;
        }
    }

    /** The chest beside a minion: how many slots it adds and what it takes to craft it, the smaller ones it is made from included */
    public enum Chest {
        NONE("none", 0, Map.of()),
        SMALL("Small", 3, Map.of("LOG", 64.0)),
        MEDIUM("Medium", 9, Map.of("LOG", 64.0, "ENCHANTED_OAK_LOG", 8.0)),
        LARGE("Large", 15, Map.of("LOG", 64.0, "ENCHANTED_OAK_LOG", 264.0)),
        XLARGE("X-Large", 21, Map.of("LOG", 64.0, "ENCHANTED_OAK_LOG", 264.0, "MINION_STORAGE_EXPANDER", 1.0)),
        XXLARGE("XX-Large", 27, Map.of("LOG", 64.0, "ENCHANTED_OAK_LOG", 264.0, "MINION_STORAGE_EXPANDER", 2.0));

        public final String label;
        public final int slots;
        public final Map<String, Double> materials;

        Chest(String label, int slots, Map<String, Double> materials) {
            this.label = label;
            this.slots = slots;
            this.materials = materials;
        }
    }

    /**
     * The upgrades of each minion and the boosts of the island.
     *
     * @param beacon level of the Beacon, 2 percent speed each
     * @param crystal the minion crystal that fits the minion's kind is up
     */
    public record Extras(Upgrade first, Upgrade second, int beacon, boolean crystal, boolean infusion, boolean freeWill, boolean postcard) {
        public static final Extras NONE = new Extras(Upgrade.NONE, Upgrade.NONE, 0, false, false, false, false);

        boolean has(Upgrade upgrade) {
            return first == upgrade || second == upgrade;
        }

        /** Speed in percent from all of them for this minion; it adds up with the fuel's */
        public double speed(MinionData.Minion minion) {
            double speed = first.speed + second.speed + 2 * beacon + (infusion ? 10 : 0) + (freeWill ? 10 : 0) + (postcard ? 5 : 0);
            if (crystal) {
                List<String> tags = minion.tags;
                if (tags.contains("mining_minion")) speed += 10;
                if (tags.contains("farming_crop_minion") || tags.contains("farm_animal_minion")) speed += 10;
                if (tags.contains("foraging_minion")) speed += 10;
                if (tags.contains("winter_minion")) speed += 5;
            }
            return speed;
        }
    }

    /**
     * @param compactor   a Super Compactor 3000 is in, which takes the second upgrade slot
     * @param bestByItems "best fuel" means the one with the most items, not the most coins
     */
    public record Settings(int tier, Fuel fuel, boolean compactor, int count, Extras extras, boolean bestByItems, Chest chest) {
        public Settings(int tier, Fuel fuel, boolean compactor, int count) {
            this(tier, fuel, compactor, count, Extras.NONE, false, Chest.NONE);
        }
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
     * @param fullDays until a minion and its chest are full when nothing is compacted
     */
    public record Row(MinionData.Minion minion, int tier, Fuel fuel, double perDay, double fuelDay, double gain, double cost,
                      List<String> unpriced, double days, List<Sale> sales, Map<String, Double> materials, Map<String, Double> items, double fullDays) {

        /** What counts for each collection in a day, the largest first */
        public Map<String, Double> collections() {
            Map<String, Double> sums = new LinkedHashMap<>();
            items.forEach((item, amount) -> {
                MinionData.Collection collection = MinionData.get().collections.get(item);
                if (collection != null) sums.merge(collection.id, amount, Double::sum);
            });
            Map<String, Double> sorted = new LinkedHashMap<>();
            sums.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                    .forEach(e -> sorted.put(e.getKey(), e.getValue()));
            return sorted;
        }

        /** The collection the minion brings most of, or null */
        public String mainCollection() {
            return collections().keySet().stream().findFirst().orElse(null);
        }

        /** How many a day of that one */
        public double mainAmount() {
            return collections().values().stream().findFirst().orElse(0.0);
        }

        /** Days until the minions alone have filled it */
        public double daysToMax() {
            String main = mainCollection();
            if (main == null) return Double.POSITIVE_INFINITY;
            double max = MinionData.get().collections.values().stream().filter(c -> c.id.equals(main)).findFirst().orElseThrow().max;
            return max / mainAmount();
        }

        private double allItems() {
            return items.values().stream().mapToDouble(Double::doubleValue).sum();
        }
    }

    /** Starter tools and the like: what they cost is not worth a price */
    private static boolean free(String item) {
        return item.startsWith("WOOD_") || item.equals("FISHING_ROD");
    }

    /** How many of an item fit into one slot */
    private static int stackSize(String item) {
        return item.equals("ENDER_PEARL") || item.equals("SNOW_BALL") || item.equals("EGG") ? 16 : 64;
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
            if (settings.bestByItems() ? row.allItems() > best.allItems() : row.perDay() > best.perDay()) best = row;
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
        Extras chosen = settings.extras();
        Extras extras = !settings.compactor() ? chosen : new Extras(chosen.first(), Upgrade.NONE, chosen.beacon(), chosen.crystal(),
                chosen.infusion(), chosen.freeWill(), chosen.postcard());
        double seconds = minion.speed[tier - 1] / (1 + (fuel.speed + extras.speed(minion)) / 100);
        double harvests = 86400 / (seconds * actionsPerHarvest(minion)) * count;

        // What the minion makes, piece by piece
        Map<String, Double> items = new LinkedHashMap<>();
        double made = 0;
        for (Map.Entry<String, Double> drop : minion.drops.entrySet()) {
            String item = drop.getKey().equals("GRAVEL") && extras.has(Upgrade.FLINT_SHOVEL) ? "FLINT" : drop.getKey();
            double amount = harvests * drop.getValue() * fuel.drops;
            items.merge(item, amount, Double::sum);
            made += amount;
        }
        // A spreading upgrade adds its item for every item made
        if (extras.has(Upgrade.DIAMOND_SPREADING)) items.merge("DIAMOND", made * 0.1, Double::sum);
        if (extras.has(Upgrade.POTATO_SPREADING)) items.merge("POTATO_ITEM", made * 0.05, Double::sum);
        if (extras.has(Upgrade.SHEARS) && minion.id.equals("SHEEP")) items.merge("WOOL", harvests * 2, Double::sum);

        double perDay = 0;
        List<Sale> sales = new ArrayList<>();
        for (Map.Entry<String, Double> entry : items.entrySet()) {
            String item = entry.getKey();
            double amount = entry.getValue();
            MinionData.Compact compact = settings.compactor() ? minion.compact.getOrDefault(item, MinionData.get().compact.get(item)) : null;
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
        for (Upgrade upgrade : new Upgrade[] {extras.first(), extras.second()}) {
            if (upgrade.item != null) materials.merge(upgrade.item, (double) count, Double::sum);
        }
        if (settings.compactor()) materials.merge("SUPER_COMPACTOR_3000", (double) count, Double::sum);
        settings.chest().materials.forEach((item, amount) -> materials.merge(item, amount * count, Double::sum));
        if (extras.infusion()) materials.merge("MITHRIL_INFUSION", (double) count, Double::sum);
        if (extras.freeWill()) materials.merge("FREE_WILL", (double) count, Double::sum);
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
        // The slots one minion fills in a day, against those it and its chest have
        double slotsDay = 0;
        for (Map.Entry<String, Double> entry : items.entrySet()) slotsDay += entry.getValue() / count / stackSize(entry.getKey());
        double fullDays = (minion.storage[tier - 1] / 64.0 + settings.chest().slots) / slotsDay;
        return new Row(minion, tier, fuel, perDay, fuelDay, fuel == Fuel.NONE ? 0 : perDay - withoutFuel, cost, unpriced, days, sales, materials,
                items, fullDays);
    }

    /** All minions, the most profit first - or the fastest to pay for itself; those with a part without a price come after the complete ones */
    public static List<Row> ranking(List<MinionData.Minion> minions, Settings settings, ToDoubleFunction<String> sell,
                                    ToDoubleFunction<String> buy, boolean byPayback) {
        Comparator<Row> order = byPayback
                ? Comparator.<Row, Boolean>comparing(r -> !r.unpriced().isEmpty()).thenComparingDouble(Row::days)
                : Comparator.comparingDouble(Row::perDay).reversed();
        return minions.stream().map(m -> row(m, settings, sell, buy)).sorted(order).toList();
    }

    /** All minions for the collection view: the most items a day first - or the fastest to pay for itself */
    public static List<Row> collectionRanking(List<MinionData.Minion> minions, Settings settings, ToDoubleFunction<String> sell,
                                              ToDoubleFunction<String> buy, boolean byPayback) {
        Comparator<Row> order = byPayback
                ? Comparator.<Row, Boolean>comparing(r -> !r.unpriced().isEmpty()).thenComparingDouble(Row::days)
                : Comparator.comparingDouble(Row::mainAmount).reversed();
        return minions.stream().map(m -> row(m, settings, sell, buy)).sorted(order).toList();
    }
}
