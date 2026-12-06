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
    void theCustomTabIsEmptyWithoutAChoice() {
        for (ChatLineKind kind : ChatLineKind.values()) assertFalse(ChatTabRouter.visible(ChatTab.CUSTOM, kind), kind.name());
        for (ChatLineKind kind : ChatLineKind.values()) assertFalse(ChatTabRouter.Custom.NONE.matches(kind), kind.name());
    }

    @Test
    void theCustomTabShowsOnlyTheKindsChosen() {
        // das Beispiel des Users: nur Gilde und Party
        ChatTabRouter.Custom guildAndParty = new ChatTabRouter.Custom(false, true, true, false, false, false);
        assertTrue(ChatTabRouter.visible(ChatTab.CUSTOM, ChatLineKind.PARTY_CHAT, guildAndParty));
        assertTrue(ChatTabRouter.visible(ChatTab.CUSTOM, ChatLineKind.PARTY_SYSTEM, guildAndParty), "auch die Meldungen des Servers zur Party");
        assertTrue(ChatTabRouter.visible(ChatTab.CUSTOM, ChatLineKind.GUILD_CHAT, guildAndParty));
        assertTrue(ChatTabRouter.visible(ChatTab.CUSTOM, ChatLineKind.GUILD_SYSTEM, guildAndParty));
        for (ChatLineKind kind : new ChatLineKind[] {ChatLineKind.PUBLIC, ChatLineKind.PRIVATE_CHAT, ChatLineKind.DIRECT_SYSTEM, ChatLineKind.COOP_CHAT, ChatLineKind.OTHER}) {
            assertFalse(ChatTabRouter.visible(ChatTab.CUSTOM, kind, guildAndParty), kind.name());
        }
    }

    @Test
    void eachSwitchOfTheCustomTabOpensExactlyItsKinds() {
        assertEquals(EnumSet.of(ChatLineKind.PUBLIC), kindsOf(new ChatTabRouter.Custom(true, false, false, false, false, false)));
        assertEquals(EnumSet.of(ChatLineKind.PARTY_CHAT, ChatLineKind.PARTY_SYSTEM), kindsOf(new ChatTabRouter.Custom(false, true, false, false, false, false)));
        assertEquals(EnumSet.of(ChatLineKind.GUILD_CHAT, ChatLineKind.GUILD_SYSTEM), kindsOf(new ChatTabRouter.Custom(false, false, true, false, false, false)));
        assertEquals(EnumSet.of(ChatLineKind.PRIVATE_CHAT, ChatLineKind.DIRECT_SYSTEM), kindsOf(new ChatTabRouter.Custom(false, false, false, true, false, false)));
        assertEquals(EnumSet.of(ChatLineKind.COOP_CHAT), kindsOf(new ChatTabRouter.Custom(false, false, false, false, true, false)));
        assertEquals(EnumSet.of(ChatLineKind.OTHER), kindsOf(new ChatTabRouter.Custom(false, false, false, false, false, true)));
    }

    @Test
    void allSwitchesOnShowEveryKindAndEveryKindHasASwitch() {
        assertEquals(EnumSet.allOf(ChatLineKind.class), kindsOf(new ChatTabRouter.Custom(true, true, true, true, true, true)));
    }

    private static Set<ChatLineKind> kindsOf(ChatTabRouter.Custom custom) {
        Set<ChatLineKind> out = EnumSet.noneOf(ChatLineKind.class);
        for (ChatLineKind kind : ChatLineKind.values()) if (ChatTabRouter.visible(ChatTab.CUSTOM, kind, custom)) out.add(kind);
        return out;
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
        assertEquals("Custom", ChatTab.CUSTOM.label());
        assertEquals(7, ChatTab.values().length);
        assertFalse(ChatTab.values()[0] == ChatTab.NPC);
    }
}
