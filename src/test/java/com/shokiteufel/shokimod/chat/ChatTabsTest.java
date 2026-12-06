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
    void aMessageOfThisModIsInEveryTab() {
        GuiMessage line = new GuiMessage(0, Component.literal("[ShokiMod] Pest spawn cooldown is over"), null, GuiMessageSource.SYSTEM_CLIENT, null);
        for (ChatTab tab : ChatTab.values()) assertTrue(ChatTabs.visible(tab, line), tab.name());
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
}
