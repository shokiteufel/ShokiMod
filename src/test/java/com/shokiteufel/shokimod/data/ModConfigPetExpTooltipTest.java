package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pet exp tooltip: off by default, saving and loading, and not a feature of the 26.3 switchover */
class ModConfigPetExpTooltipTest {

    @Test
    void itIsOffFromTheStart() {
        ModConfig.PetExpTooltipCategory c = new ModConfig().inventory.pets.petExpTooltip;
        assertFalse(c.enabled);
        assertFalse(c.showAlways);
        assertFalse(FeatureGate.petExpTooltip(), "the check for every description");
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.pets.petExpTooltip.enabled = true;
        c.inventory.pets.petExpTooltip.showAlways = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.pets.petExpTooltip.enabled);
        assertTrue(again.inventory.pets.petExpTooltip.showAlways);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.pets.petExpTooltip);
        assertFalse(loaded.inventory.pets.petExpTooltip.enabled);
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"petExpTooltip\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.pets.petExpTooltip);
        assertFalse(loaded.inventory.pets.petExpTooltip.enabled);
    }

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.PetsCategory.class.getField("petExpTooltip");
        assertFalse(Update263Scope.categoryFields().contains(field), "Pet exp tooltip does not belong to 26.3: it must not disappear with the switch");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.pets.petExpTooltip.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.petExpTooltip(), "with the 26.3 switch off, Pet exp tooltip stays on");
            c.update263.enabled = true;
            assertTrue(FeatureGate.petExpTooltip());
            c.inventory.pets.petExpTooltip.enabled = false;
            assertFalse(FeatureGate.petExpTooltip());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
