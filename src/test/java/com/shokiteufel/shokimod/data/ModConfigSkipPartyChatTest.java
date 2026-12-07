package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guild / Party > Party > Skip party chat without party: von Haus aus aus, eine Datei von vorher bekommt die Vorgabe, die Wahl wird gespeichert und geladen, die Tore und der Ort */
class ModConfigSkipPartyChatTest {

    @Test
    void offFromTheStartAlsoForAFileFromBefore() {
        assertFalse(new ModConfig().guild.party.skipPartyChat);
        assertFalse(ModConfig.GSON.fromJson("{}", ModConfig.class).guild.party.skipPartyChat);
        ModConfig old = ModConfig.GSON.fromJson("{\"guild\":{\"party\":{\"kickByRole\":true}}}", ModConfig.class);
        assertTrue(old.guild.party.kickByRole, "die anderen Werte der alten Datei bleiben");
        assertFalse(old.guild.party.skipPartyChat);
    }

    @Test
    void theChoiceSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.guild.party.skipPartyChat = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.guild.party.skipPartyChat);
        assertFalse(again.guild.party.kickByRole, "die andere Wahl bleibt, wie sie war");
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
            assertTrue(FeatureGate.partyInfoApi(), "mit diesem Schalter fragt die Mod Hypixel nach der Party");
            assertFalse(FeatureGate.partyKickByRole(), "Kick by role ist ein anderer Schalter");
            ModConfig.INSTANCE.update263.enabled = false;
            assertTrue(FeatureGate.partySkipChat(), "keine 26.3-Funktion: der 26.3-Schalter ruht sie nicht");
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
            assertTrue(FeatureGate.location(), "gefragt wird nur in SkyBlock - dafuer braucht die Mod den Ort");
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
        assertTrue(option.desc().length() <= 140, "Beschreibungen bleiben kurz: " + option.desc().length());
    }
}
