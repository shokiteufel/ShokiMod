package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bazaar > Custom icons: von Haus aus aus, speichern und laden, und es ruht mit dem 26.3-Schalter (der Ordner Bazaar gehoert dazu) */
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
        assertFalse(old.inventory.bazaarAuction.bazaar.customIcons, "eine Datei ohne die Einstellung bleibt bei aus");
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
            assertFalse(FeatureGate.bazaarCustomIcons(), "mit dem 26.3-Schalter aus ruht es, wie der ganze Ordner Bazaar");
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
            assertFalse(FeatureGate.bazaarHelpers(), "die Hilfen lesen das Fenster nur, wenn eine von ihnen an ist");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
