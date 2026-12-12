package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guild / Party > Party > Kick by role: off by default, a file from before gets the default, the choice is saved and loaded, the gates and the location */
class ModConfigKickByRoleTest {

    @Test
    void offFromTheStartAlsoForAFileFromBefore() {
        assertFalse(new ModConfig().guild.party.kickByRole);
        assertFalse(ModConfig.GSON.fromJson("{}", ModConfig.class).guild.party.kickByRole);
        ModConfig old = ModConfig.GSON.fromJson("{\"guild\":{\"party\":{\"showPanel\":true}}}", ModConfig.class);
        assertTrue(old.guild.party.showPanel, "the other values of the old file stay");
        assertFalse(old.guild.party.kickByRole);
    }

    @Test
    void theChoiceSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.guild.party.kickByRole = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.guild.party.kickByRole);
    }

    @Test
    void theGatesFollowTheSwitchAndIgnoreThe263Switch() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.partyKickByRole());
            assertFalse(FeatureGate.partyInfoApi());
            ModConfig.INSTANCE.guild.party.kickByRole = true;
            assertTrue(FeatureGate.partyKickByRole());
            assertTrue(FeatureGate.partyInfoApi());
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.partyInfoApi(), "not a 26.3 feature: the 26.3 switch does not make it dormant");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theLocationIsReadWhileTheSwitchIsOn() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.guild.party.kickByRole = true;
            assertTrue(FeatureGate.location(), "it only asks in SkyBlock - for that the mod needs the location");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theMenuOptionNamesTheNeedAndStaysShort() throws NoSuchFieldException {
        ConfigOption option = ModConfig.PartyInvitesCategory.class.getField("kickByRole").getAnnotation(ConfigOption.class);
        assertNotNull(option);
        assertEquals("Kick by role", option.name());
        assertTrue(option.desc().contains("Hypixel Mod API"));
        assertTrue(option.desc().length() <= 140, "descriptions stay short: " + option.desc().length());
    }
}
