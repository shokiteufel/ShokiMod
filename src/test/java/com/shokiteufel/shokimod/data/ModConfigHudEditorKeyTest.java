package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** HUD > Editor key: the key is saved and loaded, and a file from before gets the default (no key) */
class ModConfigHudEditorKeyTest {

    @Test
    void theKeySurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.hud.editorKey = 72;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertEquals(72, again.hud.editorKey);
    }

    @Test
    void aFileFromBeforeHasNoKey() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"hud\":{\"editorShowsAll\":false}}", ModConfig.class);
        assertNotNull(loaded.hud);
        assertEquals(-1, loaded.hud.editorKey);
        assertFalse(loaded.hud.hasEditorKey());
        assertFalse(loaded.hud.editorShowsAll, "the other values of the old file stay");
    }
}
