package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ikohS > Lava to Water (see-through), die Fassung von NoammAddons: von Haus aus aus (nur "Hide fog" steht auf an und wirkt erst mit der Funktion), speichern und laden, der Umzug aus
 * Fishing > Lava fishing (2.8.16) und - das Wichtige - keine Funktion der 26.3-Umstellung.
 */
class ModConfigLavaFishingTest {

    /** Wie beim Laden der Datei: erst der Umzug alter Stellen, der auch fehlende Bloecke und die Farbe in Ordnung bringt */
    private static ModConfig loaded(String json) {
        ModConfig c = ModConfig.GSON.fromJson(json, ModConfig.class);
        ModConfig.migrateIkohS(c);
        return c;
    }

    @Test
    void theFunctionIsOffFromTheStart() {
        ModConfig c = new ModConfig();
        assertFalse(c.ikohS.lavaToWater.lavaToWater, "neue Funktionen sind von Haus aus aus");
        assertFalse(c.ikohS.lavaToWater.colorTint);
    }

    @Test
    void hideFogIsOnButDoesNothingWithoutTheFunction() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            ModConfig.INSTANCE = c;
            assertTrue(c.ikohS.lavaToWater.hideFog, "wie bei Noamm: der Nebel faellt weg, sobald die Funktion an ist");
            assertFalse(FeatureGate.lavaToWaterHideFog(), "ohne die Funktion faellt nichts weg");
            c.ikohS.lavaToWater.lavaToWater = true;
            assertTrue(FeatureGate.lavaToWaterHideFog());
            c.ikohS.lavaToWater.hideFog = false;
            assertFalse(FeatureGate.lavaToWaterHideFog(), "Unterschalter aus: der Nebel bleibt");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theDefaultTintColourIsTheOneFromNoamm() {
        assertEquals(0x3F76E4, ColourText.rgb(new ModConfig().ikohS.lavaToWater.tintColour, 0), "63 / 118 / 228");
    }

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.ikohS.lavaToWater.lavaToWater = true;
        c.ikohS.lavaToWater.hideFog = false;
        c.ikohS.lavaToWater.colorTint = true;
        c.ikohS.lavaToWater.tintColour = ColourText.ofRgb(0x112233);
        ModConfig again = loaded(ModConfig.GSON.toJson(c));
        assertTrue(again.ikohS.lavaToWater.lavaToWater);
        assertFalse(again.ikohS.lavaToWater.hideFog);
        assertTrue(again.ikohS.lavaToWater.colorTint);
        assertEquals(0x112233, ColourText.rgb(again.ikohS.lavaToWater.tintColour, 0));
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig c = loaded("{\"fishing\":{\"shortenFishingMessage\":true}}");
        assertNotNull(c.ikohS.lavaToWater);
        assertFalse(c.ikohS.lavaToWater.lavaToWater);
        assertEquals(0x3F76E4, ColourText.rgb(c.ikohS.lavaToWater.tintColour, 0));
        assertTrue(c.fishing.shortenFishingMessage, "die anderen Werte der alten Datei bleiben");
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig c = loaded("{\"ikohS\":{\"lavaToWater\":null}}");
        assertNotNull(c.ikohS.lavaToWater);
        assertFalse(c.ikohS.lavaToWater.lavaToWater);
    }

    @Test
    void anOldHexValueForTheColourIsWrittenForThePickerOnLoading() {
        ModConfig c = loaded("{\"ikohS\":{\"lavaToWater\":{\"tintColour\":\"#ABCDEF\"}}}");
        assertEquals(0xABCDEF, ColourText.rgb(c.ikohS.lavaToWater.tintColour, 0));
        assertTrue(c.ikohS.lavaToWater.tintColour.indexOf(':') >= 0, "im Format des Waehlers");
    }

    @Test
    void unreadableOrMissingColourGetsTheDefault() {
        ModConfig c = loaded("{\"ikohS\":{\"lavaToWater\":{\"tintColour\":\"blau\"}}}");
        assertEquals(0x3F76E4, ColourText.rgb(c.ikohS.lavaToWater.tintColour, 0));
        ModConfig nul = loaded("{\"ikohS\":{\"lavaToWater\":{\"tintColour\":null}}}");
        assertEquals(0x3F76E4, ColourText.rgb(nul.ikohS.lavaToWater.tintColour, 0));
    }

    // ------------------------------------------------------------------ der Umzug aus Fishing > Lava fishing (2.8.16)

    @Test
    void theSettingsOfTheOldPlaceMoveToIkohS() {
        ModConfig c = loaded("{\"fishing\":{\"lavaFishing\":{\"lavaToWater\":true,\"hideFog\":false,\"colorTint\":true,\"tintColour\":\"#112233\"}}}");
        assertTrue(c.ikohS.lavaToWater.lavaToWater, "wer es an hatte, hat es dort weiter an");
        assertFalse(c.ikohS.lavaToWater.hideFog);
        assertTrue(c.ikohS.lavaToWater.colorTint);
        assertEquals(0x112233, ColourText.rgb(c.ikohS.lavaToWater.tintColour, 0));
        assertNull(c.fishing.lavaFishing, "an der alten Stelle gestrichen");
    }

    @Test
    void theOldPlaceIsNotWrittenAgain() {
        ModConfig c = loaded("{\"fishing\":{\"lavaFishing\":{\"lavaToWater\":true}}}");
        String json = ModConfig.GSON.toJson(c);
        assertFalse(json.contains("lavaFishing"), "der Schluessel der alten Stelle verschwindet aus der Datei");
        assertTrue(json.contains("lavaToWater"));
    }

    @Test
    void theMoveIsReportedSoTheFileIsSaved() {
        ModConfig c = ModConfig.GSON.fromJson("{\"fishing\":{\"lavaFishing\":{\"lavaToWater\":true}}}", ModConfig.class);
        assertTrue(ModConfig.migrateIkohS(c), "uebernommen: zu speichern");
        assertFalse(ModConfig.migrateIkohS(c), "beim zweiten Mal ist nichts mehr zu uebernehmen");
    }

    @Test
    void theOldSwitchFromVersion288IsIgnoredWhenLoading() {
        // 2.8.8 hatte "waterToLava" (die falsche Richtung); in einer Datei von dort steht der Schluessel noch
        ModConfig c = loaded("{\"fishing\":{\"lavaFishing\":{\"waterToLava\":true}}}");
        assertFalse(c.ikohS.lavaToWater.lavaToWater, "kein Uebertrag: Lava to Water bleibt aus");
    }

    @Test
    void aValueAlreadyInIkohSIsNotOverwrittenByNothing() {
        ModConfig c = loaded("{\"ikohS\":{\"lavaToWater\":{\"lavaToWater\":true}}}");
        assertTrue(c.ikohS.lavaToWater.lavaToWater);
        assertNull(c.fishing.lavaFishing);
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.IkohSCategory.class.getField("lavaToWater");
        assertFalse(Update263Scope.categoryFields().contains(field), "Lava to Water gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.ikohS.lavaToWater.lavaToWater = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.lavaToWater(), "mit dem 26.3-Schalter aus bleibt Lava to Water an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.lavaToWater());
            c.ikohS.lavaToWater.lavaToWater = false;
            assertFalse(FeatureGate.lavaToWater());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
