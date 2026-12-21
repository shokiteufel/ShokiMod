package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfitKuudraArmorTest {

    @Test
    void onlyTheBasicTierOfTheFiveSetsIsSalvaged() {
        assertTrue(ProfitTracker.isKuudraArmor("TERROR_LEGGINGS"));
        assertTrue(ProfitTracker.isKuudraArmor("AURORA_HELMET"));
        assertTrue(ProfitTracker.isKuudraArmor("HOLLOW_BOOTS"));
        assertFalse(ProfitTracker.isKuudraArmor("INFERNAL_TERROR_LEGGINGS"));
        assertFalse(ProfitTracker.isKuudraArmor("MOLTEN_CLOAK"));
        assertFalse(ProfitTracker.isKuudraArmor("CRIMSON_HUNTER_HELMET"));
        assertFalse(ProfitTracker.isKuudraArmor(null));
    }
}
