package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat Tabs: die Leiste nach den Schaltern, welcher Reiter gilt, die Laenge des Verlaufs, und welche Zeile in welchem Reiter steht */
class ChatTabsTest {

    private ModConfig saved;

    @BeforeEach
    void setUp() {
        saved = ModConfig.INSTANCE;
        ModConfig.INSTANCE = new ModConfig();
    }

    @AfterEach
    void tearDown() {
        ModConfig.INSTANCE = saved;
    }

    private static GuiMessage message(String legacy) {
        return new GuiMessage(0, StyledText.ofLegacy(legacy).toComponent(), null, GuiMessageSource.SYSTEM_SERVER, null);
    }

    // ------------------------------------------------------------------ die Leiste

    @Test
    void theDefaultStripIsAllGeneralPartyGuildNpc() {
        assertEquals(List.of(ChatTab.ALL, ChatTab.GENERAL, ChatTab.PARTY, ChatTab.GUILD, ChatTab.NPC), ChatTabs.shownTabs(new ModConfig().chatTab.channelTabs));
    }

    @Test
    void theSwitchesPickTheTabsAndKeepTheirOrder() {
        ModConfig.ChatTabsCategory c = new ModConfig().chatTab.channelTabs;
        c.showAll = false;
        c.showDirect = true;
        c.showNpc = false;
        assertEquals(List.of(ChatTab.GENERAL, ChatTab.PARTY, ChatTab.GUILD, ChatTab.DIRECT), ChatTabs.shownTabs(c));
    }

    @Test
    void theChosenTabCountsIfItIsInTheStripElseTheFirstOne() {
        List<ChatTab> strip = List.of(ChatTab.GENERAL, ChatTab.PARTY);
        assertEquals(ChatTab.PARTY, ChatTabs.effective(strip, ChatTab.PARTY));
        assertEquals(ChatTab.GENERAL, ChatTabs.effective(strip, ChatTab.ALL), "All ist nicht in der Leiste: der erste gilt");
        assertEquals(ChatTab.GENERAL, ChatTabs.effective(strip, ChatTab.NPC));
    }

    @Test
    void anEmptyStripMeansAll() {
        assertEquals(ChatTab.ALL, ChatTabs.effective(List.of(), ChatTab.PARTY));
    }

    // ------------------------------------------------------------------ die Laenge des Verlaufs

    @Test
    void withTheTabsOffTheHistoryIsTheGamesHundredLines() {
        assertEquals(100, ChatTabs.historyLimit());
    }

    @Test
    void withTheTabsOnTheHistoryIsAsLongAsSetButNeverShorterThanTheGames() {
        ModConfig.INSTANCE.chatTab.channelTabs.enabled = true;
        assertEquals(500, ChatTabs.historyLimit());
        ModConfig.INSTANCE.chatTab.channelTabs.historyLines = 800;
        assertEquals(800, ChatTabs.historyLimit());
        ModConfig.INSTANCE.chatTab.channelTabs.historyLines = 20;
        assertEquals(100, ChatTabs.historyLimit());
    }

    // ------------------------------------------------------------------ welche Zeile wohin

    @Test
    void aPlayersLineIsInGeneralAndNotInNpc() {
        GuiMessage line = message("§8[§6290§8] §b[MVP§d+§b] lrg89§f: hallo");
        assertTrue(ChatTabs.visible(ChatTab.GENERAL, line));
        assertFalse(ChatTabs.visible(ChatTab.NPC, line));
        assertTrue(ChatTabs.visible(ChatTab.ALL, line));
    }

    @Test
    void aDropLineIsInNpcAndNotInGeneral() {
        GuiMessage line = message("§6§lRARE DROP! §f Enchanted Diamond");
        assertTrue(ChatTabs.visible(ChatTab.NPC, line));
        assertFalse(ChatTabs.visible(ChatTab.GENERAL, line));
    }

    @Test
    void aPartyLineIsInThePartyTabAndNotInTheGuildTab() {
        GuiMessage line = message("§9Party §8> §b[MVP§d+§b] lrg89§f: peee");
        assertTrue(ChatTabs.visible(ChatTab.PARTY, line));
        assertFalse(ChatTabs.visible(ChatTab.GUILD, line));
        assertTrue(ChatTabs.visible(ChatTab.GENERAL, line));
    }

    @Test
    void aMessageOfThisModIsOnlyInAllAndNpc() {
        GuiMessage line = new GuiMessage(0, Component.literal("[ShokiMod] Pest spawn cooldown is over"), null, GuiMessageSource.SYSTEM_CLIENT, null);
        assertTrue(ChatTabs.visible(ChatTab.ALL, line));
        assertTrue(ChatTabs.visible(ChatTab.NPC, line), "kein Spieler hat sie geschrieben");
        for (ChatTab tab : new ChatTab[] {ChatTab.GENERAL, ChatTab.PARTY, ChatTab.GUILD, ChatTab.DIRECT}) assertFalse(ChatTabs.visible(tab, line), tab.name());
        assertFalse(ChatTabs.visible(ChatTab.CUSTOM, line), "Custom zeigt von Haus aus Gilde und Party, nicht Other");
    }

