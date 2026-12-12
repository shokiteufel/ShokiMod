package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guild / Party > Party > Party from Hypixel: off by default, a file from before gets the default, the choice is saved and loaded, the gates and the location */
class ModConfigPartyFromHypixelTest {

    @Test
    void offFromTheStartAlsoForAFileFromBefore() {
        assertFalse(new ModConfig().guild.party.partyFromHypixel);
        assertFalse(ModConfig.GSON.fromJson("{}", ModConfig.class).guild.party.partyFromHypixel);
        ModConfig old = ModConfig.GSON.fromJson("{\"guild\":{\"party\":{\"skipPartyChat\":true}}}", ModConfig.class);
        assertTrue(old.guild.party.skipPartyChat, "the other values of the old file stay");
        assertFalse(old.guild.party.partyFromHypixel);
    }

    @Test
    void theChoiceSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.guild.party.partyFromHypixel = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.guild.party.partyFromHypixel);
        assertFalse(again.guild.party.skipPartyChat);
    }

    @Test
    void itCountsOnlyTogetherWithSomethingThatNeedsTheParty() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.guild.party.partyFromHypixel = true;
            assertFalse(FeatureGate.partyFromHypixel(), "neither box nor Only party members: nothing needs the party");
            assertFalse(FeatureGate.partyInfoApi(), "then the mod does not ask Hypixel either");
            ModConfig.INSTANCE.guild.party.showPanel = true;
            assertTrue(FeatureGate.partyFromHypixel());
            assertTrue(FeatureGate.partyInfoApi());
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.partyFromHypixel(), "not a 26.3 feature: the 26.3 switch does not make it dormant");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void onlyPartyMembersOfOdinAlsoCountsAsSomethingThatNeedsTheParty() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.guild.party.partyFromHypixel = true;
            ModConfig.INSTANCE.odin.hidePlayers = true;
            ModConfig.INSTANCE.odin.hidePlayersOnlyParty = true;
            assertTrue(FeatureGate.partyFromHypixel());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theMenuOptionNamesTheNeedAndStaysShort() throws NoSuchFieldException {
        ConfigOption option = ModConfig.PartyInvitesCategory.class.getField("partyFromHypixel").getAnnotation(ConfigOption.class);
        assertNotNull(option);
        assertEquals("Party from Hypixel", option.name());
        assertTrue(option.desc().contains("Hypixel's Mod API"));
        assertTrue(option.desc().length() <= 140, "descriptions stay short: " + option.desc().length());
    }
}
