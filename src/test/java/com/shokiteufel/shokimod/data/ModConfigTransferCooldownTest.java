package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Misc > Transfer cooldown und Transfer cooldown message: von Haus aus aus, eine Datei von vorher bekommt die Vorgabe, die Wahl wird gespeichert und geladen */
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
        assertTrue(old.misc.preventEarlyCommands, "die anderen Werte der alten Datei bleiben");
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
            assertTrue(FeatureGate.transferCooldown(), "keine 26.3-Funktion: der 26.3-Schalter ruht sie nicht");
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
            assertTrue(FeatureGate.location(), "ohne den Ort wuesste die Mod nicht, ob man in SkyBlock ist");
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
        assertTrue(main.desc().length() <= 163, "Beschreibungen bleiben kurz: " + main.desc().length());
        ConfigOption message = ModConfig.MiscCategory.class.getField("transferCooldownMessage").getAnnotation(ConfigOption.class);
        assertNotNull(message);
        assertEquals("Transfer cooldown message", message.name());
        assertTrue(message.desc().length() <= 140, "Beschreibungen bleiben kurz: " + message.desc().length());
    }
}