    @Test
    void theCustomTabShowsTheModsLinesOnlyWithOther() {
        GuiMessage line = new GuiMessage(0, Component.literal("[ShokiMod] Pest spawn cooldown is over"), null, GuiMessageSource.SYSTEM_CLIENT, null);
        assertTrue(ChatTabs.visible(ChatTab.CUSTOM, new ChatTabRouter.Custom(false, false, false, false, false, true), line));
        assertFalse(ChatTabs.visible(ChatTab.CUSTOM, new ChatTabRouter.Custom(true, true, true, true, true, false), line));
    }

    @Test
    void theDmTabStillShowsPrivateMessages() {
        GuiMessage line = message("§dFrom §b[MVP§c+§b] Eisengolem§7: Boop!");
        assertTrue(ChatTabs.visible(ChatTab.DIRECT, line));
    }

    @Test
    void theModsOwnLinesCountLikeAnyLineNoPlayerWrote() {
        ChatTabRouter.Custom none = ChatTabRouter.Custom.NONE;
        for (ChatTab tab : ChatTab.values()) {
            boolean expected = tab == ChatTab.ALL || tab == ChatTab.NPC;
            assertEquals(expected, ChatTabs.ownLineVisible(tab, none), tab.name());
        }
        assertTrue(ChatTabs.ownLineVisible(ChatTab.CUSTOM, new ChatTabRouter.Custom(false, false, false, false, false, true)));
    }

    @Test
    void aLineItCannotReadIsShown() {
        // eine Zeile ohne Inhalt darf keinen Fehler werfen und keine Zeile verschlucken: sie steht dort, wo "kein Spieler" gilt
        GuiMessage empty = new GuiMessage(0, Component.empty(), null, GuiMessageSource.SYSTEM_SERVER, null);
        assertTrue(ChatTabs.visible(ChatTab.NPC, empty));
        assertFalse(ChatTabs.visible(ChatTab.GENERAL, empty));
    }

    @Test
    void theTabsAreNotRunningWhileSwitchedOff() {
        assertFalse(ChatTabs.active());
        assertFalse(ChatTabs.filterApplied());
    }

    // ------------------------------------------------------------------ der Befehl beim Klick

    @Test
    void partyAndGuildSendTheirChatCommandWhenSwitchedTo() {
        assertEquals("chat party", ChatTabs.channelCommand(ChatTab.ALL, ChatTab.PARTY, true, true, false));
        assertEquals("chat guild", ChatTabs.channelCommand(ChatTab.ALL, ChatTab.GUILD, true, true, false));
        assertEquals("chat party", ChatTabs.channelCommand(ChatTab.GUILD, ChatTab.PARTY, true, true, false));
    }

    @Test
    void allAndGeneralSendChatAllOnlyWhenTheSwitchIsOn() {
        assertNull(ChatTabs.channelCommand(ChatTab.PARTY, ChatTab.ALL, true, true, false));
        assertNull(ChatTabs.channelCommand(ChatTab.PARTY, ChatTab.GENERAL, true, true, false));
        assertEquals("chat all", ChatTabs.channelCommand(ChatTab.PARTY, ChatTab.ALL, true, true, true));
        assertEquals("chat all", ChatTabs.channelCommand(ChatTab.GUILD, ChatTab.GENERAL, true, true, true));
    }

    @Test
    void theSwitchesTurnTheCommandsOffOneByOne() {
        assertNull(ChatTabs.channelCommand(ChatTab.ALL, ChatTab.PARTY, false, true, true));
        assertNull(ChatTabs.channelCommand(ChatTab.ALL, ChatTab.GUILD, true, false, true));
        assertEquals("chat guild", ChatTabs.channelCommand(ChatTab.ALL, ChatTab.GUILD, false, true, false));
    }

    @Test
    void dmNpcAndCustomHaveNoChatOfTheirOwnAndSendNothing() {
        for (ChatTab tab : new ChatTab[] {ChatTab.DIRECT, ChatTab.NPC, ChatTab.CUSTOM}) {
            assertNull(ChatTabs.channelCommand(ChatTab.ALL, tab, true, true, true), tab.name());
        }
    }

    @Test
    void aSecondClickOnTheSameTabSendsNothing() {
        for (ChatTab tab : ChatTab.values()) assertNull(ChatTabs.channelCommand(tab, tab, true, true, true), tab.name());
    }

