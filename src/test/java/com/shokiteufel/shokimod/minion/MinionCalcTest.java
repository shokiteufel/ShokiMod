package com.shokiteufel.shokimod.minion;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.ToDoubleFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinionCalcTest {

    private static final ToDoubleFunction<String> ONE = item -> 1;

    private static MinionData.Minion minion(String id) {
        return MinionData.get().minions.stream().filter(m -> m.id.equals(id)).findFirst().orElseThrow();
    }

    private static MinionCalc.Settings tier(int tier) {
        return new MinionCalc.Settings(tier, MinionCalc.Fuel.NONE, false, 1);
    }

    @Test
    void everyMinionHasItsNumbers() {
        List<MinionData.Minion> all = MinionData.get().minions;
        assertEquals(69, all.size());
        for (MinionData.Minion m : all) {
            assertTrue(m.maxTier() >= 11, m.id);
            assertEquals(m.maxTier(), m.costs.size(), m.id);
            assertEquals(m.maxTier(), m.storage.length, m.id);
            assertFalse(m.icon.isEmpty(), m.id);
            assertFalse(m.drops.isEmpty(), m.id);
        }
    }

    @Test
    void aCobblestoneMinionHarvestsWithEverySecondAction() {
        // Tier 11: 7 seconds, so 86400 / 14 cobblestone a day
        assertEquals(86400 / 14.0, MinionCalc.row(minion("COBBLESTONE"), tier(11), ONE, ONE).perDay(), 1e-6);
        MinionCalc.Settings fuelled = new MinionCalc.Settings(11, MinionCalc.Fuel.ENCHANTED_LAVA, false, 3);
        assertEquals(86400 / 14.0 * 1.25 * 3, MinionCalc.row(minion("COBBLESTONE"), fuelled, ONE, ONE).perDay(), 1e-6);
    }

    @Test
    void aTemporaryFuelIsTakenOffThePerDayProfit() {
        double plain = 86400 / 14.0;
        // Hyper Catalyst: four times the drops, lasts 6 hours, so four of them a day
        MinionCalc.Row row = MinionCalc.row(minion("COBBLESTONE"), new MinionCalc.Settings(11, MinionCalc.Fuel.HYPER_CATALYST, false, 1),
                ONE, item -> 1000);
        assertEquals(4000, row.fuelDay(), 1e-6);
        assertEquals(plain * 4 - 4000, row.perDay(), 1e-6);
        assertEquals(plain * 3 - 4000, row.gain(), 1e-6);
    }

    @Test
    void theBestFuelIsNoneWhenEveryFuelCostsMoreThanItBrings() {
        MinionCalc.Settings best = new MinionCalc.Settings(11, MinionCalc.Fuel.BEST, false, 1);
        // Only Hyper Catalyst has a price, and a very high one
        MinionCalc.Row dear = MinionCalc.row(minion("COBBLESTONE"), best, ONE, item -> item.equals("HYPER_CATALYST") ? 1e9 : 0);
        assertEquals(MinionCalc.Fuel.NONE, dear.fuel());
        MinionCalc.Row cheap = MinionCalc.row(minion("COBBLESTONE"), best, ONE, item -> item.equals("HYPER_CATALYST") ? 1 : 0);
        assertEquals(MinionCalc.Fuel.HYPER_CATALYST, cheap.fuel());
    }

    @Test
    void upgradesAndBoostsChangeWhatCountsForTheCollection() {
        double plain = 86400 / 14.0;
        MinionCalc.Extras spreading = new MinionCalc.Extras(MinionCalc.Upgrade.DIAMOND_SPREADING, MinionCalc.Upgrade.FLYCATCHER, 0, false, false, false, false);
        MinionCalc.Row row = MinionCalc.row(minion("COBBLESTONE"), new MinionCalc.Settings(11, MinionCalc.Fuel.NONE, false, 1, spreading, true, MinionCalc.Chest.NONE), ONE, ONE);
        assertEquals(plain * 1.2, row.collections().get("COBBLESTONE"), 1e-6);
        assertEquals(plain * 1.2 * 0.1, row.collections().get("DIAMOND"), 1e-6);
        assertEquals("COBBLESTONE", row.mainCollection());
        assertEquals(50000 / (plain * 1.2), row.daysToMax(), 1e-9);
        // The crystal only helps its own kind: 10 percent for a mining minion
        MinionCalc.Extras crystal = new MinionCalc.Extras(MinionCalc.Upgrade.NONE, MinionCalc.Upgrade.NONE, 5, true, false, false, false);
        assertEquals(20, crystal.speed(minion("COBBLESTONE")), 1e-9);
        assertEquals(10, crystal.speed(minion("ZOMBIE")), 1e-9);
    }

    @Test
    void theCompactorSellsTheEnchantedItem() {
        ToDoubleFunction<String> sell = item -> item.equals("ENCHANTED_COBBLESTONE") ? 1600 : 1;
        MinionCalc.Row row = MinionCalc.row(minion("COBBLESTONE"), new MinionCalc.Settings(11, MinionCalc.Fuel.NONE, true, 1), sell, ONE);
        assertEquals(86400 / 14.0 / 160 * 1600, row.perDay(), 1e-6);
    }

    @Test
    void theSuperCompactorTakesTheSecondSlotAndIsPaidFor() {
        MinionCalc.Extras two = new MinionCalc.Extras(MinionCalc.Upgrade.EXPANDER, MinionCalc.Upgrade.FLYCATCHER, 0, false, false, false, false);
        MinionCalc.Row row = MinionCalc.row(minion("COBBLESTONE"),
                new MinionCalc.Settings(11, MinionCalc.Fuel.NONE, true, 2, two, false, MinionCalc.Chest.NONE), ONE, ONE);
        assertEquals(86400 / 14.0 * 1.05 * 2, row.items().get("COBBLESTONE"), 1e-6);
        assertEquals(2, row.materials().get("SUPER_COMPACTOR_3000"), 1e-9);
        assertEquals(2, row.materials().get("MINION_EXPANDER"), 1e-9);
        assertFalse(row.materials().containsKey("FLYCATCHER_UPGRADE"));
    }

    @Test
    void aChestMakesTheMinionFillUpLater() {
        // Tier 11 holds 15 stacks, a Small Storage three more; the count of minions does not change the time
        double stacksDay = 86400 / 14.0 / 64;
        assertEquals(15 / stacksDay, MinionCalc.row(minion("COBBLESTONE"), tier(11), ONE, ONE).fullDays(), 1e-9);
        MinionCalc.Settings chest = new MinionCalc.Settings(11, MinionCalc.Fuel.NONE, false, 4, MinionCalc.Extras.NONE, false, MinionCalc.Chest.SMALL);
        MinionCalc.Row row = MinionCalc.row(minion("COBBLESTONE"), chest, ONE, ONE);
        assertEquals(18 / stacksDay, row.fullDays(), 1e-9);
        assertEquals(4 * 64, row.materials().get("LOG"), 1e-9);
    }

    @Test
    void costAndProfitGrowWithTheMinionsSoThePaybackStays() {
        MinionCalc.Row one = MinionCalc.row(minion("COBBLESTONE"), tier(5), ONE, ONE);
        MinionCalc.Row five = MinionCalc.row(minion("COBBLESTONE"), new MinionCalc.Settings(5, MinionCalc.Fuel.NONE, false, 5), ONE, ONE);
        assertEquals(one.cost() * 5, five.cost(), 1e-6);
        assertEquals(one.days(), five.days(), 1e-9);
    }

    @Test
    void theCostAddsUpEveryTierAndTheDaysFollow() {
        // Tiers 1 and 2: 80 and 160 cobblestone, the pickaxe is not counted
        MinionCalc.Row row = MinionCalc.row(minion("COBBLESTONE"), tier(2), ONE, item -> 2);
        assertEquals(480, row.cost(), 1e-6);
        assertTrue(row.unpriced().isEmpty());
        assertEquals(480 / row.perDay(), row.days(), 1e-9);
        assertEquals(List.of("COBBLESTONE"), MinionCalc.row(minion("COBBLESTONE"), tier(2), ONE, item -> 0).unpriced());
    }
}
