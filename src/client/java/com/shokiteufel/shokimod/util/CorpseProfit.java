package com.shokiteufel.shokimod.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What a corpse in the Glacite Mineshaft yields on average - Lapis, Umber, Tungsten, Vanguard.
 *
 * The loot tables are the weights from the wiki (Glacite Mineshafts, Umber/Tungsten): every
 * roll draws one entry with the chance weight / sum of weights, and with full stats a corpse has
 * 4.902 (Lapis), 5.902 (Umber/Tungsten) or 6.902 (Vanguard) rolls. So the expected value
 * is rolls times the sum of chance times amount times price.
 *
 * Valuation is the way the player sees it: keys at the price of the highest buy order (you
 * buy them via Buy Order), everything else at the lowest sell offer after 1.25 % Bazaar tax
 * (you sell via Sell Order), auction items at the lowest BIN without fees. A product without a price
 * counts zero and is in {@link Result#missing()} - it is not silently left out.
 *
 * The Frozen Corpse RNG Meter: every corpse fills it, at 2.5 million XP the next Shattered
 * Locket in a Vanguard corpse is guaranteed (only its table has it). A shard brings 10 % more XP.
 * What is calculated is continuous operation starting at 0 XP, where every Locket resets the meter.
 *
 * Pure calculation without any Minecraft reference, so that it can be tested outside the game.
 */
public final class CorpseProfit {

    /** Where the prices come from - the calculation knows nothing about the network */
    public interface Prices {
        /** Lowest sell offer on the Bazaar (exact), 0 if there is none */
        double offer(String bazaarId);

        /** Highest buy order on the Bazaar (exact), 0 if there is none */
        double bid(String bazaarId);

        /** Lowest BIN in the Auction House, 0 if nothing is listed */
        double bin(String auctionId);
    }

    /** An entry of the loot table: amount, ID, weight */
    private record Drop(int qty, String id, int weight) {
    }

    /** A line of the information output */
    public record Row(String name, double loot, double key, double plain, double metered, boolean hasMeter) {
    }

    /**
     * @param rows    one line per corpse type, in the order Lapis, Umber, Tungsten, Vanguard
     * @param locket  price of the Shattered Locket, 0 if unknown (then there is no meter column)
     * @param missing products without a price that were counted as zero
     */
    public record Result(List<Row> rows, double locket, double naturalLocketChance, Set<String> missing) {
    }

    // ---- Assumptions (stated by the user): max stats, shard, blocked crystals ----

    public static final double ROLLS_LAPIS = 4.902;
    public static final double ROLLS_UMBER_TUNGSTEN = 5.902;
    public static final double ROLLS_VANGUARD = 6.902;
    /** Bazaar tax on the sell offer, without perks */
    public static final double BAZAAR_TAX = 0.0125;
    /** XP needed in the Frozen Corpse RNG Meter for a Shattered Locket */
    public static final double METER_NEED = 2_500_000;
    /** A shard brings ten percent more meter XP */
    public static final double METER_BONUS = 1.10;
    private static final double XP_LAPIS = 500 * METER_BONUS;
    private static final double XP_UMBER_TUNGSTEN = 2_500 * METER_BONUS;
    private static final double XP_VANGUARD = 25_000 * METER_BONUS;

    public static final String LOCKET = "SHATTERED_PENDANT";
    private static final Set<String> KEYS = Set.of("UMBER_KEY", "TUNGSTEN_KEY", "SKELETON_KEY");
    /** What only exists in the Auction House */
    private static final Set<String> AUCTION = Set.of("CAGED_WISP", LOCKET);

    private static final String[] GEMS = {"ONYX", "PERIDOT", "CITRINE", "AQUAMARINE"};

    private static final List<Drop> LAPIS = new ArrayList<>();
    private static final List<Drop> UMBER_TUNGSTEN = new ArrayList<>();
    private static final List<Drop> VANGUARD = new ArrayList<>();

    static {
        // Lapis corpse, no key
        for (String g : GEMS) {
            LAPIS.add(new Drop(20, "FLAWED_" + g + "_GEM", 1000));
            LAPIS.add(new Drop(40, "FLAWED_" + g + "_GEM", 500));
            LAPIS.add(new Drop(1, "FINE_" + g + "_GEM", 250));
            LAPIS.add(new Drop(2, "FINE_" + g + "_GEM", 125));
        }
        LAPIS.add(new Drop(1, "SUSPICIOUS_SCRAP", 500));
        LAPIS.add(new Drop(1, "GOBLIN_EGG", 800));
        LAPIS.add(new Drop(2, "GOBLIN_EGG", 400));
        LAPIS.add(new Drop(4, "GOBLIN_EGG", 200));
        for (String c : new String[]{"GREEN", "YELLOW", "RED"}) {
            LAPIS.add(new Drop(1, "GOBLIN_EGG_" + c, 700));
            LAPIS.add(new Drop(2, "GOBLIN_EGG_" + c, 350));
            LAPIS.add(new Drop(4, "GOBLIN_EGG_" + c, 175));
        }
        for (String m : new String[]{"UMBER", "TUNGSTEN", "GLACITE"}) {
            LAPIS.add(new Drop(1, "ENCHANTED_" + m, 500));
            LAPIS.add(new Drop(2, "ENCHANTED_" + m, 250));
            LAPIS.add(new Drop(4, "ENCHANTED_" + m, 125));
        }
        LAPIS.add(new Drop(1, "REFINED_UMBER", 25));
        LAPIS.add(new Drop(1, "REFINED_TUNGSTEN", 25));
        LAPIS.add(new Drop(1, "GLACITE_AMALGAMATION", 25));
        LAPIS.add(new Drop(1, "UMBER_KEY", 25));
        LAPIS.add(new Drop(1, "TUNGSTEN_KEY", 25));
        LAPIS.add(new Drop(1, "GLACITE_JEWEL", 500));
        LAPIS.add(new Drop(2, "GLACITE_JEWEL", 250));
        LAPIS.add(new Drop(1, "BEJEWELED_HANDLE", 100));
        LAPIS.add(new Drop(2, "BEJEWELED_HANDLE", 50));
        LAPIS.add(new Drop(4, "BEJEWELED_HANDLE", 25));

        // Umber and Tungsten corpse share the table (without the five crystals: blocked)
        for (String g : GEMS) {
            UMBER_TUNGSTEN.add(new Drop(4, "FINE_" + g + "_GEM", 700));
            UMBER_TUNGSTEN.add(new Drop(8, "FINE_" + g + "_GEM", 350));
            UMBER_TUNGSTEN.add(new Drop(16, "FINE_" + g + "_GEM", 175));
            UMBER_TUNGSTEN.add(new Drop(1, "FLAWLESS_" + g + "_GEM", 25));
        }
        UMBER_TUNGSTEN.add(new Drop(2, "SUSPICIOUS_SCRAP", 700));
        UMBER_TUNGSTEN.add(new Drop(4, "SUSPICIOUS_SCRAP", 350));
        UMBER_TUNGSTEN.add(new Drop(1, "ENCHANTMENT_ICE_COLD_1", 80));
        UMBER_TUNGSTEN.add(new Drop(1, "GOBLIN_EGG_BLUE", 80));
        UMBER_TUNGSTEN.add(new Drop(1, "REFINED_UMBER", 20));
        UMBER_TUNGSTEN.add(new Drop(1, "REFINED_TUNGSTEN", 20));
        UMBER_TUNGSTEN.add(new Drop(1, "GLACITE_AMALGAMATION", 20));
        UMBER_TUNGSTEN.add(new Drop(1, "UMBER_PLATE", 5));
        UMBER_TUNGSTEN.add(new Drop(1, "TUNGSTEN_PLATE", 5));
        UMBER_TUNGSTEN.add(new Drop(1, "UMBER_KEY", 10));
        UMBER_TUNGSTEN.add(new Drop(1, "TUNGSTEN_KEY", 10));
        UMBER_TUNGSTEN.add(new Drop(1, "MITHRIL_PLATE", 10));
        UMBER_TUNGSTEN.add(new Drop(1, "FROZEN_SCUTE", 4));
        UMBER_TUNGSTEN.add(new Drop(1, "DWARVEN_OS_METALLIC_MINIS", 20));
        UMBER_TUNGSTEN.add(new Drop(1, "SKELETON_KEY", 4));
        UMBER_TUNGSTEN.add(new Drop(1, "CAGED_WISP", 2));

        // Vanguard corpse (Skeleton Key), likewise without crystals
        for (String g : GEMS) {
            VANGUARD.add(new Drop(1, "FLAWLESS_" + g + "_GEM", 160));
            VANGUARD.add(new Drop(2, "FLAWLESS_" + g + "_GEM", 80));
        }
        VANGUARD.add(new Drop(1, "DWARVEN_OS_METALLIC_MINIS", 120));
        VANGUARD.add(new Drop(8, "SUSPICIOUS_SCRAP", 160));
        VANGUARD.add(new Drop(16, "SUSPICIOUS_SCRAP", 80));
        VANGUARD.add(new Drop(1, "ENCHANTMENT_ICE_COLD_1", 160));
        VANGUARD.add(new Drop(1, "GOBLIN_EGG_BLUE", 160));
        VANGUARD.add(new Drop(2, "GOBLIN_EGG_BLUE", 80));
        VANGUARD.add(new Drop(1, "REFINED_UMBER", 160));
        VANGUARD.add(new Drop(2, "REFINED_UMBER", 80));
        VANGUARD.add(new Drop(1, "REFINED_TUNGSTEN", 160));
        VANGUARD.add(new Drop(2, "REFINED_TUNGSTEN", 80));
        VANGUARD.add(new Drop(1, "GLACITE_AMALGAMATION", 160));
        VANGUARD.add(new Drop(2, "GLACITE_AMALGAMATION", 80));
        VANGUARD.add(new Drop(4, "GLACITE_AMALGAMATION", 40));
        VANGUARD.add(new Drop(1, "MITHRIL_PLATE", 60));
        VANGUARD.add(new Drop(1, "UMBER_PLATE", 30));
        VANGUARD.add(new Drop(1, "TUNGSTEN_PLATE", 30));
        VANGUARD.add(new Drop(1, "UMBER_KEY", 80));
        VANGUARD.add(new Drop(2, "UMBER_KEY", 40));
        VANGUARD.add(new Drop(4, "UMBER_KEY", 20));
        VANGUARD.add(new Drop(1, "TUNGSTEN_KEY", 80));
        VANGUARD.add(new Drop(2, "TUNGSTEN_KEY", 40));
        VANGUARD.add(new Drop(4, "TUNGSTEN_KEY", 20));
        VANGUARD.add(new Drop(1, "SKELETON_KEY", 10));
        VANGUARD.add(new Drop(1, "FROZEN_SCUTE", 10));
        VANGUARD.add(new Drop(1, "CAGED_WISP", 10));
        VANGUARD.add(new Drop(1, LOCKET, 5));
    }

    private CorpseProfit() {
    }

    /** The sum of weights of a table - check value for the transcription from the wiki */
    static int totalWeight(List<Drop> table) {
        int sum = 0;
        for (Drop d : table) sum += d.weight();
        return sum;
    }

    static int weightSumLapis() {
        return totalWeight(LAPIS);
    }

    static int weightSumUmberTungsten() {
        return totalWeight(UMBER_TUNGSTEN);
    }

    static int weightSumVanguard() {
        return totalWeight(VANGUARD);
    }

    /** The value of one piece - and whether there was a price. Missing ones are in {@code missing} */
    private static double value(String id, Prices prices, Set<String> missing) {
        double v;
        if (AUCTION.contains(id)) {
            v = prices.bin(id);
        } else {
            double offer = prices.offer(id);
            double bid = prices.bid(id);
            // Both sides must exist, otherwise the price is not reliable
            if (offer <= 0 || bid <= 0) {
                v = 0;
            } else {
                v = KEYS.contains(id) ? bid : offer * (1 - BAZAAR_TAX);
            }
        }
        if (v <= 0) {
            missing.add(id);
            return 0;
        }
        return v;
    }

    /** Expected value of a corpse: rolls times the sum of chance times amount times price, without {@code skip} */
    private static double expected(List<Drop> table, double rolls, Prices prices, Set<String> missing, String skip) {
        int total = totalWeight(table);
        double sum = 0;
        for (Drop d : table) {
            if (d.id().equals(skip)) continue;
            sum += (double) d.weight() / total * d.qty() * value(d.id(), prices, missing);
        }
        return rolls * sum;
    }

    public static Result compute(Prices prices) {
        Set<String> missing = new LinkedHashSet<>();

        double evLapis = expected(LAPIS, ROLLS_LAPIS, prices, missing, null);
        double evUt = expected(UMBER_TUNGSTEN, ROLLS_UMBER_TUNGSTEN, prices, missing, null);
        double evVgAll = expected(VANGUARD, ROLLS_VANGUARD, prices, missing, null);
        double evVgEx = expected(VANGUARD, ROLLS_VANGUARD, prices, missing, LOCKET);

        double keyUmber = value("UMBER_KEY", prices, missing);
        double keyTungsten = value("TUNGSTEN_KEY", prices, missing);
        double keySkeleton = value("SKELETON_KEY", prices, missing);
        double locket = value(LOCKET, prices, missing);

        // Chance of a Locket in a Vanguard corpse without meter
        int locketWeight = 0;
        for (Drop d : VANGUARD) if (d.id().equals(LOCKET)) locketWeight += d.weight();
        double perRoll = (double) locketWeight / totalWeight(VANGUARD);
        double natural = 1 - Math.pow(1 - perRoll, ROLLS_VANGUARD);

        boolean meter = locket > 0;

        // A Vanguard corpse in which the Locket is guaranteed to drop - it redeems the meter
        double cashIn = evVgEx - keySkeleton + locket;

        List<Row> rows = new ArrayList<>();
        rows.add(row("Lapis", evLapis, 0, XP_LAPIS, meter, cashIn));
        rows.add(row("Umber", evUt, keyUmber, XP_UMBER_TUNGSTEN, meter, cashIn));
        rows.add(row("Tungsten", evUt, keyTungsten, XP_UMBER_TUNGSTEN, meter, cashIn));

        // Vanguard: without meter the Locket only drops by chance, with meter after on average
        // (1 - (1 - q)^(k + 1)) / q corpses, at the latest in the k + 1th.
        double plainVg = evVgAll - keySkeleton;
        double meteredVg = 0;
        if (meter && natural > 0) {
            double k = Math.ceil(METER_NEED / XP_VANGUARD);
            double expectedCorpses = (1 - Math.pow(1 - natural, k + 1)) / natural;
            double total = expectedCorpses * (evVgEx - keySkeleton) + locket;
            meteredVg = total / expectedCorpses;
        }
        rows.add(new Row("Vanguard", evVgAll, keySkeleton, plainVg, meteredVg, meter));

        return new Result(List.copyOf(rows), locket, natural, missing);
    }

    /**
     * Umber, Tungsten, Lapis: n corpses fill the meter, then a Vanguard corpse with a guaranteed
     * Locket. The profit of the whole cycle divided by n + 1 corpses.
     */
    private static Row row(String name, double ev, double key, double xp, boolean meter, double cashIn) {
        double plain = ev - key;
        double metered = 0;
        if (meter) {
            double n = Math.ceil(METER_NEED / xp);
            metered = (n * plain + cashIn) / (n + 1);
        }
        return new Row(name, ev, key, plain, metered, meter);
    }
}
