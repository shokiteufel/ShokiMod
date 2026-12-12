package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sven tier 5 (alpha server, 21.11.): the boss is called "Packmaster Soul" and stands there with four doppelgangers that carry the same owner
 * ("Name's SLAYER BOSS") and their own names. The mod only knew "Sven Packmaster": the real boss's nameplate was never recognized as a boss.
 */
class SlayerBossTargetTest {

    @Test
    void theTierFiveSvenBossIsRecognisedByItsNameTag() {
        assertTrue(SlayerBossTarget.isBossName("[Lv487] ☠ Packmaster Soul 13.1M/40M❤"), "the nameplate from the picture");
        assertTrue(SlayerBossTarget.isBossName("☠ Packmaster Soul"), "this is how he appears in chat");
    }

    @Test
    void theLookAlikesOfTheBossAreNot() {
        assertFalse(SlayerBossTarget.isBossName("[Lv356] ☠ Ranger Wolf 2M/2M❤"), "a doppelganger: different name, different level");
        assertFalse(SlayerBossTarget.isBossName("SchiggyMobil's SLAYER BOSS"), "all five carry the owner line");
        assertFalse(SlayerBossTarget.isBossName("☠ Follower Soul"), "a miniboss");
        assertFalse(SlayerBossTarget.isBossName("13:31"), "the remaining time");
        assertFalse(SlayerBossTarget.isBossName(null));
    }

    @Test
    void theOlderBossesStayRecognised() {
        assertTrue(SlayerBossTarget.isBossName("[Lv200] ☠ Sven Packmaster 2M/2M❤"));
        assertTrue(SlayerBossTarget.isBossName("[Lv377] Atoned Horror 10M/10M❤"), "as in the log of 20.11.");
        assertTrue(SlayerBossTarget.isBossName("Revenant Horror"));
        assertTrue(SlayerBossTarget.isBossName("Tarantula Broodfather"));
        assertTrue(SlayerBossTarget.isBossName("Voidgloom Seraph"));
        assertTrue(SlayerBossTarget.isBossName("Inferno Demonlord"));
        assertTrue(SlayerBossTarget.isBossName("Riftstalker Bloodfiend"));
    }
}
