package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guild / Party > Party > Kick by role: von Haus aus aus, eine Datei von vorher bekommt die Vorgabe, die Wahl wird gespeichert und geladen, die Tore und der Ort */
class ModConfigKickByRoleTest {

    @Test
    void offFromTheStartAlsoForAFileFromBefore() {
        assertFalse(new ModConfig().guild.party.kickByRole);
        assertFalse(ModConfig.GSON.fromJson("{}", ModConfig.class).guild.party.kickByRole);
        ModConfig old = ModConfig.GSON.fromJson("{\"guild\":{\"party\":{\"showPanel\":true}}}", ModConfig.class);
        assertTrue(old.guild.party.showPanel, "die anderen Werte der alten Datei bleiben");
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
            assertTrue(FeatureGate.partyInfoApi(), "keine 26.3-Funktion: der 26.3-Schalter ruht sie nicht");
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
            assertTrue(FeatureGate.location(), "gefragt wird nur in SkyBlock - dafuer braucht die Mod den Ort");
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
        assertTrue(option.desc().length() <= 140, "Beschreibungen bleiben kurz: " + option.desc().length());
    }
}
