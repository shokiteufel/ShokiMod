package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DungeonChestProfitTest {

    @Test
    void aShardIsKnownByItsName() {
        assertEquals("SHARD_KRAKEN", DungeonChestProfit.shardIdOfName("Kraken Shard x2"));
        assertEquals("SHARD_XYZ", DungeonChestProfit.shardIdOfName("XYZ Shard"));
        assertEquals("SHARD_LAVA_FLAME", DungeonChestProfit.shardIdOfName("Lava Flame Shard"));
        assertNull(DungeonChestProfit.shardIdOfName("Kuudra Teeth x4"));
        assertNull(DungeonChestProfit.shardIdOfName("Molten Cloak"));
    }

    @Test
    void theAmountComesFromTheNameOrTheStack() {
        assertEquals(2, DungeonChestProfit.amountOfName("Kraken Shard x2", 1));
        assertEquals(1, DungeonChestProfit.amountOfName("XYZ Shard", 1));
        assertEquals(3, DungeonChestProfit.amountOfName("XYZ Shard", 3));
    }

    @Test
    void chestsOpenedInQuickSuccessionAreAllCounted() {
        assertTrue(DungeonChestProfit.isRepeat("a", 1_000L, "a", 2_000L));
        assertFalse(DungeonChestProfit.isRepeat("a", 1_000L, "b", 2_000L));
        assertFalse(DungeonChestProfit.isRepeat("a", 1_000L, "a", 4_000L));
    }

    @Test
    void onlyTheSecondRowIsLoot() {
        assertTrue(DungeonChestProfit.inLootRow(9));
        assertTrue(DungeonChestProfit.inLootRow(17));
        assertFalse(DungeonChestProfit.inLootRow(51));
        assertFalse(DungeonChestProfit.inLootRow(31));
    }
}
