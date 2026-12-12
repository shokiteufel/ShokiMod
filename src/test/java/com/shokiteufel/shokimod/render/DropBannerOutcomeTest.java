package com.shokiteufel.shokimod.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The result of "Double or Nothing" finds EXACTLY its banner (user's report on 2.11.4: with a queue, "DOUBLED!!!" stood above a banner that did not crumble, and sometimes
 * the title came before the banner - the search went by the item's ID and hit the wrong one or one that was not running yet).
 */
class DropBannerOutcomeTest {

    @BeforeEach
    @AfterEach
    void clean() {
        DropBanner.clearForTest();
    }

    private static Object queue(String headline) {
        // Without an ID: the image of the item does not need a game
        DropBanner.show(null, "", headline, "5.8m", "Tier 1", 0x55FF55, null, 5_800_000d, 0L, null);
        return DropBanner.lastShown();
    }

    @Test
    void theHandleIsTheBannerThatWasQueuedLast() {
        assertNull(DropBanner.lastShown(), "nothing queued: no handle");
        Object first = queue("Shredded Sinew");
        Object second = queue("Shredded Sinew");
        assertNotNull(first);
        assertNotNull(second);
        assertNotSame(first, second, "two finds of the same item have two handles - the ID would have mixed them up");
    }

    @Test
    void anOutcomeIsTakenOnceByItsOwnBanner() {
        Object first = queue("Shredded Sinew");
        Object second = queue("Shredded Sinew");
        assertTrue(DropBanner.armOutcome(first, 1_100L, 900L, "DOUBLED!!!", "2x Shredded Sinew", 0x55FF55, 600L, 2_300L));
        assertFalse(DropBanner.armOutcome(first, 1_100L, 900L, "DELETED!!", "x", 0xFF5555, 600L, 2_300L), "a banner carries only one result");
        assertTrue(DropBanner.armOutcome(second, 1_100L, 900L, "DELETED!!", "Shredded Sinew", 0xFF5555, 600L, 2_300L), "the second find has its own");
    }

    @Test
    void aBannerThatIsGoneOrUnknownTakesNothing() {
        assertFalse(DropBanner.armOutcome(null, 1_100L, 900L, "DOUBLED!!!", "x", 0x55FF55, 600L, 2_300L));
        assertFalse(DropBanner.armOutcome(new Object(), 1_100L, 900L, "DOUBLED!!!", "x", 0x55FF55, 600L, 2_300L), "no banner of this queue");
        Object handle = queue("Shredded Sinew");
        DropBanner.clearForTest();
        assertFalse(DropBanner.armOutcome(handle, 1_100L, 900L, "DOUBLED!!!", "x", 0x55FF55, 600L, 2_300L), "disappeared: the caller shows the title itself");
    }

    @Test
    void aBannerWithAResultStartsAtOnceInsteadOfWaitingBehindBossBanners() {
        Object bossSpawn = queue("Boss spawned");
        Object loot = queue("Shredded Sinew");
        Object bossCocoon = queue("Boss cocoon");
        assertTrue(DropBanner.armOutcome(loot, 1_100L, 900L, "DOUBLED!!!", "2x Shredded Sinew", 0x55FF55, 600L, 2_000L));
        assertEquals(1, DropBanner.promoteArmed(1_000L, false), "only the one with a result starts");
        assertTrue(DropBanner.isRunning(loot));
        assertFalse(DropBanner.isRunning(bossSpawn), "the boss banners are still pending");
        assertFalse(DropBanner.isRunning(bossCocoon));
        assertEquals(2, DropBanner.waitingCount());
        assertEquals(0, DropBanner.promoteArmed(1_001L, false), "there is nothing left to start a second time");
    }

    @Test
    void thePromotionRespectsTheLimitOfBannersOnScreen() {
        for (int i = 0; i < 7; i++) {
            Object handle = queue("Find " + i);
            assertTrue(DropBanner.armOutcome(handle, 1_100L, 900L, "DOUBLED!!!", "x", 0x55FF55, 600L, 2_000L));
        }
        // At most five at once (MAX_STACK); the rest wait and move up
        assertEquals(5, DropBanner.promoteArmed(1_000L, false));
        assertEquals(5, DropBanner.runningCount());
        assertEquals(2, DropBanner.waitingCount());
    }

    @Test
    void aBannerCutFromTheQueueReportsItAndItsTitleComesAtOnce() {
        assertNull(DropBanner.pollEvent(), "nothing happened: no note");
        Object first = queue("Shredded Sinew");
        assertTrue(DropBanner.armOutcome(first, 1_100L, 900L, "DELETED!!", "Shredded Sinew", 0xFF5555, 600L, 2_000L));
        // The waiting list holds 20: the 21st pushes out the oldest, and that one still carries a result
        for (int i = 0; i < 20; i++) queue("Other " + i);
        assertEquals(20, DropBanner.waitingCount());
        String event = DropBanner.pollEvent();
        assertNotNull(event, "the push-out is recorded in the note");
        assertTrue(event.contains("removed before it could crumble"), event);
    }
}
