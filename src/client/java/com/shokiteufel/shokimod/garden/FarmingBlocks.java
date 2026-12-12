package com.shokiteufel.shokimod.garden;

import java.util.Set;

/**
 * Which blocks in the Garden are crops and which tool is a farming tool - for the Farming HUD (Garden > Farming HUD).
 *
 * <p><b>Blocks:</b> the list is that of SkyHanni ({@code CropType.getCropType}): wheat, carrots, potatoes, the carved pumpkin, sugar cane, melon, cactus, cocoa, both mushrooms,
 * nether wart, wild rose, sunflower (moonflower and sunflower are the same block). The name is the registry name without "minecraft:".
 *
 * <p><b>Young plants:</b> as in SkyHanni, a plant at age 0 does not count (it gives nothing, a hit on it is not harvesting) - except sugar cane and cactus: they grow upwards,
 * and their lowest piece is harvested too. Blocks without an age (melon, pumpkin, mushrooms, wild rose, sunflower) always count.
 *
 * <p><b>Tools:</b> the ids are those in Skyblocker's {@code FarmingHudWidget.FARMING_TOOLS} (hoes with THEORETICAL_HOE_..., Fungi Cutter, Cactus Knife, Melon Dicer, Pumpkin Dicer,
 * Coco Chopper, the garden hoe and the garden axe, the bingo hoe). The beginning is compared, so that the tiers (_1, _2, _3, _2 ...) all count.
 */
public final class FarmingBlocks {

    private static final Set<String> CROPS = Set.of("wheat", "carrots", "potatoes", "carved_pumpkin", "pumpkin", "sugar_cane", "melon", "cactus", "cocoa",
            "red_mushroom", "brown_mushroom", "nether_wart", "rose_bush", "sunflower");

    /** These grow upwards: even at age 0 it is a harvest */
    private static final Set<String> TALL = Set.of("sugar_cane", "cactus");

    private static final String[] TOOL_PREFIXES = {"THEORETICAL_HOE", "FUNGI_CUTTER", "CACTUS_KNIFE", "MELON_DICER", "PUMPKIN_DICER", "COCO_CHOPPER",
            "BASIC_GARDENING_HOE", "ADVANCED_GARDENING_HOE", "BASIC_GARDENING_AXE", "ADVANCED_GARDENING_AXE", "BINGHOE"};

    private FarmingBlocks() {
    }

    /** Pure: is this a crop? (registry name without "minecraft:") */
    public static boolean isCrop(String blockPath) {
        return blockPath != null && CROPS.contains(blockPath);
    }

    /**
     * Pure: does a hit on this block count as harvested? {@code age} is the age of the block, or -1 if it has none. A non-crop never counts; a young plant (age 0) only
     * for sugar cane and cactus.
     */
    public static boolean counts(String blockPath, int age) {
        if (!isCrop(blockPath)) return false;
        if (age == 0 && !TALL.contains(blockPath)) return false;
        return true;
    }

    /** Pure: is the SkyBlock id that of a farming tool? Null and empty are none. */
    public static boolean isFarmingTool(String skyblockId) {
        if (skyblockId == null || skyblockId.isEmpty()) return false;
        for (String prefix : TOOL_PREFIXES) {
            if (skyblockId.startsWith(prefix)) return true;
        }
        return false;
    }
}
