package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.ChatTabCategory;
import com.shokiteufel.shokimod.data.ModConfig.MessagePart;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.shokiteufel.shokimod.chat.Chat4Support.line;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Chat Tabs und Player Messages zusammen (Meldung des Users, 6.12.): Die Zeilen von Ironman-Spielern ("[1] [MVP+] JerryDye ♲: ...") standen im NPC-Reiter statt in General.
 * Player Messages schreibt die Zeile um (Teile in freier Reihenfolge, dazu das Zeichen des Ironman-Modus), die Reiter sehen erst die neue Zeile - der Weg hier ist der des Spiels:
 * Zeile des Servers, {@link ChatFilterEngine#decide}, Zeile im Verlauf, Reiter.
 */
class ChatTabsRewrittenLinesTest {

    private static final String LEVEL_RANK_NAME = "§8[§71§8] §b[MVP§c+§b] JerryDye§f: Lowballing 875m /visit oppian";
    private static final TabPlayers.Extra IRONMAN = new TabPlayers.Extra(true, TabPlayers.Faction.NONE);

    @BeforeEach
    @AfterEach
    void clean() {
        ChatLineMemory.clear();
    }

    private static ChatTabCategory parts(MessagePart... order) {
        return ChatTestSupport.chat(c -> {
            c.playerMessages.enable = true;
            c.playerMessages.partsOrder = new ArrayList<>(List.of(order));
        });
    }

    private static Chat4Support.Place place() {
        return new Chat4Support.Place("Hub").own("Me").tab(Map.of("JerryDye", IRONMAN, "fr1to", IRONMAN, "Bob", IRONMAN));
    }

    /** Die Zeile des Servers durch den Weg des Chats; was im Verlauf landet (die neue Zeile, oder die alte, wenn nichts umgeschrieben wird) */
    private static StyledText inHistory(String legacy, ChatTabCategory c) {
        StyledText in = line(legacy);
        ChatVerdict v = new ChatFilterEngine().decide(in.plain(), in.toComponent(), c, place(), 1000L);
        if (v.kind() == ChatVerdict.Kind.REPLACE) return StyledText.of(v.lines().get(0).component());
        assertEquals(ChatVerdict.Kind.SHOW, v.kind());
        return in;
    }

    private static boolean visible(ChatTab tab, StyledText line) {
        GuiMessage message = new GuiMessage(0, line.toComponent(), null, GuiMessageSource.SYSTEM_SERVER, null);
        return ChatTabs.visible(tab, ChatTabRouter.Custom.NONE, message);
    }

    private static void assertGeneralOnly(StyledText line) {
        assertTrue(visible(ChatTab.ALL, line));
        assertTrue(visible(ChatTab.GENERAL, line), "von einem Spieler geschrieben: General");
        assertFalse(visible(ChatTab.NPC, line), "kein NPC");
        assertFalse(visible(ChatTab.PARTY, line));
        assertFalse(visible(ChatTab.GUILD, line));
    }

    @Test
    void anIronmanLineIsAPlayerLineAndStaysOutOfNpc() {
        StyledText shown = inHistory(LEVEL_RANK_NAME, parts(MessagePart.SKYBLOCK_LEVEL, MessagePart.PLAYER_NAME, MessagePart.MODE_IRONMAN));
        assertEquals("[1] [MVP+] JerryDye ♲: Lowballing 875m /visit oppian", shown.plain(), "so steht die Zeile im Chat, wie auf dem Bild des Users");
        assertGeneralOnly(shown);
    }

    @Test
    void theCauseTheRewrittenLineAloneCannotBeReadAsAPlayerLine() {
        // Ohne das Gedaechtnis ist die Zeile "Wort ♲: Text" fuer das Muster des Chats an alle keine Spielerzeile - genau das lag auf dem Bild im NPC-Reiter
        StyledText shown = inHistory(LEVEL_RANK_NAME, parts(MessagePart.SKYBLOCK_LEVEL, MessagePart.PLAYER_NAME, MessagePart.MODE_IRONMAN));
        assertEquals(ChatLineKind.OTHER, ChatLineClassifier.classify(shown, "Me", false));
        ChatLineMemory.clear();
        assertFalse(visible(ChatTab.GENERAL, shown), "ohne Gedaechtnis faellt sie durch");
        assertTrue(visible(ChatTab.NPC, shown));
    }

    @Test
    void anEmblemBeforeTheRankAndTheLevelInFrontWorkToo() {
        // "[326] ● [VIP] fr1to ♲: anyone want to trade red gifts" - Stufe, Emblem, Name mit Rang, Ironman
        StyledText shown = inHistory("§8[§6326§8] §c● §a[VIP] fr1to§f: anyone want to trade red gifts",
                parts(MessagePart.SKYBLOCK_LEVEL, MessagePart.EMBLEM, MessagePart.PLAYER_NAME, MessagePart.MODE_IRONMAN));
        assertEquals("[326] ● [VIP] fr1to ♲: anyone want to trade red gifts", shown.plain());
        assertGeneralOnly(shown);
    }

    @Test
    void anyOrderOfThePartsWorks() {
        // die Reihenfolge ist frei: Ironman vor dem Namen, die Stufe hinter dem Namen
        StyledText shown = inHistory(LEVEL_RANK_NAME, parts(MessagePart.MODE_IRONMAN, MessagePart.PLAYER_NAME, MessagePart.SKYBLOCK_LEVEL));
        assertEquals("♲ [MVP+] JerryDye [1]: Lowballing 875m /visit oppian", shown.plain());
        assertGeneralOnly(shown);
    }

    @Test
    void aPartyLineWithTheIronmanSignStaysInTheParty() {
        StyledText shown = inHistory("§9Party §8> §b[MVP§c+§b] Bob§f: hi", parts(MessagePart.PLAYER_NAME, MessagePart.MODE_IRONMAN));
        assertEquals("Party > [MVP+] Bob ♲: hi", shown.plain());
        assertTrue(visible(ChatTab.PARTY, shown));
        assertTrue(visible(ChatTab.GENERAL, shown), "von einem Spieler geschrieben");
        assertFalse(visible(ChatTab.NPC, shown));
        assertFalse(visible(ChatTab.GUILD, shown));
    }

    @Test
    void aLineThatStaysAsTheServerSentItIsReadAsBefore() {
        // die Vorgabe von Player Messages laesst eine gewoehnliche Zeile, wie sie ist: nichts wird umgeschrieben, nichts gemerkt
        StyledText shown = inHistory("§8[§6290§8] §b[MVP§d+§b] lrg89§f: a", ChatTestSupport.chat(c -> c.playerMessages.enable = true));
        assertEquals(0, ChatLineMemory.size());
        assertGeneralOnly(shown);
    }

    @Test
    void anNpcLineStaysNpcWhilePlayerMessagesIsOn() {
        StyledText shown = inHistory("§e[NPC] Jerry§f: Click here", parts(MessagePart.SKYBLOCK_LEVEL, MessagePart.PLAYER_NAME, MessagePart.MODE_IRONMAN));
        assertEquals(0, ChatLineMemory.size());
        assertTrue(visible(ChatTab.NPC, shown));
        assertFalse(visible(ChatTab.GENERAL, shown));
    }

    @Test
    void aWordWithAColonIsNotAPlayerJustBecausePlayerMessagesIsOn() {
        StyledText shown = inHistory("§cWarning: the server restarts soon", parts(MessagePart.SKYBLOCK_LEVEL, MessagePart.PLAYER_NAME, MessagePart.MODE_IRONMAN));
        assertEquals(0, ChatLineMemory.size());
        assertTrue(visible(ChatTab.NPC, shown));
        assertFalse(visible(ChatTab.GENERAL, shown));
    }

    @Test
    void theEndOfTheConnectionForgetsTheLines() {
        StyledText shown = inHistory(LEVEL_RANK_NAME, parts(MessagePart.SKYBLOCK_LEVEL, MessagePart.PLAYER_NAME, MessagePart.MODE_IRONMAN));
        assertTrue(ChatLineMemory.size() > 0);
        ChatTabs.reset();
        assertEquals(0, ChatLineMemory.size());
        assertFalse(visible(ChatTab.GENERAL, shown), "nach dem Ende der Verbindung ist der Verlauf ohnehin leer");
    }
}
