package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat Tabs: welche Zeile in welchem Reiter steht */
class ChatTabRouterTest {

    private static Set<ChatTab> tabsOf(ChatLineKind kind) {
        Set<ChatTab> out = EnumSet.noneOf(ChatTab.class);
        for (ChatTab tab : ChatTab.values()) if (ChatTabRouter.visible(tab, kind)) out.add(tab);
        return out;
    }

    @Test
    void allShowsEveryKind() {
        for (ChatLineKind kind : ChatLineKind.values()) assertTrue(ChatTabRouter.visible(ChatTab.ALL, kind), kind.name());
    }

    @Test
    void everyLineIsInExactlyOneOfGeneralAndNpc() {
        for (ChatLineKind kind : ChatLineKind.values()) {
            boolean general = ChatTabRouter.visible(ChatTab.GENERAL, kind);
            boolean npc = ChatTabRouter.visible(ChatTab.NPC, kind);
            assertTrue(general ^ npc, kind.name() + ": in genau einem von beiden");
        }
    }

    @Test
    void generalHoldsWhatPlayersWroteAndNpcWhatTheyDidNot() {
        assertEquals(EnumSet.of(ChatTab.ALL, ChatTab.GENERAL), tabsOf(ChatLineKind.PUBLIC));
        assertEquals(EnumSet.of(ChatTab.ALL, ChatTab.NPC), tabsOf(ChatLineKind.OTHER));
    }

    @Test
    void thePartyChatIsInGeneralAndInThePartyTab() {
        assertEquals(EnumSet.of(ChatTab.ALL, ChatTab.GENERAL, ChatTab.PARTY), tabsOf(ChatLineKind.PARTY_CHAT));
        assertEquals(EnumSet.of(ChatTab.ALL, ChatTab.GENERAL, ChatTab.GUILD), tabsOf(ChatLineKind.GUILD_CHAT));
        assertEquals(EnumSet.of(ChatTab.ALL, ChatTab.GENERAL, ChatTab.DIRECT), tabsOf(ChatLineKind.PRIVATE_CHAT));
    }

    @Test
    void theServersMessagesOfAChatAreInItsTabAndUnderNpcNotGeneral() {
        assertEquals(EnumSet.of(ChatTab.ALL, ChatTab.NPC, ChatTab.PARTY), tabsOf(ChatLineKind.PARTY_SYSTEM));
        assertEquals(EnumSet.of(ChatTab.ALL, ChatTab.NPC, ChatTab.GUILD), tabsOf(ChatLineKind.GUILD_SYSTEM));
        assertEquals(EnumSet.of(ChatTab.ALL, ChatTab.NPC, ChatTab.DIRECT), tabsOf(ChatLineKind.DIRECT_SYSTEM));
    }

    @Test
    void theCoopChatIsOnlyInAllAndGeneral() {
        assertEquals(EnumSet.of(ChatTab.ALL, ChatTab.GENERAL), tabsOf(ChatLineKind.COOP_CHAT));
    }

    @Test
    void theTabsHaveTheLabelsOnTheButtonsInTheOrderOfTheStrip() {
        assertEquals("All", ChatTab.ALL.label());
        assertEquals("General", ChatTab.GENERAL.label());
        assertEquals("Party", ChatTab.PARTY.label());
        assertEquals("Guild", ChatTab.GUILD.label());
        assertEquals("DM", ChatTab.DIRECT.label());
        assertEquals("NPC", ChatTab.NPC.label());
        assertEquals(6, ChatTab.values().length);
        assertFalse(ChatTab.values()[0] == ChatTab.NPC);
    }
}
