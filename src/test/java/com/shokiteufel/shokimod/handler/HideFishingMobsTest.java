package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SeaCreatures;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fishing > Frozen Blaze > Hide fishing mobs: the selection and the comparison of a name tag with it */
class HideFishingMobsTest {

    @BeforeEach
    void freshConfig() {
        ModConfig.INSTANCE = new ModConfig();
    }

    @Test
    void offAndEmptyFromTheStart() {
        assertFalse(ModConfig.INSTANCE.fishing.frozenBlaze.hideMobs);
        assertTrue(ModConfig.INSTANCE.fishing.frozenBlaze.hiddenMobs.isEmpty());
        assertFalse(FeatureGate.frozenBlaze());
    }

    @Test
    void theSwitchAloneTurnsTheSetDetectionOn() {
        ModConfig.INSTANCE.fishing.frozenBlaze.hideMobs = true;
        assertTrue(FeatureGate.frozenBlaze());
    }

    @Test
    void onlyThePickedNameIsHidden() {
        Set<String> picks = HideFishingMobs.normalized(List.of("Ent", " Sea Walker "));
        assertTrue(HideFishingMobs.picked("Ent", picks));
        assertTrue(HideFishingMobs.picked("Sea Walker", picks));
        assertFalse(HideFishingMobs.picked("Wetwing", picks));
        // A name that only contains a picked one is another creature
        assertFalse(HideFishingMobs.picked("Entity", picks));
        assertFalse(HideFishingMobs.picked("Sea Walker Captain", picks));
        assertFalse(HideFishingMobs.picked(null, picks));
        assertFalse(HideFishingMobs.picked("Ent", Set.of()));
    }

    @Test
    void theLiltadsBelongToTheTadgang() {
        assertTrue(HideFishingMobs.picked("Liltad", HideFishingMobs.normalized(List.of("Tadgang"))));
        assertFalse(HideFishingMobs.picked("Liltad", HideFishingMobs.normalized(List.of("Ent"))));
    }

    @Test
    void theNameTagOfAnEntIsReadAsEnt() {
        String tag = "[Lv15] Ent 20k/20k❤";
        SeaCreatureHp.Parsed parsed = SeaCreatureHp.parse(1, tag, tag);
        assertEquals("Ent", parsed.name());
    }

    @Test
    void togglingPicksAndUnpicks() {
        SeaCreatures.Creature ent = SeaCreatures.byName("Ent");
        List<String> list = ModConfig.INSTANCE.fishing.frozenBlaze.hiddenMobs;
        list.add(ent.name());
        assertTrue(HideFishingMobs.wants(ent));
        list.remove(ent.name());
        assertFalse(HideFishingMobs.wants(ent));
    }
}
