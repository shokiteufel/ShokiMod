package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HidePumpkinsTest {

    @Test
    void onlyTheCosmeticPumpkinsAreMeant() {
        assertTrue(HidePumpkins.isPumpkin("hypixel_skyblock:item/cosmetic/bundles/halloween26/pumpkin_2_tintable"));
        assertFalse(HidePumpkins.isPumpkin("hypixel_skyblock:item/great_spook/expired_pumpkin"));
        assertFalse(HidePumpkins.isPumpkin("minecraft:pumpkin"));
    }
}
