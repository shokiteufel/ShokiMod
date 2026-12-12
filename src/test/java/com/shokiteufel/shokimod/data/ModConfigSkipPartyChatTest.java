package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guild / Party > Party > Skip party chat without party: off by default, a file from before gets the default, the choice is saved and loaded, the gates and the location */
class ModConfigSkipPartyChatTest {

    @Test
    void offFromTheStartAlsoForAFileFromBefore() {
        assertFalse(new ModConfig().guild.party.skipPartyChat);
        assertFalse(ModConfig.GSON.fromJson("{}", ModConfig.class).guild.party.skipPartyChat);
        ModConfig old = ModConfig.GSON.fromJson("{\"guild\":{\"party\":{\"kickByRole\":true}}}", ModConfig.class);
        assertTrue(old.guild.party.kickByRole, "the other values of the old file stay");
        assertFalse(old.guild.party.skipPartyChat);
    }

    @Test
    void theChoiceSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.guild.party.skipPartyChat = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.guild.party.skipPartyChat);
        assertFalse(again.guild.party.kickByRole, "the other choice stays as it was");
    }

    @Test
    void theGatesFollowTheSwitchAndEitherSwitchAsksHypixel() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(FeatureGate.partySkipChat());
            assertFalse(FeatureGate.partyInfoApi());
            ModConfig.INSTANCE.guild.party.skipPartyChat = true;
            assertTrue(FeatureGate.partySkipChat());
            assertTrue(FeatureGate.partyInfoApi(), "with this switch the mod asks Hypixel about the party");
            assertFalse(FeatureGate.partyKickByRole(), "Kick by role is a different switch");
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.partySkipChat(), "not a 26.3 feature: the 26.3 switch does not make it dormant");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theLocationIsReadWhileTheSwitchIsOn() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.guild.party.skipPartyChat = true;
            assertTrue(FeatureGate.location(), "it only asks in SkyBlock - for that the mod needs the location");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theMenuOptionNamesTheNeedAndStaysShort() throws NoSuchFieldException {
        ConfigOption option = ModConfig.PartyInvitesCategory.class.getField("skipPartyChat").getAnnotation(ConfigOption.class);
        assertNotNull(option);
        assertEquals("Skip party chat without party", option.name());
        assertTrue(option.desc().contains("Hypixel Mod API"));
        assertTrue(option.desc().length() <= 140, "descriptions stay short: " + option.desc().length());
    }
}
