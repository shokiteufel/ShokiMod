package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.render.hud.SafariHud;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Recipe cost: von Haus aus aus, speichern und laden, und - das Wichtige - keine Funktion der 26.3-Umstellung */
class ModConfigRecipeCostTest {

    @Test
    void itIsOffFromTheStartWithTheChosenDefaults() {
        ModConfig.RecipeCostCategory c = new ModConfig().inventory.bazaarAuction.recipeCost;
        assertFalse(c.enabled, "neue Funktionen sind von Haus aus aus");
        assertEquals(ModConfig.RecipeCostMode.INSTANT_BUY, c.mode);
        assertEquals(ModConfig.RecipeCostPosition.ABOVE_WINDOW, c.position);
    }

    @Test
    void theModeHasLabelsAndSwitchesToTheOther() {
        assertEquals("Insta Buy", ModConfig.RecipeCostMode.INSTANT_BUY.toString());
        assertEquals("Buy Order", ModConfig.RecipeCostMode.BUY_ORDER.toString());
        assertEquals(ModConfig.RecipeCostMode.BUY_ORDER, ModConfig.RecipeCostMode.INSTANT_BUY.other());
        assertEquals(ModConfig.RecipeCostMode.INSTANT_BUY, ModConfig.RecipeCostMode.BUY_ORDER.other());
    }

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.bazaarAuction.recipeCost.enabled = true;
        c.inventory.bazaarAuction.recipeCost.mode = ModConfig.RecipeCostMode.BUY_ORDER;
        c.inventory.bazaarAuction.recipeCost.position = ModConfig.RecipeCostPosition.HUD_EDITOR;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.bazaarAuction.recipeCost.enabled);
        assertEquals(ModConfig.RecipeCostMode.BUY_ORDER, again.inventory.bazaarAuction.recipeCost.mode);
        assertEquals(ModConfig.RecipeCostPosition.HUD_EDITOR, again.inventory.bazaarAuction.recipeCost.position);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.bazaarAuction.recipeCost);
        assertFalse(loaded.inventory.bazaarAuction.recipeCost.enabled);
        assertEquals(ModConfig.RecipeCostMode.INSTANT_BUY, loaded.inventory.bazaarAuction.recipeCost.mode);
    }

    @Test
    void anExplicitNullBlockOrValueIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"recipeCost\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.bazaarAuction.recipeCost);

        ModConfig second = ModConfig.GSON.fromJson("{\"inventory\":{\"recipeCost\":{\"mode\":null,\"position\":null}}}", ModConfig.class);
        ModConfig.repairInventory(second);
        assertEquals(ModConfig.RecipeCostMode.INSTANT_BUY, second.inventory.bazaarAuction.recipeCost.mode);
        assertEquals(ModConfig.RecipeCostPosition.ABOVE_WINDOW, second.inventory.bazaarAuction.recipeCost.position);
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.BazaarAuctionCategory.class.getField("recipeCost");
        assertFalse(Update263Scope.categoryFields().contains(field), "Recipe cost gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.bazaarAuction.recipeCost.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.recipeCost(), "mit dem 26.3-Schalter aus bleibt Recipe cost an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.recipeCost());
            c.inventory.bazaarAuction.recipeCost.enabled = false;
            assertFalse(FeatureGate.recipeCost());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxIsNoBoxOfThe263Functions() {
        assertFalse(SafariHud.Panel.RECIPE_COST.from263());
    }

    @Test
    void theBoxCarriesItsOwnPositionAndSize() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            SafariHud.Panel panel = SafariHud.Panel.RECIPE_COST;
            panel.setPosition(0.3f, 0.4f);
            panel.setScale(1.5f);
            panel.setAlpha(0.5f);
            assertEquals(0.3f, ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.hudX);
            assertEquals(0.4f, ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.hudY);
            assertEquals(1.5f, panel.scale());
            assertEquals(0.5f, panel.alpha());
            assertEquals(0.3f, panel.x());
            assertEquals(0.4f, panel.y());
            assertEquals("Recipe cost", panel.settingsSearch());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theBoxIsNotVisibleWhileTheSwitchIsOff() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            assertFalse(SafariHud.Panel.RECIPE_COST.visible());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
