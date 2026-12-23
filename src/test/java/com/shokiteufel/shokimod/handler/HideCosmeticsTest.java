package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HideCosmeticsTest {

    @Test
    void onlyTheCosmeticObjectsAreMeant() {
        assertTrue(HideCosmetics.isCosmetic("hypixel_skyblock:item/cosmetic/bundles/halloween26/pumpkin_2_tintable"));
        assertTrue(HideCosmetics.isCosmetic("hypixel_skyblock:item/cosmetic/taylor/winter26/snowflake_large1"));
        assertFalse(HideCosmetics.isCosmetic("hypixel_skyblock:item/great_spook/expired_pumpkin"));
        assertFalse(HideCosmetics.isCosmetic("minecraft:pumpkin"));
    }
}
