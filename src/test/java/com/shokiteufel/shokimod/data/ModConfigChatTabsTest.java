package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat > Chat Tabs: von Haus aus aus, die Reiter der Leiste, speichern und laden, kaputte Dateien, und der 26.3-Schalter */
class ModConfigChatTabsTest {

    private static void withConfig(java.util.function.Consumer<ModConfig> change, Runnable then) {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            change.accept(c);
            ModConfig.INSTANCE = c;
            then.run();
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void itIsOffFromTheStart() {
        ModConfig.ChatTabsCategory c = new ModConfig().chatTab.channelTabs;
        assertFalse(c.enabled);
        withConfig(x -> {
        }, () -> assertFalse(FeatureGate.chatTabs()));
    }

    @Test
    void theDefaultTabsAreAllGeneralPartyGuildAndNpcAndDmIsOff() {
        ModConfig.ChatTabsCategory c = new ModConfig().chatTab.channelTabs;
        assertTrue(c.showAll);
        assertTrue(c.showGeneral);
        assertTrue(c.showParty);
        assertTrue(c.showGuild);
        assertTrue(c.showNpc);
        assertFalse(c.showDirect);
        assertEquals(ModConfig.ChatTabsPosition.ABOVE, c.position);
        assertEquals(500, c.historyLines);
    }

    @Test
    void theCustomTabIsOffFromTheStartAndShowsGuildAndParty() {
        ModConfig.ChatTabsCategory c = new ModConfig().chatTab.channelTabs;
        assertFalse(c.showCustom);
        assertEquals("Custom", c.customName);
        assertFalse(c.customPublic);
        assertTrue(c.customParty);
        assertTrue(c.customGuild);
        assertFalse(c.customDirect);
        assertFalse(c.customCoop);
        assertFalse(c.customOther);
    }

    @Test
    void theCustomChoicesSurviveSavingAndLoadingAndANullNameIsRepaired() {
        ModConfig c = new ModConfig();
        c.chatTab.channelTabs.showCustom = true;
        c.chatTab.channelTabs.customName = "Gilde";
        c.chatTab.channelTabs.customPublic = true;
        c.chatTab.channelTabs.customParty = false;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.chatTab.channelTabs.showCustom);
        assertEquals("Gilde", again.chatTab.channelTabs.customName);
        assertTrue(again.chatTab.channelTabs.customPublic);
        assertFalse(again.chatTab.channelTabs.customParty);
        assertTrue(again.chatTab.channelTabs.customGuild);
        ModConfig broken = ModConfig.GSON.fromJson("{\"chatTab\":{\"channelTabs\":{\"customName\":null}}}", ModConfig.class);
        ModConfig.repairChatTab(broken);
        assertEquals("Custom", broken.chatTab.channelTabs.customName);
    }

    @Test
    void theChatCommandsSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.chatTab.channelTabs.autoChatParty = false;
        c.chatTab.channelTabs.autoChatGuild = false;
        c.chatTab.channelTabs.autoChatAll = true;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertFalse(again.chatTab.channelTabs.autoChatParty);
        assertFalse(again.chatTab.channelTabs.autoChatGuild);
        assertTrue(again.chatTab.channelTabs.autoChatAll);
        ModConfig old = ModConfig.GSON.fromJson("{\"chatTab\":{\"channelTabs\":{\"enabled\":true}}}", ModConfig.class);
        assertTrue(old.chatTab.channelTabs.autoChatParty, "eine Datei von vorher bekommt die Vorgabe");
        assertFalse(old.chatTab.channelTabs.autoChatAll);
    }

    @Test
    void theSwitchTurnsOnTheGateAndTheLocationReading() {
        withConfig(c -> c.chatTab.channelTabs.enabled = true, () -> {
            assertTrue(FeatureGate.chatTabs());
            assertTrue(FeatureGate.location(), "das Gebiet (SkyBlock) kommt aus der Tab-Liste und der Seitenleiste: sie muessen mitgelesen werden");
        });
    }

    @Test
    void theSwitchOf263TurnsItOffBecauseItLivesInTheChatTab() {
        withConfig(c -> {
            c.chatTab.channelTabs.enabled = true;
            c.update263.enabled = false;
        }, () -> assertFalse(FeatureGate.chatTabs()));
    }

    @Test
    void theChatTabIsInTheListOfThe263Menu() throws NoSuchFieldException {
        Field chat = ModConfig.class.getField("chatTab");
        assertTrue(Update263Scope.categoryFields().contains(chat), "die Unterkategorie verschwindet mit dem Reiter Chat");
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.chatTab.channelTabs.enabled = true;
        c.chatTab.channelTabs.position = ModConfig.ChatTabsPosition.RIGHT;
        c.chatTab.channelTabs.showAll = false;
        c.chatTab.channelTabs.showDirect = true;
        c.chatTab.channelTabs.historyLines = 750;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        ModConfig.ChatTabsCategory t = again.chatTab.channelTabs;
        assertTrue(t.enabled);
        assertEquals(ModConfig.ChatTabsPosition.RIGHT, t.position);
        assertFalse(t.showAll);
        assertTrue(t.showGeneral);
        assertTrue(t.showDirect);
        assertEquals(750, t.historyLines);
    }

    @Test
    void theInfoTextIsNotSaved() {
        String json = ModConfig.GSON.toJson(new ModConfig());
        assertTrue(json.contains("\"channelTabs\""));
        assertTrue(json.contains("\"historyLines\""));
        assertFalse(json.contains("\"about\""));
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"chatTab\":{\"dungeonAmbience\":true}}", ModConfig.class);
        ModConfig.repairChatTab(loaded);
        assertNotNull(loaded.chatTab.channelTabs);
        assertFalse(loaded.chatTab.channelTabs.enabled);
        assertTrue(loaded.chatTab.channelTabs.showGeneral);
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"chatTab\":{\"channelTabs\":null}}", ModConfig.class);
        ModConfig.repairChatTab(loaded);
        assertNotNull(loaded.chatTab.channelTabs);
        assertEquals(500, loaded.chatTab.channelTabs.historyLines);
    }

    @Test
    void damagedValuesAreBroughtBackIntoRange() {
        ModConfig low = ModConfig.GSON.fromJson("{\"chatTab\":{\"channelTabs\":{\"historyLines\":5,\"position\":null}}}", ModConfig.class);
        ModConfig.repairChatTab(low);
        assertEquals(100, low.chatTab.channelTabs.historyLines);
        assertEquals(ModConfig.ChatTabsPosition.ABOVE, low.chatTab.channelTabs.position);
        ModConfig high = ModConfig.GSON.fromJson("{\"chatTab\":{\"channelTabs\":{\"historyLines\":999999}}}", ModConfig.class);
        ModConfig.repairChatTab(high);
        assertEquals(1000, high.chatTab.channelTabs.historyLines);
    }
}
