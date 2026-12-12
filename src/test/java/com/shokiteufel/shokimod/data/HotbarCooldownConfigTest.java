package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Misc > Hotbar cooldowns: off by default, is kept on saving, depends only on its switch */
class HotbarCooldownConfigTest {

    @Test
    void itIsOffFromTheStart() {
        assertFalse(new ModConfig().misc.hotbarCooldown);
    }

    @Test
    void theSwitchSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.misc.hotbarCooldown = true;
        ModConfig back = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(back.misc.hotbarCooldown);
    }

    @Test
    void anOldFileWithoutTheEntryKeepsItOff() {
        ModConfig old = ModConfig.GSON.fromJson("{\"misc\":{\"shortenWarp\":true}}", ModConfig.class);
        assertTrue(old.misc.shortenWarp);
        assertFalse(old.misc.hotbarCooldown);
    }

    @Test
    void theGateFollowsOnlyItsOwnSwitch() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.hotbarCooldown());
            ModConfig.INSTANCE.misc.hotbarCooldown = true;
            assertTrue(FeatureGate.hotbarCooldown());
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.hotbarCooldown(), "not a feature of the 26.3 transition: the 26.3 switch does not block it");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
