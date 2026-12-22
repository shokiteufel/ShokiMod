package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EssenceBonusTest {

    @Test
    void theEchoesMakeTheEssenceShardStronger() {
        assertEquals(10.0, EssenceBonus.shardPercent(10, 0, 0), 1e-9);
        assertEquals(12.0, EssenceBonus.shardPercent(10, 10, 0), 1e-9);
        assertEquals(13.0, EssenceBonus.shardPercent(10, 10, 10), 1e-9);
        assertEquals(0.0, EssenceBonus.shardPercent(0, 10, 10), 1e-9);
    }

    @Test
    void theKuudraPetCountsFromRareUp() {
        assertEquals(20.0, EssenceBonus.petPercent("LEGENDARY", 100), 1e-9);
        assertEquals(15.0, EssenceBonus.petPercent("RARE", 100), 1e-9);
        assertEquals(0.0, EssenceBonus.petPercent("UNCOMMON", 100), 1e-9);
        assertEquals(0.0, EssenceBonus.petPercent("", 100), 1e-9);
    }

    @Test
    void theLevelOfAnOwnedPetComesFromItsExperience() {
        var table = new com.shokiteufel.shokimod.util.PetLevels.Table(java.util.List.of(100, 200, 300), 0, 4);
        assertEquals(1, EssenceBonus.levelOf(table, 0));
        assertEquals(2, EssenceBonus.levelOf(table, 150));
        assertEquals(4, EssenceBonus.levelOf(table, 1e9));
    }

    @Test
    void petAndShardsMultiply() {
        assertEquals(712, EssenceBonus.extra(2000, 13, 20));
        assertEquals(400, EssenceBonus.extra(2000, 0, 20));
        assertEquals(0, EssenceBonus.extra(2000, 0, 0));
    }
}
