package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Visitor chat: von Haus aus aus, mit Basis NPC; speichern und laden; keine Funktion der 26.3-Umstellung */
class ModConfigVisitorChatTest {

    @Test
    void itIsOffFromTheStartWithTheThreeHelpersOnAndTheNpcPrice() {
        ModConfig.GardenVisitorChatCategory c = new ModConfig().garden.visitorChat;
        assertFalse(c.enabled);
        assertTrue(c.hideChat);
        assertTrue(c.compactRewards);
        assertTrue(c.coinsPerCopper);
        assertEquals(ModConfig.VisitorPriceSource.NPC, c.priceSource, "Basis NPC");
        assertTrue(c.showGardenExp && c.showFarmingXp && c.showCopper && c.showBits && c.showExtraItems, "von Haus aus bleibt jede Belohnung in der kurzen Zeile");
        assertTrue(c.copperRateInTooltip, "der Kurs im Tooltip von Accept Offer gilt, sobald die Funktion an ist");
        assertTrue(c.valueExtraItems, "Copper und Extra-Items zusammen ergeben das Verhaeltnis");
        assertFalse(FeatureGate.visitorChat(), "die Frage bei jeder Chatzeile");
    }

    @Test
    void thePriceSourcesHaveReadableNames() {
        assertEquals("NPC", ModConfig.VisitorPriceSource.NPC.toString());
        assertEquals("Insta Buy", ModConfig.VisitorPriceSource.INSTA_BUY.toString());
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.garden.visitorChat.enabled = true;
        c.garden.visitorChat.hideChat = false;
        c.garden.visitorChat.coinsPerCopper = false;
        c.garden.visitorChat.showFarmingXp = false;
        c.garden.visitorChat.showExtraItems = false;
        c.garden.visitorChat.copperRateInTooltip = false;
        c.garden.visitorChat.valueExtraItems = false;
        c.garden.visitorChat.priceSource = ModConfig.VisitorPriceSource.INSTA_BUY;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.garden.visitorChat.enabled);
        assertFalse(again.garden.visitorChat.hideChat);
        assertTrue(again.garden.visitorChat.compactRewards);
        assertFalse(again.garden.visitorChat.coinsPerCopper);
        assertFalse(again.garden.visitorChat.showFarmingXp);
        assertFalse(again.garden.visitorChat.showExtraItems);
        assertTrue(again.garden.visitorChat.showCopper);
        assertFalse(again.garden.visitorChat.copperRateInTooltip);
        assertFalse(again.garden.visitorChat.valueExtraItems);
        assertEquals(ModConfig.VisitorPriceSource.INSTA_BUY, again.garden.visitorChat.priceSource);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"garden\":{}}", ModConfig.class);
        ModConfig.repairGardenTools(loaded.garden);
        assertNotNull(loaded.garden.visitorChat);
        assertFalse(loaded.garden.visitorChat.enabled);
        assertEquals(ModConfig.VisitorPriceSource.NPC, loaded.garden.visitorChat.priceSource);
    }

    @Test
    void anExplicitNullBlockOrPriceIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"garden\":{\"visitorChat\":null}}", ModConfig.class);
        ModConfig.repairGardenTools(loaded.garden);
        assertNotNull(loaded.garden.visitorChat);

        ModConfig second = ModConfig.GSON.fromJson("{\"garden\":{\"visitorChat\":{\"priceSource\":null}}}", ModConfig.class);
        ModConfig.repairGardenTools(second.garden);
        assertEquals(ModConfig.VisitorPriceSource.NPC, second.garden.visitorChat.priceSource);
    }

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.GardenCategory.class.getField("visitorChat");
        assertFalse(Update263Scope.categoryFields().contains(field), "Visitor chat gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.garden.visitorChat.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.visitorChat(), "mit dem 26.3-Schalter aus bleibt Visitor chat an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.visitorChat());
            c.garden.visitorChat.enabled = false;
            assertFalse(FeatureGate.visitorChat());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
