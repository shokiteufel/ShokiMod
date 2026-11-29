package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fishing > Lava fishing: von Haus aus aus, speichern und laden, und - das Wichtige - keine Funktion der 26.3-Umstellung */
class ModConfigLavaFishingTest {

    @Test
    void itIsOffFromTheStart() {
        assertFalse(new ModConfig().fishing.lavaFishing.waterToLava, "neue Funktionen sind von Haus aus aus");
    }

    @Test
    void theChoiceSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.fishing.lavaFishing.waterToLava = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.fishing.lavaFishing.waterToLava);
    }

    @Test
    void aFileFromBeforeGetsTheDefault() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"fishing\":{\"shortenFishingMessage\":true}}", ModConfig.class);
        ModConfig.repairFishingExtras(loaded.fishing);
        assertNotNull(loaded.fishing.lavaFishing);
        assertFalse(loaded.fishing.lavaFishing.waterToLava);
        assertTrue(loaded.fishing.shortenFishingMessage, "die anderen Werte der alten Datei bleiben");
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"fishing\":{\"lavaFishing\":null}}", ModConfig.class);
        ModConfig.repairFishingExtras(loaded.fishing);
        assertNotNull(loaded.fishing.lavaFishing);
        assertFalse(loaded.fishing.lavaFishing.waterToLava);
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.FishingCategory.class.getField("lavaFishing");
        assertFalse(Update263Scope.categoryFields().contains(field), "Lava fishing gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.fishing.lavaFishing.waterToLava = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.waterToLava(), "mit dem 26.3-Schalter aus bleibt Water to Lava an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.waterToLava());
            c.fishing.lavaFishing.waterToLava = false;
            assertFalse(FeatureGate.waterToLava());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
