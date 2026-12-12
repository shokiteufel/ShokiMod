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
 * Chat Tabs and Player Messages together (report from the user, 6.12.): the lines of Ironman players ("[1] [MVP+] JerryDye ♲: ...") were in the NPC tab instead of General.
 * Player Messages rewrites the line (parts in free order, plus the Ironman mode symbol), the tabs only see the new line - the path here is that of the game:
 * line from the server, {@link ChatFilterEngine#decide}, line in the history, tabs.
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

    /** The server's line through the chat path; what ends up in the history (the new line, or the old one if nothing is rewritten) */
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
        assertTrue(visible(ChatTab.GENERAL, line), "written by a player: General");
        assertFalse(visible(ChatTab.NPC, line), "not an NPC");
        assertFalse(visible(ChatTab.PARTY, line));
        assertFalse(visible(ChatTab.GUILD, line));
    }

    @Test
    void anIronmanLineIsAPlayerLineAndStaysOutOfNpc() {
        StyledText shown = inHistory(LEVEL_RANK_NAME, parts(MessagePart.SKYBLOCK_LEVEL, MessagePart.PLAYER_NAME, MessagePart.MODE_IRONMAN));
        assertEquals("[1] [MVP+] JerryDye ♲: Lowballing 875m /visit oppian", shown.plain(), "this is how the line appears in chat, as in the user's screenshot");
        assertGeneralOnly(shown);
    }

    @Test
    void theCauseTheRewrittenLineAloneCannotBeReadAsAPlayerLine() {
        // Without the memory the line "Word ♲: Text" is not a player line for the all-chat pattern - exactly that was in the NPC tab in the screenshot
        StyledText shown = inHistory(LEVEL_RANK_NAME, parts(MessagePart.SKYBLOCK_LEVEL, MessagePart.PLAYER_NAME, MessagePart.MODE_IRONMAN));
        assertEquals(ChatLineKind.OTHER, ChatLineClassifier.classify(shown, "Me", false));
        ChatLineMemory.clear();
        assertFalse(visible(ChatTab.GENERAL, shown), "without memory it falls through");
        assertTrue(visible(ChatTab.NPC, shown));
    }

    @Test
    void anEmblemBeforeTheRankAndTheLevelInFrontWorkToo() {
        // "[326] ● [VIP] fr1to ♲: anyone want to trade red gifts" - level, emblem, name with rank, Ironman
        StyledText shown = inHistory("§8[§6326§8] §c● §a[VIP] fr1to§f: anyone want to trade red gifts",
                parts(MessagePart.SKYBLOCK_LEVEL, MessagePart.EMBLEM, MessagePart.PLAYER_NAME, MessagePart.MODE_IRONMAN));
        assertEquals("[326] ● [VIP] fr1to ♲: anyone want to trade red gifts", shown.plain());
        assertGeneralOnly(shown);
    }

    @Test
    void anyOrderOfThePartsWorks() {
        // the order is free: Ironman before the name, the level after the name
        StyledText shown = inHistory(LEVEL_RANK_NAME, parts(MessagePart.MODE_IRONMAN, MessagePart.PLAYER_NAME, MessagePart.SKYBLOCK_LEVEL));
        assertEquals("♲ [MVP+] JerryDye [1]: Lowballing 875m /visit oppian", shown.plain());
        assertGeneralOnly(shown);
    }

    @Test
    void aPartyLineWithTheIronmanSignStaysInTheParty() {
        StyledText shown = inHistory("§9Party §8> §b[MVP§c+§b] Bob§f: hi", parts(MessagePart.PLAYER_NAME, MessagePart.MODE_IRONMAN));
        assertEquals("Party > [MVP+] Bob ♲: hi", shown.plain());
        assertTrue(visible(ChatTab.PARTY, shown));
        assertTrue(visible(ChatTab.GENERAL, shown), "written by a player");
        assertFalse(visible(ChatTab.NPC, shown));
        assertFalse(visible(ChatTab.GUILD, shown));
    }

    @Test
    void aLineThatStaysAsTheServerSentItIsReadAsBefore() {
        // Player Messages' default leaves an ordinary line as it is: nothing is rewritten, nothing remembered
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
        assertFalse(visible(ChatTab.GENERAL, shown), "after the connection ends the history is empty anyway");
    }
}
