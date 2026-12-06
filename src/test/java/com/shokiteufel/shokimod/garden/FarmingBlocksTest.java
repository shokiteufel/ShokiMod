package com.shokiteufel.shokimod.garden;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Erntebloecke und Farming-Werkzeuge fuer das Farming HUD (Listen von SkyHanni und Skyblocker) */
class FarmingBlocksTest {

    @Test
    void theCropsAreTheOnesOfSkyHanni() {
        for (String name : new String[] {"wheat", "carrots", "potatoes", "carved_pumpkin", "sugar_cane", "melon", "cactus", "cocoa", "red_mushroom", "brown_mushroom",
                "nether_wart", "rose_bush", "sunflower"}) {
            assertTrue(FarmingBlocks.isCrop(name), name);
        }
    }

    @Test
    void otherBlocksAreNoCropsAndNullIsNone() {
        for (String name : new String[] {"stone", "dirt", "farmland", "grass_block", "oak_log", "pumpkin_stem", "melon_stem", ""}) {
            assertFalse(FarmingBlocks.isCrop(name), name);
        }
        assertFalse(FarmingBlocks.isCrop(null));
    }

    @Test
    void aYoungPlantDoesNotCountExceptSugarCaneAndCactus() {
        assertFalse(FarmingBlocks.counts("wheat", 0));
        assertFalse(FarmingBlocks.counts("carrots", 0));
        assertFalse(FarmingBlocks.counts("potatoes", 0));
        assertFalse(FarmingBlocks.counts("nether_wart", 0));
        assertFalse(FarmingBlocks.counts("cocoa", 0));
        assertTrue(FarmingBlocks.counts("sugar_cane", 0), "waechst in die Hoehe: auch das unterste Stueck wird geerntet");
        assertTrue(FarmingBlocks.counts("cactus", 0));
    }

    @Test
    void aGrownPlantAndABlockWithoutAnAgeCount() {
        assertTrue(FarmingBlocks.counts("wheat", 7));
        assertTrue(FarmingBlocks.counts("carrots", 1));
        assertTrue(FarmingBlocks.counts("melon", -1));
        assertTrue(FarmingBlocks.counts("carved_pumpkin", -1));
        assertTrue(FarmingBlocks.counts("sunflower", -1));
        assertTrue(FarmingBlocks.counts("red_mushroom", -1));
    }

    @Test
    void noCropNeverCounts() {
        assertFalse(FarmingBlocks.counts("stone", -1));
        assertFalse(FarmingBlocks.counts("stone", 3));
        assertFalse(FarmingBlocks.counts(null, -1));
    }

    @Test
    void theFarmingToolsAreRecognisedByTheStartOfTheirId() {
        for (String id : new String[] {"THEORETICAL_HOE_WHEAT_1", "THEORETICAL_HOE_WHEAT_3", "THEORETICAL_HOE_CANE_2", "THEORETICAL_HOE_WARTS_3", "THEORETICAL_HOE_SUNFLOWER_1",
                "THEORETICAL_HOE_WILD_ROSE_3", "FUNGI_CUTTER", "FUNGI_CUTTER_3", "CACTUS_KNIFE", "CACTUS_KNIFE_2", "MELON_DICER_3", "PUMPKIN_DICER", "COCO_CHOPPER_2",
                "BASIC_GARDENING_HOE", "ADVANCED_GARDENING_AXE", "BINGHOE"}) {
            assertTrue(FarmingBlocks.isFarmingTool(id), id);
        }
    }

    @Test
    void otherItemsAreNoFarmingTools() {
        for (String id : new String[] {"ASPECT_OF_THE_END", "HYPERION", "DIAMOND_PICKAXE", "WHEAT", "ENCHANTED_CARROT", "", "THEORETICAL"}) {
            assertFalse(FarmingBlocks.isFarmingTool(id), id);
        }
        assertFalse(FarmingBlocks.isFarmingTool(null));
    }
}
