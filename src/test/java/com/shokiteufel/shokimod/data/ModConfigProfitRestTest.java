package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Profit tracker: the value behind "+N more" is on by default and can be switched off */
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
        assertTrue(old.profit.showRestValue, "a file without the setting shows the value, as intended");
    }
}
