package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pet level number: von Haus aus aus, speichern und laden, und - das Wichtige - keine Funktion der 26.3-Umstellung */
class ModConfigPetLevelTest {

    @Test
    void itIsOffFromTheStart() {
        assertFalse(new ModConfig().inventory.pets.petLevel.enabled, "neue Funktionen sind von Haus aus aus");
    }

    @Test
    void theChoiceSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.pets.petLevel.enabled = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.pets.petLevel.enabled);
    }

    @Test
    void aFileFromBeforeGetsTheDefault() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.pets.petLevel);
        assertFalse(loaded.inventory.pets.petLevel.enabled);
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"petLevel\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.pets.petLevel);
        assertFalse(loaded.inventory.pets.petLevel.enabled);
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.PetsCategory.class.getField("petLevel");
        assertFalse(Update263Scope.categoryFields().contains(field), "Pet level number gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.pets.petLevel.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.petLevel(), "mit dem 26.3-Schalter aus bleibt Pet level number an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.petLevel());
            c.inventory.pets.petLevel.enabled = false;
            assertFalse(FeatureGate.petLevel());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
