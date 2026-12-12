package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Runic Ghosts of the Mist: health as in Schiggy's recording (09.11.) and the switches. */
class RunicGhostTargetTest {

    @BeforeEach
    void frisch() {
        ModConfig.INSTANCE = new ModConfig();
    }

    @Test
    void aRunicGhostIsTheOneWithMoreThanAnAverageGhostsHealth() {
        // Recording: an ordinary Ghost 1,000,000, the three Runic ones 4,000,000
        assertTrue(RunicGhostTarget.isRunicHealth(4_000_000f));
        assertFalse(RunicGhostTarget.isRunicHealth(1_000_000f));
        assertFalse(RunicGhostTarget.isRunicHealth(250_000f), "a damaged ordinary Ghost is not one");
        assertFalse(RunicGhostTarget.isRunicHealth(0f));
        assertFalse(RunicGhostTarget.isRunicHealth(1_500_000f), "the limit itself is not included");
        assertTrue(RunicGhostTarget.isRunicHealth(1_500_001f));
    }

    @Test
    void onlyCreepersCanBeGhosts() {
        assertTrue(RunicGhostTarget.isGhostBody("entity.minecraft.creeper"));
        assertFalse(RunicGhostTarget.isGhostBody("entity.minecraft.zombie"));
        assertFalse(RunicGhostTarget.isGhostBody("entity.minecraft.armor_stand"));
        assertFalse(RunicGhostTarget.isGhostBody(""));
        assertFalse(RunicGhostTarget.isGhostBody(null));
    }

    @Test
    void everythingIsOffFromTheStart() {
        assertFalse(RunicGhostTarget.enabled());
        assertFalse(RunicGhostTarget.scanning());
        assertFalse(RunicGhostTarget.INSTANCE.highlight());
        assertFalse(RunicGhostTarget.INSTANCE.tracer());
        assertFalse(RunicGhostTarget.INSTANCE.box());
    }

    @Test
    void outsideSkyblockNothingIsScannedEvenWhenSwitchedOn() {
        ModConfig.INSTANCE.ikohS.mist.runicGhosts = true;
        assertTrue(RunicGhostTarget.enabled());
        // GameState.Server is not on SkyBlock in the check: the pass through the mobs stays off
        assertEquals(GameState.Server.isSkyblock(), RunicGhostTarget.scanning());
    }

    @Test
    void theSwitchesAreIndependentOfTheMobVisualsMasterSwitch() {
        ModConfig.INSTANCE.mobVisuals.masterEnabled = false;
        ModConfig.INSTANCE.ikohS.mist.runicGhosts = true;
        assertTrue(RunicGhostTarget.enabled());
        assertTrue(RunicGhostTarget.INSTANCE.highlight());
        assertFalse(RunicGhostTarget.INSTANCE.tracer());
        assertFalse(RunicGhostTarget.INSTANCE.box());
        ModConfig.INSTANCE.ikohS.mist.runicGhostsLine = true;
        ModConfig.INSTANCE.ikohS.mist.runicGhostsBox = true;
        assertTrue(RunicGhostTarget.INSTANCE.tracer());
        assertTrue(RunicGhostTarget.INSTANCE.box());
        assertFalse(RunicGhostTarget.INSTANCE.nameplate(), "a Ghost has no nameplate");
    }

    @Test
    void ghostsStayInvisibleUntilTheSwitchIsOn() {
        assertFalse(ModConfig.INSTANCE.ikohS.mist.showGhosts, "off by default");
        assertFalse(RunicGhostTarget.showGhosts("entity.minecraft.creeper"));
    }

    @Test
    void theShowGhostsSwitchOnlyEverConcernsCreepersAndOnlyInSkyblock() {
        ModConfig.INSTANCE.ikohS.mist.showGhosts = true;
        assertFalse(RunicGhostTarget.showGhosts("entity.minecraft.zombie"), "no other invisible entity becomes visible");
        assertFalse(RunicGhostTarget.showGhosts("entity.minecraft.armor_stand"), "armor stands are invisible on purpose");
        assertFalse(RunicGhostTarget.showGhosts(null));
        // In the check GameState.Server is not on SkyBlock: outside everything stays the way the server wants it
        assertEquals(GameState.Server.isSkyblock(), RunicGhostTarget.showGhosts("entity.minecraft.creeper"));
    }

    @Test
    void theLabelAndColourAreSet() {
        assertEquals("Runic ghost", RunicGhostTarget.INSTANCE.label());
        assertEquals(0xAA55FF, RunicGhostTarget.INSTANCE.glowColorRGB());
    }
}
