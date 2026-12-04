package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fishing > Frozen Blaze > Hide trade requests: von Haus aus aus, speichern und laden */
class ModConfigFrozenBlazeTradeTest {

    @Test
    void itIsOffFromTheStart() {
        assertFalse(new ModConfig().fishing.frozenBlaze.hideTradeRequests);
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.fishing.frozenBlaze.hideTradeRequests = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.fishing.frozenBlaze.hideTradeRequests);
    }

    @Test
    void aFileFromBeforeKeepsItOff() {
        ModConfig old = ModConfig.GSON.fromJson("{\"fishing\":{\"frozenBlaze\":{\"hideTribeMember\":true}}}", ModConfig.class);
        assertTrue(old.fishing.frozenBlaze.hideTribeMember);
        assertFalse(old.fishing.frozenBlaze.hideTradeRequests, "eine Datei ohne die Einstellung bleibt bei aus");
    }
}
