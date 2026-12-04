package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Profit tracker: der Wert hinter "+N more" ist von Haus aus an und laesst sich abschalten */
class ModConfigProfitRestTest {

    @Test
    void itIsOnFromTheStart() {
        assertTrue(new ModConfig().profit.showRestValue);
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.profit.showRestValue = false;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertFalse(again.profit.showRestValue);
    }

    @Test
    void aFileFromBeforeKeepsTheDefault() {
        ModConfig old = ModConfig.GSON.fromJson("{\"profit\":{\"maxRows\":5}}", ModConfig.class);
        assertTrue(old.profit.showRestValue, "eine Datei ohne die Einstellung zeigt den Wert, wie vorgesehen");
    }
}
