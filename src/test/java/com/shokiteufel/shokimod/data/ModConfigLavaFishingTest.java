package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fishing > Lava fishing: von Haus aus aus (nur "Hide fog" steht auf an und wirkt erst mit der Funktion), speichern und laden, und - das Wichtige - keine Funktion der 26.3-Umstellung */
class ModConfigLavaFishingTest {

    @Test
    void theFunctionIsOffFromTheStart() {
        ModConfig c = new ModConfig();
        assertFalse(c.fishing.lavaFishing.lavaToWater, "neue Funktionen sind von Haus aus aus");
        assertFalse(c.fishing.lavaFishing.colorTint);
    }

    @Test
    void hideFogIsOnButDoesNothingWithoutTheFunction() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            ModConfig.INSTANCE = c;
            assertTrue(c.fishing.lavaFishing.hideFog, "wie bei Noamm: der Nebel faellt weg, sobald die Funktion an ist");
            assertFalse(FeatureGate.lavaToWaterHideFog(), "ohne die Funktion faellt nichts weg");
            c.fishing.lavaFishing.lavaToWater = true;
            assertTrue(FeatureGate.lavaToWaterHideFog());
            c.fishing.lavaFishing.hideFog = false;
            assertFalse(FeatureGate.lavaToWaterHideFog(), "Unterschalter aus: der Nebel bleibt");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theDefaultTintColourIsTheOneFromNoamm() {
        assertEquals(0x3F76E4, ColourText.rgb(new ModConfig().fishing.lavaFishing.tintColour, 0), "63 / 118 / 228");
    }

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.fishing.lavaFishing.lavaToWater = true;
        c.fishing.lavaFishing.hideFog = false;
        c.fishing.lavaFishing.colorTint = true;
        c.fishing.lavaFishing.tintColour = ColourText.ofRgb(0x112233);
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.fishing.lavaFishing.lavaToWater);
        assertFalse(again.fishing.lavaFishing.hideFog);
        assertTrue(again.fishing.lavaFishing.colorTint);
        assertEquals(0x112233, ColourText.rgb(again.fishing.lavaFishing.tintColour, 0));
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"fishing\":{\"shortenFishingMessage\":true}}", ModConfig.class);
        ModConfig.repairFishingExtras(loaded.fishing);
        assertNotNull(loaded.fishing.lavaFishing);
        assertFalse(loaded.fishing.lavaFishing.lavaToWater);
        assertEquals(0x3F76E4, ColourText.rgb(loaded.fishing.lavaFishing.tintColour, 0));
        assertTrue(loaded.fishing.shortenFishingMessage, "die anderen Werte der alten Datei bleiben");
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"fishing\":{\"lavaFishing\":null}}", ModConfig.class);
        ModConfig.repairFishingExtras(loaded.fishing);
        assertNotNull(loaded.fishing.lavaFishing);
        assertFalse(loaded.fishing.lavaFishing.lavaToWater);
    }

    @Test
    void anOldHexValueForTheColourIsWrittenForThePickerOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"fishing\":{\"lavaFishing\":{\"tintColour\":\"#ABCDEF\"}}}", ModConfig.class);
        ModConfig.repairFishingExtras(loaded.fishing);
        assertEquals(0xABCDEF, ColourText.rgb(loaded.fishing.lavaFishing.tintColour, 0));
        assertTrue(loaded.fishing.lavaFishing.tintColour.indexOf(':') >= 0, "im Format des Waehlers");
    }

    @Test
    void unreadableOrMissingColourGetsTheDefault() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"fishing\":{\"lavaFishing\":{\"tintColour\":\"blau\"}}}", ModConfig.class);
        ModConfig.repairFishingExtras(loaded.fishing);
        assertEquals(0x3F76E4, ColourText.rgb(loaded.fishing.lavaFishing.tintColour, 0));
        ModConfig nul = ModConfig.GSON.fromJson("{\"fishing\":{\"lavaFishing\":{\"tintColour\":null}}}", ModConfig.class);
        ModConfig.repairFishingExtras(nul.fishing);
        assertEquals(0x3F76E4, ColourText.rgb(nul.fishing.lavaFishing.tintColour, 0));
    }

    @Test
    void theOldSwitchFromVersion288IsIgnoredWhenLoading() {
        // 2.8.8 hatte "waterToLava" (die falsche Richtung); in einer Datei von dort steht der Schluessel noch
        ModConfig loaded = ModConfig.GSON.fromJson("{\"fishing\":{\"lavaFishing\":{\"waterToLava\":true}}}", ModConfig.class);
        ModConfig.repairFishingExtras(loaded.fishing);
        assertFalse(loaded.fishing.lavaFishing.lavaToWater, "kein Uebertrag: Lava to Water bleibt aus");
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
            c.fishing.lavaFishing.lavaToWater = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.lavaToWater(), "mit dem 26.3-Schalter aus bleibt Lava to Water an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.lavaToWater());
            c.fishing.lavaFishing.lavaToWater = false;
            assertFalse(FeatureGate.lavaToWater());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
