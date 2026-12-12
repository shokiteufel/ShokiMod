package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Misc > Transfer cooldown and Transfer cooldown message: off by default, a file from before gets the default, the choice is saved and loaded */
class ModConfigTransferCooldownTest {

    @Test
    void bothAreOffFromTheStartAlsoForAFileFromBefore() {
        ModConfig fresh = new ModConfig();
        assertFalse(fresh.misc.transferCooldown);
        assertFalse(fresh.misc.transferCooldownMessage);
        ModConfig empty = ModConfig.GSON.fromJson("{}", ModConfig.class);
        assertFalse(empty.misc.transferCooldown);
        assertFalse(empty.misc.transferCooldownMessage);
        ModConfig old = ModConfig.GSON.fromJson("{\"misc\":{\"preventEarlyCommands\":true}}", ModConfig.class);
        assertTrue(old.misc.preventEarlyCommands, "the other values of the old file stay");
        assertFalse(old.misc.transferCooldown);
    }

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.misc.transferCooldown = true;
        c.misc.transferCooldownMessage = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.misc.transferCooldown);
        assertTrue(again.misc.transferCooldownMessage);
    }

    @Test
    void theGateFollowsTheSwitchAndIgnoresThe263Switch() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.transferCooldown());
            ModConfig.INSTANCE.misc.transferCooldown = true;
            assertTrue(FeatureGate.transferCooldown());
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.transferCooldown(), "not a 26.3 feature: the 26.3 switch does not make it dormant");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theLocationIsReadWhileTheSwitchIsOn() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.misc.transferCooldown = true;
            assertTrue(FeatureGate.location(), "without the location the mod would not know whether you are in SkyBlock");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theMenuOptionsNameTheSourceAndStayShort() throws NoSuchFieldException {
        ConfigOption main = ModConfig.MiscCategory.class.getField("transferCooldown").getAnnotation(ConfigOption.class);
        assertNotNull(main);
        assertEquals("Transfer cooldown", main.name());
        assertTrue(main.desc().contains("Idea from SkyHanni."));
        assertTrue(main.desc().length() <= 163, "descriptions stay short: " + main.desc().length());
        ConfigOption message = ModConfig.MiscCategory.class.getField("transferCooldownMessage").getAnnotation(ConfigOption.class);
        assertNotNull(message);
        assertEquals("Transfer cooldown message", message.name());
        assertTrue(message.desc().length() <= 140, "descriptions stay short: " + message.desc().length());
    }
}
