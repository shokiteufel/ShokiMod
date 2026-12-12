package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.data.SlayerOwnBoss.Candidate;
import com.shokiteufel.shokimod.data.SlayerOwnBoss.Owner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** At most one boss is your own (2.13.19): the line no longer jumps to someone else's boss. */
class SlayerOwnBossTest {

    private static final Candidate MINE = new Candidate(10, Owner.MINE, 100);
    private static final Candidate OTHER = new Candidate(20, Owner.OTHER, 4);
    private static final Candidate NAMELESS_NEAR = new Candidate(30, Owner.UNKNOWN, 4);
    private static final Candidate NAMELESS_FAR = new Candidate(40, Owner.UNKNOWN, 100);

    @BeforeEach
    void freshFight() {
        SlayerOwnBoss.reset();
    }

    private static int pick(boolean bossPhase, Candidate... candidates) {
        return SlayerOwnBoss.pick(List.of(candidates), bossPhase, id -> true);
    }

    @Test
    void theOwnerLineAsOnTheScreenshot() {
        assertEquals("SchiggyMobil", SlayerBossTarget.owner("§bSchiggyMobil's §cSLAYER BOSS"));
        assertEquals("Chris", SlayerBossTarget.owner("Chris' SLAYER BOSS"));
        assertNull(SlayerBossTarget.owner("SLAYER BOSS"), "without a name");
        assertNull(SlayerBossTarget.owner("SchiggyMobil's SLAYER MINIBOSS"));
        assertNull(SlayerBossTarget.owner("03:50"));
        assertEquals("Player570", SlayerBossTarget.owner("Spawned by: Player570"), "the old line still counts");
    }

    @Test
    void theLinesSayWhoseBossItIs() {
        assertEquals(Owner.MINE, SlayerBossTarget.ownerOf(List.of("03:50", "SchiggyMobil's SLAYER BOSS"), "schiggymobil"));
        assertEquals(Owner.OTHER, SlayerBossTarget.ownerOf(List.of("03:50", "SomeoneElse's SLAYER BOSS"), "SchiggyMobil"));
        assertEquals(Owner.UNKNOWN, SlayerBossTarget.ownerOf(List.of("03:50", "SLAYER BOSS"), "SchiggyMobil"));
        assertEquals(Owner.UNKNOWN, SlayerBossTarget.ownerOf(List.of(), "SchiggyMobil"));
    }

    @Test
    void aBossOfSomeoneElseIsNeverMine() {
        assertEquals(10, pick(true, OTHER, MINE), "even if the other one's is closer");
        assertEquals(-1, pick(true, OTHER), "my nameplate is not there right now: better nothing");
        assertEquals(10, pick(false, MINE), "my name is enough even without the sidebar");
    }

    @Test
    void myBossStaysChosenWhileItsLineRests() {
        assertEquals(10, pick(true, MINE, OTHER, NAMELESS_NEAR));
        assertEquals(10, pick(true, new Candidate(10, Owner.UNKNOWN, 100), NAMELESS_NEAR), "the owner line is briefly missing");
        assertEquals(-1, pick(true, NAMELESS_NEAR), "my nameplate is still there, just not in the list");
    }

    @Test
    void withoutAnyNameTheFirstChoiceHolds() {
        assertEquals(40, pick(true, NAMELESS_FAR));
        assertEquals(40, pick(true, NAMELESS_NEAR, NAMELESS_FAR), "no jump when a second one is added");
        assertEquals(-1, pick(false, NAMELESS_NEAR, NAMELESS_FAR), "without an own boss according to the sidebar");
        assertEquals(30, pick(true, NAMELESS_NEAR, NAMELESS_FAR), "new fight: the nearest");
    }

    @Test
    void aVanishedBossFreesTheChoice() {
        assertEquals(40, pick(true, NAMELESS_FAR));
        assertEquals(30, SlayerOwnBoss.pick(List.of(NAMELESS_NEAR), true, id -> false));
    }

    @Test
    void aChoiceThatTurnsOutToBelongToSomeoneElseIsDropped() {
        assertEquals(30, pick(true, NAMELESS_NEAR));
        assertEquals(40, pick(true, new Candidate(30, Owner.OTHER, 4), NAMELESS_FAR));
    }
}
