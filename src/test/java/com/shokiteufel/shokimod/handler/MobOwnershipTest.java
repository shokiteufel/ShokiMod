package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Whose creature died: the own catch makes the next name tag of that name one's own, every other one belongs to someone else */
class MobOwnershipTest {

    @Test
    void theNameTagAfterAnOwnCatchIsOnesOwn() {
        MobOwnership.Core core = new MobOwnership.Core();
        core.caught("Sea Witch", 1, 1_000L);
        core.seen(10, "Sea Witch", 500.0, 1_200L);
        core.seen(11, "Sea Witch", 500.0, 1_200L);
        assertTrue(core.owned(10));
        assertFalse(core.owned(11), "one catch, one creature: the second is someone else's");
        assertNull(core.owned(12));
    }

    @Test
    void aDoubleHookMakesTwoOnesOwn() {
        MobOwnership.Core core = new MobOwnership.Core();
        core.caught("Squid", 2, 1_000L);
        core.seen(1, "Squid", 100.0, 1_100L);
        core.seen(2, "Squid", 100.0, 1_100L);
        core.seen(3, "Squid", 100.0, 1_100L);
        assertTrue(core.owned(1));
        assertTrue(core.owned(2));
        assertFalse(core.owned(3));
    }

    @Test
    void anOldCatchNoLongerClaimsACreature() {
        MobOwnership.Core core = new MobOwnership.Core();
        core.caught("Squid", 1, 1_000L);
        core.seen(1, "Squid", 100.0, 1_000L + MobOwnership.PENDING_MILLIS + 1L);
        assertFalse(core.owned(1));
    }

    @Test
    void onlyOwnDeathsAroundTheLineMeanOwn() {
        MobOwnership.Core core = new MobOwnership.Core();
        core.caught("Squid", 1, 1_000L);
        core.seen(1, "Squid", 100.0, 1_100L);
        core.seen(2, "Sea Witch", 100.0, 1_100L);
        // Someone else's creature dies, its loot share lines come; 300 ms later one's own
        core.seen(2, "Sea Witch", 0.0, 5_000L);
        assertEquals(MobOwnership.Verdict.SHARED, core.verdict(5_000L));
        core.seen(1, "Squid", 0.0, 5_350L);
        assertEquals(MobOwnership.Verdict.OWN, core.verdict(5_300L), "the name tag shows 0 one tick after the chat line");
        assertEquals(MobOwnership.Verdict.SHARED, core.verdict(5_000L), "the earlier line stays with the earlier death");
    }

    @Test
    void bothKindsInTheSameMomentStayUndecided() {
        MobOwnership.Core core = new MobOwnership.Core();
        core.caught("Squid", 1, 1_000L);
        core.seen(1, "Squid", 100.0, 1_100L);
        core.seen(2, "Sea Witch", 100.0, 1_100L);
        core.seen(1, "Squid", 0.0, 5_000L);
        core.seen(2, "Sea Witch", 0.0, 5_050L);
        assertEquals(MobOwnership.Verdict.MIXED, core.verdict(5_000L));
        assertEquals(MobOwnership.Verdict.UNKNOWN, core.verdict(9_000L), "no death near that line");
    }

    @Test
    void aDeathCountsOnceAndAGoneTagIsForgotten() {
        MobOwnership.Core core = new MobOwnership.Core();
        core.seen(1, "Squid", 0.0, 5_000L);
        core.seen(1, "Squid", 0.0, 6_000L);
        assertEquals(MobOwnership.Verdict.UNKNOWN, core.verdict(6_000L), "the same 0 a second later is no new death");
        core.retain(Set.of());
        assertNull(core.owned(1));
        // The number is given out again: a new creature, and this time one's own
        core.caught("Squid", 1, 7_000L);
        core.seen(1, "Squid", 100.0, 7_100L);
        assertTrue(core.owned(1));
    }

    @Test
    void theChatTellsOwnCatchesFromOtherLines() {
        MobOwnership.reset();
        assertFalse(MobOwnership.watching(1_000L));
        MobOwnership.onChatMessage("LOOT SHARE You received loot for assisting Befslet2!", 1_000L);
        assertTrue(MobOwnership.watching(1_000L), "a receipt starts the reading");
        assertFalse(MobOwnership.watching(1_000L + 6 * 60_000L), "and it ends by itself");
        MobOwnership.reset();
        assertFalse(MobOwnership.watching(1_000L));
    }
}
