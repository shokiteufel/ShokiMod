package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.data.ModConfig.LavaIsland;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fishing > Lava to Water (SkyHanni): von Haus aus aus, wie bei SkyHanni "Replace Everywhere" an und die Liste der Inseln leer, speichern und laden, Dateien mit unbekannten Inseln, und -
 * das Wichtige - keine Funktion der 26.3-Umstellung.
 */
class ModConfigLavaReplacementTest {

    @Test
    void theFunctionIsOffFromTheStartAndEverywhereIsOnLikeInSkyHanni() {
        ModConfig c = new ModConfig();
        assertFalse(c.fishing.lavaToWater.enabled, "neue Funktionen sind von Haus aus aus");
        assertTrue(c.fishing.lavaToWater.everywhere, "wie bei SkyHanni");
        assertTrue(c.fishing.lavaToWater.islands.isEmpty(), "wie bei SkyHanni: keine Insel gewaehlt");
    }

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.fishing.lavaToWater.enabled = true;
        c.fishing.lavaToWater.everywhere = false;
        c.fishing.lavaToWater.islands = new java.util.ArrayList<>(List.of(LavaIsland.CRIMSON_ISLE, LavaIsland.KUUDRA));
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        ModConfig.repairFishingExtras(again.fishing);
        assertTrue(again.fishing.lavaToWater.enabled);
        assertFalse(again.fishing.lavaToWater.everywhere);
        assertEquals(List.of(LavaIsland.CRIMSON_ISLE, LavaIsland.KUUDRA), again.fishing.lavaToWater.islands, "auch die Reihenfolge bleibt");
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"fishing\":{\"shortenFishingMessage\":true}}", ModConfig.class);
        ModConfig.repairFishingExtras(loaded.fishing);
        assertNotNull(loaded.fishing.lavaToWater);
        assertFalse(loaded.fishing.lavaToWater.enabled);
        assertTrue(loaded.fishing.lavaToWater.everywhere);
        assertTrue(loaded.fishing.lavaToWater.islands.isEmpty());
        assertTrue(loaded.fishing.shortenFishingMessage, "die anderen Werte der alten Datei bleiben");
    }

    @Test
    void anExplicitNullBlockOrListIsRepairedOnLoading() {
        ModConfig nullBlock = ModConfig.GSON.fromJson("{\"fishing\":{\"lavaToWater\":null}}", ModConfig.class);
        ModConfig.repairFishingExtras(nullBlock.fishing);
        assertNotNull(nullBlock.fishing.lavaToWater);
        assertTrue(nullBlock.fishing.lavaToWater.islands.isEmpty());

        ModConfig nullList = ModConfig.GSON.fromJson("{\"fishing\":{\"lavaToWater\":{\"enabled\":true,\"islands\":null}}}", ModConfig.class);
        ModConfig.repairFishingExtras(nullList.fishing);
        assertNotNull(nullList.fishing.lavaToWater.islands);
        assertTrue(nullList.fishing.lavaToWater.enabled, "der Schalter bleibt");
    }

    @Test
    void anUnknownIslandAndDoublesFallOutWhenLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"fishing\":{\"lavaToWater\":{\"islands\":[\"KUUDRA\",\"NOPE\",\"KUUDRA\",\"CRIMSON_ISLE\"]}}}", ModConfig.class);
        ModConfig.repairFishingExtras(loaded.fishing);
        assertEquals(List.of(LavaIsland.KUUDRA, LavaIsland.CRIMSON_ISLE), loaded.fishing.lavaToWater.islands, "kein null in der Liste, jede Insel einmal, die Reihenfolge bleibt");
    }

    @Test
    void anEmptyListStaysEmptyBecauseNoIslandIsAValidChoice() {
        assertEquals(List.of(), ModConfig.cleanIslands(null));
        assertEquals(List.of(), ModConfig.cleanIslands(List.of()));
    }

    @Test
    void theIslandsAreShownWithTheNamesAndColoursOfSkyHanni() {
        assertEquals("§4Kuudra", LavaIsland.KUUDRA.toString());
        assertEquals("§2Dungeons", LavaIsland.DUNGEONS.toString());
        assertEquals("§cCrimson Isle", LavaIsland.CRIMSON_ISLE.toString());
    }

    // ------------------------------------------------------------------ die Abfrage

    @Test
    void theGateFollowsTheSwitchAndTheFunctionNeedsToKnowTheLocation() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            ModConfig.INSTANCE = c;
            assertFalse(FeatureGate.lavaReplacement());
            c.fishing.lavaToWater.enabled = true;
            assertTrue(FeatureGate.lavaReplacement());
            assertTrue(FeatureGate.location(), "ohne die Zeile in location() wuesste die Mod nicht, ob man in SkyBlock und auf welcher Insel man ist");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.FishingCategory.class.getField("lavaToWater");
        assertFalse(Update263Scope.categoryFields().contains(field), "Lava to Water gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.fishing.lavaToWater.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.lavaReplacement(), "mit dem 26.3-Schalter aus bleibt Lava to Water an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.lavaReplacement());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
