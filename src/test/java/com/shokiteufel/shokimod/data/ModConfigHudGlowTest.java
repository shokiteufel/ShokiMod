package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The user's request (25.11.): the glow of the HUD text is off by default (with large panels it took half of the play time).
 * Old files carry the previously written default "on" and are set to off once.
 */
class ModConfigHudGlowTest {

    @Test
    void theGlowIsOffFromTheStart() {
        assertFalse(new ModConfig().hud.glowingHudText);
        assertFalse(new ModConfig().hud.glowDefaultMoved);
    }

    @Test
    void anOldFileThatStillHoldsTheOldDefaultIsSwitchedOffOnce() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"hud\":{\"glowingHudText\":true}}", ModConfig.class);
        assertTrue(loaded.hud.glowingHudText, "that is how it was in the file");

        assertTrue(ModConfig.migrateHudGlow(loaded.hud));

        assertFalse(loaded.hud.glowingHudText);
        assertTrue(loaded.hud.glowDefaultMoved);
        assertFalse(ModConfig.migrateHudGlow(loaded.hud), "a second run changes nothing more");
    }

    @Test
    void whoSwitchesItOnAgainAfterTheMoveKeepsIt() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"hud\":{\"glowingHudText\":true}}", ModConfig.class);
        ModConfig.migrateHudGlow(loaded.hud);
        loaded.hud.glowingHudText = true;   // deliberately switched on again

        assertFalse(ModConfig.migrateHudGlow(loaded.hud));
        assertTrue(loaded.hud.glowingHudText, "the marker prevents a second switching off");
    }

    @Test
    void theMarkSurvivesSavingAndLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"hud\":{\"glowingHudText\":true}}", ModConfig.class);
        ModConfig.migrateHudGlow(loaded.hud);
        loaded.hud.glowingHudText = true;

        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(loaded), ModConfig.class);
        assertTrue(again.hud.glowDefaultMoved);
        assertTrue(again.hud.glowingHudText);
        assertFalse(ModConfig.migrateHudGlow(again.hud));
    }

    @Test
    void anOldFileWithTheGlowAlreadyOffStaysOffAndGetsTheMark() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"hud\":{\"glowingHudText\":false}}", ModConfig.class);
        assertTrue(ModConfig.migrateHudGlow(loaded.hud), "the marker is set, so it needs saving");
        assertFalse(loaded.hud.glowingHudText);
    }

    @Test
    void aMissingHudCategoryIsLeftAlone() {
        assertFalse(ModConfig.migrateHudGlow(null));
    }
}
