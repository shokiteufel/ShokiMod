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
 * Fishing > Lava to Water (SkyHanni): off by default, as in SkyHanni "Replace Everywhere" on and the list of islands empty, saving and loading, files with unknown islands, and -
 * the important part - not a feature of the 26.3 switchover.
 */
class ModConfigLavaReplacementTest {

    @Test
    void theFunctionIsOffFromTheStartAndEverywhereIsOnLikeInSkyHanni() {
        ModConfig c = new ModConfig();
        assertFalse(c.fishing.lavaToWater.enabled, "new features are off by default");
        assertTrue(c.fishing.lavaToWater.everywhere, "as in SkyHanni");
        assertTrue(c.fishing.lavaToWater.islands.isEmpty(), "as in SkyHanni: no island selected");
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
        assertEquals(List.of(LavaIsland.CRIMSON_ISLE, LavaIsland.KUUDRA), again.fishing.lavaToWater.islands, "the order stays too");
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"fishing\":{\"shortenFishingMessage\":true}}", ModConfig.class);
        ModConfig.repairFishingExtras(loaded.fishing);
        assertNotNull(loaded.fishing.lavaToWater);
        assertFalse(loaded.fishing.lavaToWater.enabled);
        assertTrue(loaded.fishing.lavaToWater.everywhere);
        assertTrue(loaded.fishing.lavaToWater.islands.isEmpty());
        assertTrue(loaded.fishing.shortenFishingMessage, "the other values of the old file stay");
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
        assertTrue(nullList.fishing.lavaToWater.enabled, "the switch stays");
    }

    @Test
    void anUnknownIslandAndDoublesFallOutWhenLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"fishing\":{\"lavaToWater\":{\"islands\":[\"KUUDRA\",\"NOPE\",\"KUUDRA\",\"CRIMSON_ISLE\"]}}}", ModConfig.class);
        ModConfig.repairFishingExtras(loaded.fishing);
        assertEquals(List.of(LavaIsland.KUUDRA, LavaIsland.CRIMSON_ISLE), loaded.fishing.lavaToWater.islands, "no null in the list, each island once, the order stays");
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

    // ------------------------------------------------------------------ the query

    @Test
    void theGateFollowsTheSwitchAndTheFunctionNeedsToKnowTheLocation() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            ModConfig.INSTANCE = c;
            assertFalse(FeatureGate.lavaReplacement());
            c.fishing.lavaToWater.enabled = true;
            assertTrue(FeatureGate.lavaReplacement());
            assertTrue(FeatureGate.location(), "without the line in location() the mod would not know whether you are in SkyBlock and on which island");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    // ------------------------------------------------------------------ not a 26.3 feature

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.FishingCategory.class.getField("lavaToWater");
        assertFalse(Update263Scope.categoryFields().contains(field), "Lava to Water does not belong to 26.3: it must not disappear with the switch");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.fishing.lavaToWater.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.lavaReplacement(), "with the 26.3 switch off, Lava to Water stays on");
            c.update263.enabled = true;
            assertTrue(FeatureGate.lavaReplacement());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