    @Test
    void theCommandsAreOnFromTheStartExceptChatAll() {
        ModConfig.ChatTabsCategory c = new ModConfig().chatTab.channelTabs;
        assertTrue(c.autoChatParty);
        assertTrue(c.autoChatGuild);
        assertFalse(c.autoChatAll);
    }

    // ------------------------------------------------------------------ der Custom-Reiter

    @Test
    void theCustomTabIsNotInTheStripFromTheStartAndComesLastWhenSwitchedOn() {
        assertFalse(ChatTabs.shownTabs(new ModConfig().chatTab.channelTabs).contains(ChatTab.CUSTOM));
        ModConfig.ChatTabsCategory c = new ModConfig().chatTab.channelTabs;
        c.showCustom = true;
        List<ChatTab> strip = ChatTabs.shownTabs(c);
        assertEquals(ChatTab.CUSTOM, strip.get(strip.size() - 1));
    }

    @Test
    void theCustomTabShowsGuildAndPartyFromTheStart() {
        ModConfig.ChatTabsCategory c = new ModConfig().chatTab.channelTabs;
        assertEquals(new ChatTabRouter.Custom(false, true, true, false, false, false), ChatTabs.customOf(c));
    }

    @Test
    void theCustomChoiceFollowsTheSwitches() {
        ModConfig.ChatTabsCategory c = new ModConfig().chatTab.channelTabs;
        c.customPublic = true;
        c.customParty = false;
        c.customGuild = false;
        c.customDirect = true;
        c.customCoop = true;
        c.customOther = true;
        assertEquals(new ChatTabRouter.Custom(true, false, false, true, true, true), ChatTabs.customOf(c));
    }

    @Test
    void theCustomTabNameIsTheOneSetUpToTwelveCharactersAndCustomWhenEmpty() {
        assertEquals("Custom", ChatTabs.labelOf(ChatTab.CUSTOM, "Custom"));
        assertEquals("Gilde", ChatTabs.labelOf(ChatTab.CUSTOM, "  Gilde "));
        assertEquals("Custom", ChatTabs.labelOf(ChatTab.CUSTOM, ""));
        assertEquals("Custom", ChatTabs.labelOf(ChatTab.CUSTOM, "   "));
        assertEquals("Custom", ChatTabs.labelOf(ChatTab.CUSTOM, null));
        assertEquals("Eins zwei dr", ChatTabs.labelOf(ChatTab.CUSTOM, "Eins zwei drei vier"), "nach zwoelf Zeichen ist Schluss");
        assertTrue(ChatTabs.labelOf(ChatTab.CUSTOM, "Ein sehr langer Name").length() <= ChatTabs.MAX_CUSTOM_NAME);
    }

    @Test
    void theNameOfTheCustomTabDoesNotChangeTheOtherLabels() {
        assertEquals("Party", ChatTabs.labelOf(ChatTab.PARTY, "Gilde"));
        assertEquals("All", ChatTabs.labelOf(ChatTab.ALL, null));
    }

    @Test
    void theCustomTabFilterShowsOnlyTheChosenKinds() {
        ChatTabRouter.Custom guildAndParty = new ChatTabRouter.Custom(false, true, true, false, false, false);
        GuiMessage party = message("§9Party §8> §b[MVP§d+§b] lrg89§f: peee");
        GuiMessage guild = message("§2Guild > §b[MVP§d+§b] lrg89 §e[Iron]§f: h");
        GuiMessage publicChat = message("§8[§6290§8] §b[MVP§d+§b] lrg89§f: hallo");
        GuiMessage drop = message("§6§lRARE DROP! §f Enchanted Diamond");
        assertTrue(ChatTabs.visible(ChatTab.CUSTOM, guildAndParty, party));
        assertTrue(ChatTabs.visible(ChatTab.CUSTOM, guildAndParty, guild));
        assertFalse(ChatTabs.visible(ChatTab.CUSTOM, guildAndParty, publicChat));
        assertFalse(ChatTabs.visible(ChatTab.CUSTOM, guildAndParty, drop));
    }

    @Test
    void theCustomTabUsesTheChoiceOfTheSettingsWhenNoneIsGiven() {
        ModConfig.INSTANCE.chatTab.channelTabs.customPublic = true;
        ModConfig.INSTANCE.chatTab.channelTabs.customParty = false;
        ModConfig.INSTANCE.chatTab.channelTabs.customGuild = false;
        assertTrue(ChatTabs.visible(ChatTab.CUSTOM, message("§8[§6290§8] §b[MVP§d+§b] lrg89§f: hallo")));
        assertFalse(ChatTabs.visible(ChatTab.CUSTOM, message("§9Party §8> §b[MVP§d+§b] lrg89§f: peee")));
    }
}
