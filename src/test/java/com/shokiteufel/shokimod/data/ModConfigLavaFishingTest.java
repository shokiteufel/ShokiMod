package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ikohS > Lava to Water (see-through), NoammAddons' version: off by default (only "Hide fog" is set to on and takes effect only with the feature), saving and loading, the move from
 * Fishing > Lava fishing (2.8.16) and - the important part - not a feature of the 26.3 switchover.
 */
class ModConfigLavaFishingTest {

    /** As when loading the file: first the move of old places, which also fixes missing blocks and the color */
    private static ModConfig loaded(String json) {
        ModConfig c = ModConfig.GSON.fromJson(json, ModConfig.class);
        ModConfig.migrateIkohS(c);
        return c;
    }

    @Test
    void theFunctionIsOffFromTheStart() {
        ModConfig c = new ModConfig();
        assertFalse(c.ikohS.lavaToWater.lavaToWater, "new features are off by default");
        assertFalse(c.ikohS.lavaToWater.colorTint);
    }

    @Test
    void hideFogIsOnButDoesNothingWithoutTheFunction() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            ModConfig.INSTANCE = c;
            assertTrue(c.ikohS.lavaToWater.hideFog, "as with Noamm: the fog disappears as soon as the feature is on");
            assertFalse(FeatureGate.lavaToWaterHideFog(), "without the feature nothing disappears");
            c.ikohS.lavaToWater.lavaToWater = true;
            assertTrue(FeatureGate.lavaToWaterHideFog());
            c.ikohS.lavaToWater.hideFog = false;
            assertFalse(FeatureGate.lavaToWaterHideFog(), "sub-switch off: the fog stays");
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
        assertTrue(c.fishing.shortenFishingMessage, "the other values of the old file stay");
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
        assertTrue(c.ikohS.lavaToWater.tintColour.indexOf(':') >= 0, "in the picker's format");
    }

    @Test
    void unreadableOrMissingColourGetsTheDefault() {
        ModConfig c = loaded("{\"ikohS\":{\"lavaToWater\":{\"tintColour\":\"blau\"}}}");
        assertEquals(0x3F76E4, ColourText.rgb(c.ikohS.lavaToWater.tintColour, 0));
        ModConfig nul = loaded("{\"ikohS\":{\"lavaToWater\":{\"tintColour\":null}}}");
        assertEquals(0x3F76E4, ColourText.rgb(nul.ikohS.lavaToWater.tintColour, 0));
    }

    // ------------------------------------------------------------------ the move from Fishing > Lava fishing (2.8.16)

    @Test
    void theSettingsOfTheOldPlaceMoveToIkohS() {
        ModConfig c = loaded("{\"fishing\":{\"lavaFishing\":{\"lavaToWater\":true,\"hideFog\":false,\"colorTint\":true,\"tintColour\":\"#112233\"}}}");
        assertTrue(c.ikohS.lavaToWater.lavaToWater, "whoever had it on still has it on there");
        assertFalse(c.ikohS.lavaToWater.hideFog);
        assertTrue(c.ikohS.lavaToWater.colorTint);
        assertEquals(0x112233, ColourText.rgb(c.ikohS.lavaToWater.tintColour, 0));
        assertNull(c.fishing.lavaFishing, "removed from the old place");
    }

    @Test
    void theOldPlaceIsNotWrittenAgain() {
        ModConfig c = loaded("{\"fishing\":{\"lavaFishing\":{\"lavaToWater\":true}}}");
        String json = ModConfig.GSON.toJson(c);
        assertFalse(json.contains("lavaFishing"), "the key of the old place disappears from the file");
        assertTrue(json.contains("lavaToWater"));
    }

    @Test
    void theMoveIsReportedSoTheFileIsSaved() {
        ModConfig c = ModConfig.GSON.fromJson("{\"fishing\":{\"lavaFishing\":{\"lavaToWater\":true}}}", ModConfig.class);
        assertTrue(ModConfig.migrateIkohS(c), "carried over: needs saving");
        assertFalse(ModConfig.migrateIkohS(c), "the second time there is nothing left to carry over");
    }

    @Test
    void theOldSwitchFromVersion288IsIgnoredWhenLoading() {
        // 2.8.8 had "waterToLava" (the wrong direction); in a file from there the key is still present
        ModConfig c = loaded("{\"fishing\":{\"lavaFishing\":{\"waterToLava\":true}}}");
        assertFalse(c.ikohS.lavaToWater.lavaToWater, "no carry-over: Lava to Water stays off");
    }

    @Test
    void aValueAlreadyInIkohSIsNotOverwrittenByNothing() {
        ModConfig c = loaded("{\"ikohS\":{\"lavaToWater\":{\"lavaToWater\":true}}}");
        assertTrue(c.ikohS.lavaToWater.lavaToWater);
        assertNull(c.fishing.lavaFishing);
    }

    // ------------------------------------------------------------------ not a 26.3 feature

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.IkohSCategory.class.getField("lavaToWater");
        assertFalse(Update263Scope.categoryFields().contains(field), "Lava to Water does not belong to 26.3: it must not disappear with the switch");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.ikohS.lavaToWater.lavaToWater = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.lavaToWater(), "with the 26.3 switch off, Lava to Water stays on");
            c.update263.enabled = true;
            assertTrue(FeatureGate.lavaToWater());
            c.ikohS.lavaToWater.lavaToWater = false;
            assertFalse(FeatureGate.lavaToWater());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
