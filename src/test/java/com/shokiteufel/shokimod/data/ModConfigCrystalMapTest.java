package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mining > Map (30.11.2026): von Haus aus aus, speichern und laden, alte Dateien und - das Wichtige - keine Funktion der 26.3-Umstellung */
class ModConfigCrystalMapTest {

    @Test
    void theFunctionsAreOffFromTheStartAndTheNamesInTheWorldAreOnForWhatYouMark() {
        ModConfig.CrystalMapCategory m = new ModConfig().mining.map;
        assertFalse(m.showMap, "neue Funktionen sind von Haus aus aus");
        assertFalse(m.markOwnFinds);
        assertFalse(m.fromChat, "Get Structure Coordinates from Chat: von Haus aus aus");
        assertTrue(m.worldNames, "wirkt erst, wenn ein Ort gemerkt ist - auch von Hand");
        assertEquals(6, m.markerSize);
    }

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.mining.map.showMap = true;
        c.mining.map.markOwnFinds = true;
        c.mining.map.fromChat = true;
        c.mining.map.worldNames = false;
        c.mining.map.markerSize = 9;
        c.mining.map.hudX = 0.5f;
        c.mining.map.hudY = 0.25f;
        c.mining.map.hudScale = 1.5f;
        c.mining.map.hudAlpha = 0.75f;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.mining.map.showMap);
        assertTrue(again.mining.map.markOwnFinds);
        assertTrue(again.mining.map.fromChat);
        assertFalse(again.mining.map.worldNames);
        assertEquals(9, again.mining.map.markerSize);
        assertEquals(0.5f, again.mining.map.hudX, 1e-6f);
        assertEquals(0.25f, again.mining.map.hudY, 1e-6f);
        assertEquals(1.5f, again.mining.map.hudScale, 1e-6f);
        assertEquals(0.75f, again.mining.map.hudAlpha, 1e-6f);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"mining\":{\"spawnRoute\":true}}", ModConfig.class);
        ModConfig.repairCrystalMap(loaded.mining);
        assertNotNull(loaded.mining.map);
        assertFalse(loaded.mining.map.showMap);
        assertTrue(loaded.mining.spawnRoute, "die anderen Werte der alten Datei bleiben");
    }

    @Test
    void anExplicitNullBlockIsRepaired() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"mining\":{\"map\":null}}", ModConfig.class);
        ModConfig.repairCrystalMap(loaded.mining);
        assertNotNull(loaded.mining.map);
        assertEquals(6, loaded.mining.map.markerSize);
    }

    @Test
    void theMarkerSizeStaysBetweenThreeAndTwelve() {
        ModConfig c = new ModConfig();
        c.mining.map.markerSize = 99;
        ModConfig.repairCrystalMap(c.mining);
        assertEquals(12, c.mining.map.markerSize);
        c.mining.map.markerSize = -4;
        ModConfig.repairCrystalMap(c.mining);
        assertEquals(3, c.mining.map.markerSize);
        c.mining.map.markerSize = 8;
        ModConfig.repairCrystalMap(c.mining);
        assertEquals(8, c.mining.map.markerSize);
    }

    @Test
    void repairingNothingDoesNothing() {
        ModConfig.repairCrystalMap(null);
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.MiningCategory.class.getField("map");
        assertFalse(Update263Scope.categoryFields().contains(field), "Map gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }
}
