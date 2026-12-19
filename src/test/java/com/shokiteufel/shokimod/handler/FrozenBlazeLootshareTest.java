package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrozenBlazeLootshareTest {

    private static final String LOOT = "LOOT SHARE You received loot for assisting Avocado! (20)";
    private static final String SHARDS = "LOOT SHARE You received 3 Silkbreeze Shards for assisting Avocado!";
    private static final String ONE_SHARD = "LOOT SHARE! You received a Titanoboa Shard for assisting Avocado! (2)";

    @Test
    void everyAssistLineIsHiddenWithoutTheException() {
        assertTrue(FrozenBlaze.hidesLootshare(LOOT, false));
        assertTrue(FrozenBlaze.hidesLootshare(SHARDS, false));
        assertTrue(FrozenBlaze.hidesLootshare(ONE_SHARD, false));
    }

    @Test
    void shardLinesStayWithStillShowShardLs() {
        assertTrue(FrozenBlaze.hidesLootshare(LOOT, true));
        assertFalse(FrozenBlaze.hidesLootshare(SHARDS, true));
        assertFalse(FrozenBlaze.hidesLootshare(ONE_SHARD, true));
    }

    @Test
    void otherLinesAreNeverHidden() {
        assertFalse(FrozenBlaze.hidesLootshare("Party > Avocado: 3 Silkbreeze Shards for assisting me", true));
        assertFalse(FrozenBlaze.hidesLootshare("LOOT SHARE! You received a Doomspiral Shard from Avocado catching a Thunder!", false));
        assertFalse(FrozenBlaze.hidesLootshare(null, false));
    }
}
