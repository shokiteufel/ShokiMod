package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chat Tabs: die Art einer Zeile - Spieler (mit der Farbe des Doppelpunkts), die Chats, die Meldungen des Servers zu ihnen, und alles andere */
class ChatLineClassifierTest {

    private static ChatLineKind kind(String legacy) {
        return ChatLineClassifier.classify(StyledText.ofLegacy(legacy), "Me", false);
    }

    // ------------------------------------------------------------------ Zeilen von Spielern

    @Test
    void aRankedPlayerInThePublicChatIsPublic() {
        assertEquals(ChatLineKind.PUBLIC, kind("§8[§6290§8] §b[MVP§d+§b] lrg89§f: hallo"));
    }

    @Test
    void anUnrankedPlayerWithAGreyColonIsPublicToo() {
        assertEquals(ChatLineKind.PUBLIC, kind("§8[§7100§8] §7Bob§7: hi"));
    }

    @Test
    void aLineWithAColonButNeitherLevelNorRankIsNotAPlayer() {
        // "Reminder: ..." des Servers: ein Wort, ein grauer Doppelpunkt - ohne Stufe und Rang kein Spieler
        assertEquals(ChatLineKind.OTHER, kind("§7Reminder§7: do it"));
        assertEquals(ChatLineKind.OTHER, kind("§cWarning§f: something"));
    }

    @Test
    void theOwnLineWithoutAColourBeforeTheColonCountsEvenWithoutALevel() {
        assertEquals(ChatLineKind.PUBLIC, kind("Me: hi"));
        assertEquals(ChatLineKind.OTHER, kind("Other: hi"), "dieselbe Form von einem anderen Namen ist keine Spielerzeile");
    }

    @Test
    void aShownItemIsPublic() {
        assertEquals(ChatLineKind.PUBLIC, kind("§b[MVP§c+§b] hannibal2§f§7 is holding §8[§6Heroic Aspect of the Void§8]"));
    }

    @Test
    void thePartyGuildOfficerCoopAndPrivateChatsAreTheirOwnKinds() {
        assertEquals(ChatLineKind.PARTY_CHAT, kind("§9Party §8> §b[MVP§d+§b] lrg89§f: peee"));
        assertEquals(ChatLineKind.GUILD_CHAT, kind("§2Guild > §b[MVP§d+§b] lrg89 §e[Iron]§f: h"));
        assertEquals(ChatLineKind.GUILD_CHAT, kind("§2Officer > §b[MVP§d+§b] lrg89 §e[Iron]§f: h"));
        assertEquals(ChatLineKind.COOP_CHAT, kind("§bCo-op > §7nea89o§f: hallooooo"));
        assertEquals(ChatLineKind.PRIVATE_CHAT, kind("§dFrom §b[MVP§c+§b] Eisengolem§7: Boop!"));
        assertEquals(ChatLineKind.PRIVATE_CHAT, kind("§dTo §b[MVP§c+§b] Eisengolem§7: danke"));
    }

    @Test
    void everyPlayerKindCountsAsWrittenByAPlayer() {
        for (ChatLineKind k : new ChatLineKind[] {ChatLineKind.PUBLIC, ChatLineKind.PARTY_CHAT, ChatLineKind.GUILD_CHAT, ChatLineKind.PRIVATE_CHAT, ChatLineKind.COOP_CHAT}) {
            assertTrue(k.playerWritten(), k.name());
        }
        for (ChatLineKind k : new ChatLineKind[] {ChatLineKind.PARTY_SYSTEM, ChatLineKind.GUILD_SYSTEM, ChatLineKind.DIRECT_SYSTEM, ChatLineKind.OTHER}) {
            assertFalse(k.playerWritten(), k.name());
        }
    }

    // ------------------------------------------------------------------ Meldungen des Servers

    @Test
    void thePartyMessagesOfTheServerBelongToTheParty() {
        for (String line : new String[] {"You have joined Bob's party!", "[MVP+] Bob joined the party.", "You left the party.", "Party Members (3)", "You are not in a party right now.",
                "Party invite from Bob", "Bob has invited you to join their party!", "The party was disbanded because all invites expired and the party was empty."}) {
            assertEquals(ChatLineKind.PARTY_SYSTEM, kind(line), line);
        }
    }

    @Test
    void theGuildMessagesOfTheServerBelongToTheGuild() {
        for (String line : new String[] {"Guild > Bob joined.", "Guild > Bob left.", "Bob joined the guild.", "You left the guild!", "Guild invite from Bob"}) {
            assertEquals(ChatLineKind.GUILD_SYSTEM, kind(line), line);
        }
    }

    @Test
    void theFriendMessagesOfTheServerBelongToDirect() {
        for (String line : new String[] {"Friend request from Bob", "You are now friends with Bob", "Friend > Bob joined.", "You don't have anyone to reply to!"}) {
            assertEquals(ChatLineKind.DIRECT_SYSTEM, kind(line), line);
        }
    }

    // ------------------------------------------------------------------ alles andere

    @Test
    void npcDialogueDropsAndServerLinesAreOther() {
        for (String line : new String[] {"§e[NPC] Bob§f: Hello there!", "§6§lRARE DROP! §f Enchanted Diamond", "§aGROSS! A Pest has appeared in Plot - 4!", "From stash: Wheat",
                "You are now in the PARTY channel", ""}) {
            assertEquals(ChatLineKind.OTHER, kind(line), line);
        }
    }

    @Test
    void fromStashIsNotAPrivateMessage() {
        assertEquals(ChatLineKind.OTHER, kind("From stash: Pufferfish"));
    }
}
