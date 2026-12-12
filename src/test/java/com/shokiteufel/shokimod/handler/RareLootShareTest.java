package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** When a find is shared as "LOOTSHARE DROP!" and when it is one's own */
class RareLootShareTest {

    private static final String RECEIPT = "LOOT SHARE You received loot for assisting Befslet2!";
    private static final String DROP = "RARE DROP! Deep Sea Orb (+179 Magic Find)";

    @BeforeEach
    void forget() {
        RareLootHandler.reset();
    }

    private static boolean shared(long now, String... before) {
        long at = 1_000L;
        for (String line : before) RareLootHandler.followLootShare(line, at);
        RareLootHandler.followLootShare(DROP, now);
        return RareLootHandler.sharedLoot(DROP, now, false);
    }

    @Test
    void theDropRightBehindTheReceiptIsShared() {
        assertTrue(shared(1_000L, RECEIPT));
        assertTrue(shared(1_000L, "LOOT SHARE! You received loot for assisting dyedicated ∞!", "RARE DROP! Walker Scute (+178 Magic Find)"));
    }

    @Test
    void anOwnCatchInBetweenEndsIt() {
        assertFalse(shared(1_000L, RECEIPT, "You caught a Sea Walker!"));
    }

    @Test
    void aLaterDropIsOnesOwn() {
        assertFalse(shared(2_500L, RECEIPT));
    }

    @Test
    void theShardLineIsSharedItselfButDoesNotMarkTheNextDrop() {
        String shards = "LOOT SHARE! You received 3 Sea Witch Shards for assisting Jelly_Pilot!";
        assertTrue(RareLootHandler.sharedLoot(shards, 1_000L, false));
        assertFalse(shared(1_000L, shards));
    }
}
