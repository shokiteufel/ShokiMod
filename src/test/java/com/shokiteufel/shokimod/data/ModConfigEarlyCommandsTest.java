package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Misc > Prevent early commands: von Haus aus aus, eine Datei von vorher bekommt die Vorgabe, die Wahl wird gespeichert und geladen */
class ModConfigEarlyCommandsTest {

    @Test
    void offFromTheStartAlsoForAFileFromBefore() {
        assertFalse(new ModConfig().misc.preventEarlyCommands);
        assertFalse(ModConfig.GSON.fromJson("{}", ModConfig.class).misc.preventEarlyCommands);
        assertFalse(ModConfig.GSON.fromJson("{\"misc\":{\"shortenWarp\":true}}", ModConfig.class).misc.preventEarlyCommands,
                "die anderen Werte der alten Datei bleiben, das neue Feld hat die Vorgabe");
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
            assertTrue(FeatureGate.preventEarlyCommands(), "keine 26.3-Funktion: der 26.3-Schalter ruht sie nicht");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
