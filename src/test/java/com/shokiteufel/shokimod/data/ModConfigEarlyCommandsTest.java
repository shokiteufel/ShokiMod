package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Misc > Prevent early commands: off by default, a file from before gets the default, the choice is saved and loaded */
class ModConfigEarlyCommandsTest {

    @Test
    void offFromTheStartAlsoForAFileFromBefore() {
        assertFalse(new ModConfig().misc.preventEarlyCommands);
        assertFalse(ModConfig.GSON.fromJson("{}", ModConfig.class).misc.preventEarlyCommands);
        assertFalse(ModConfig.GSON.fromJson("{\"misc\":{\"shortenWarp\":true}}", ModConfig.class).misc.preventEarlyCommands,
                "the other values of the old file stay, the new field has the default");
    }

    @Test
    void theSwitchSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.misc.preventEarlyCommands = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.misc.preventEarlyCommands);
    }

    @Test
    void theGateFollowsTheSwitch() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.preventEarlyCommands());
            ModConfig.INSTANCE.misc.preventEarlyCommands = true;
            assertTrue(FeatureGate.preventEarlyCommands());
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.preventEarlyCommands(), "not a 26.3 feature: the 26.3 switch does not make it dormant");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
