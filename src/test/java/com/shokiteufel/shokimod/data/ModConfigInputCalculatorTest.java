package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.annotations.Category;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UI & Visuals > Input Calculator (after Skyblocker): off by default, saving and loading, a file from before without the subcategory, the gate in {@link FeatureGate}
 * (with the location) and the names in the editor.
 */
class ModConfigInputCalculatorTest {

    private static void with(Consumer<ModConfig> change, Runnable then) {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            change.accept(ModConfig.INSTANCE);
            then.run();
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theCalculatorIsOffFromTheStart() {
        ModConfig c = new ModConfig();
        assertNotNull(c.uiVisuals.inputCalculator);
        assertFalse(c.uiVisuals.inputCalculator.enabled, "everything new is off");
        with(x -> {
        }, () -> assertFalse(FeatureGate.inputCalculator()));
    }

    @Test
    void theSwitchOpensTheGateAndTheLocation() {
        with(c -> c.uiVisuals.inputCalculator.enabled = true, () -> {
            assertTrue(FeatureGate.inputCalculator());
            assertTrue(FeatureGate.location(), "the calculating only applies in SkyBlock: the mod has to read the location");
        });
    }

    @Test
    void theChoiceSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.uiVisuals.inputCalculator.enabled = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.uiVisuals.inputCalculator.enabled);
        ModConfig off = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(new ModConfig()), ModConfig.class);
        assertFalse(off.uiVisuals.inputCalculator.enabled);
    }

    @Test
    void aFileFromBeforeHasNoSubCategoryAndGetsItFromTheRepair() {
        // A file from 2.5.7 and earlier only knows Skyblock Inventory Screen - the subcategory no longer exists since 2.5.14: Gson skips the entry, nothing breaks
        ModConfig loaded = assertDoesNotThrow(() -> ModConfig.GSON.fromJson("{\"uiVisuals\":{\"inventoryScreen\":{\"showEquipment\":true}}}", ModConfig.class));
        assertNotNull(loaded.uiVisuals.inputCalculator, "Gson leaves the field at the default");
        assertFalse(loaded.uiVisuals.inputCalculator.enabled);

        ModConfig broken = ModConfig.GSON.fromJson("{\"uiVisuals\":{\"inputCalculator\":null}}", ModConfig.class);
        assertNull(broken.uiVisuals.inputCalculator, "Gson takes over the null");
        ModConfig.repairUiVisuals(broken);
        assertNotNull(broken.uiVisuals.inputCalculator);
        assertFalse(broken.uiVisuals.inputCalculator.enabled);
        assertDoesNotThrow(() -> ModConfig.repairUiVisuals(null));
    }

    @Test
    void theNamesAreTheOnesAskedFor() throws NoSuchFieldException {
        Category sub = ModConfig.UiVisualsCategory.class.getField("inputCalculator").getAnnotation(Category.class);
        assertNotNull(sub);
        assertEquals("Input Calculator", sub.name());
        assertTrue(sub.desc().contains("Idea from Skyblocker."), sub.desc());

        ConfigOption option = ModConfig.InputCalculatorCategory.class.getField("enabled").getAnnotation(ConfigOption.class);
        assertNotNull(option);
        assertEquals("Calculate in Number Signs", option.name());
        assertTrue(option.desc().contains("Idea from Skyblocker."), option.desc());
        assertTrue(option.desc().contains("45656445465 = 45,656,445,465"), "the user's example is in the description");
    }
}
