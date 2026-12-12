package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Book level: off by default, saving and loading, and - the important part - not a feature of the 26.3 transition */
class ModConfigBookLevelTest {

    @Test
    void itIsOffFromTheStart() {
        assertFalse(new ModConfig().inventory.bookLevel.enabled, "new features are off by default");
    }

    @Test
    void theChoiceSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.bookLevel.enabled = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.bookLevel.enabled);
    }

    @Test
    void aFileFromBeforeGetsTheDefault() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.bookLevel);
        assertFalse(loaded.inventory.bookLevel.enabled);
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"bookLevel\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.bookLevel);
        assertFalse(loaded.inventory.bookLevel.enabled);
    }

    // ------------------------------------------------------------------ not a 26.3 feature

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.InventoryCategory.class.getField("bookLevel");
        assertFalse(Update263Scope.categoryFields().contains(field), "Book level does not belong to 26.3: it must not disappear with the switch");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.bookLevel.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.bookLevel(), "with the 26.3 switch off Book level stays on");
            c.update263.enabled = true;
            assertTrue(FeatureGate.bookLevel());
            c.inventory.bookLevel.enabled = false;
            assertFalse(FeatureGate.bookLevel());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
