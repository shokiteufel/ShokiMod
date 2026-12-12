package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bazaar > Custom icons: off by default, saving and loading, and it is dormant with the 26.3 switch (the Bazaar folder belongs to it) */
class ModConfigBazaarCustomIconsTest {

    @Test
    void itIsOffFromTheStart() {
        assertFalse(new ModConfig().inventory.bazaarAuction.bazaar.customIcons);
        assertFalse(FeatureGate.bazaarCustomIcons());
    }

    @Test
    void itLivesInTheBazaarFolderUnderTheNameCustomIcons() throws NoSuchFieldException {
        ConfigOption option = ModConfig.BazaarHelpersCategory.class.getField("customIcons").getAnnotation(ConfigOption.class);
        assertEquals("Custom icons", option.name());
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.bazaarAuction.bazaar.customIcons = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.bazaarAuction.bazaar.customIcons);
    }

    @Test
    void aFileFromBeforeKeepsItOff() {
        ModConfig old = ModConfig.GSON.fromJson("{\"inventory\":{\"bazaar\":{\"purchaseHelper\":true}}}", ModConfig.class);
        ModConfig.migrateInventoryGroups(old);
        assertTrue(old.inventory.bazaarAuction.bazaar.purchaseHelper);
        assertFalse(old.inventory.bazaarAuction.bazaar.customIcons, "a file without the setting stays off");
    }

    @Test
    void theGateFollowsTheSwitchAndThe263Switch() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            ModConfig.INSTANCE = c;
            c.update263.enabled = true;
            c.inventory.bazaarAuction.bazaar.customIcons = true;
            assertTrue(FeatureGate.bazaarCustomIcons());
            c.update263.enabled = false;
            assertFalse(FeatureGate.bazaarCustomIcons(), "with the 26.3 switch off it is dormant, like the whole Bazaar folder");
            c.update263.enabled = true;
            c.inventory.bazaarAuction.bazaar.customIcons = false;
            assertFalse(FeatureGate.bazaarCustomIcons());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void itDoesNotSwitchOnTheOtherBazaarHelpers() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            ModConfig.INSTANCE = c;
            c.inventory.bazaarAuction.bazaar.customIcons = true;
            assertFalse(FeatureGate.bazaarHelpers(), "the helpers only read the window when one of them is on");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
