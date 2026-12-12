package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.ChatTabCategory;
import com.shokiteufel.shokimod.data.ModConfig.MessagePart;

import net.minecraft.network.chat.ClickEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static com.shokiteufel.shokimod.chat.Chat4Support.line;
import static com.shokiteufel.shokimod.chat.Chat4Support.normal;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Chat (part 4): Player Messages and Translator in the chat path ({@link ChatFilterEngine#decide}): when a line is replaced, when it stays, and what the click carries.
 */
class ChatPlayerMessagesWayTest {

    private static final ChatPlace SKYBLOCK = ChatPlace.of(true, "Hub", false);
    private static final String RANKED = "§8[§6290§8] §b[MVP§d+§b] lrg89§f: a";

    @BeforeEach
    void before() {
        TranslateLines.clear();
    }

    @AfterEach
    void after() {
        TranslateLines.clear();
    }

    private static ChatTabCategory config(Consumer<ChatTabCategory> on) {
        return ChatTestSupport.chat(on);
    }

    private static ChatVerdict decide(StyledText line, ChatTabCategory c, ChatPlace place) {
        return new ChatFilterEngine().decide(line.plain(), line.toComponent(), c, place, 1000L);
    }

    private static ChatVerdict decide(String legacy, ChatTabCategory c, ChatPlace place) {
        return decide(line(legacy), c, place);
    }

    private static StyledText replaced(ChatVerdict v) {
        assertEquals(ChatVerdict.Kind.REPLACE, v.kind());
        assertEquals(1, v.lines().size());
        return StyledText.of(v.lines().get(0).component());
    }

    private static void reversed(ChatTabCategory c) {
        c.playerMessages.enable = true;
        c.playerMessages.partsOrder = new ArrayList<>(List.of(MessagePart.PLAYER_NAME, MessagePart.SKYBLOCK_LEVEL));
    }

    @Test
    void everythingIsOffFromTheStart() {
        for (String l : new String[] {RANKED, "§bCo-op > §7nea89o§f: hallooooo", "§dFrom §b[MVP§c+§b] Eisengolem§7: danke",
                "§aFriend > §b[MVP§c+§b] Bob §ejoined."}) {
            assertEquals(ChatVerdict.Kind.SHOW, decide(l, new ChatTabCategory(), SKYBLOCK).kind(), l);
        }
    }

    @Test
    void theLineIsRewrittenInSkyBlockOnly() {
        ChatTabCategory c = config(ChatPlayerMessagesWayTest::reversed);
        assertEquals(normal("§b[MVP§d+§b] lrg89§r §8[§6290§8]§f: a"), replaced(decide(RANKED, c, SKYBLOCK)).legacy());
        assertEquals(ChatVerdict.Kind.SHOW, decide(RANKED, c, ChatPlace.of(false, "Hub", false)).kind(), "outside of SkyBlock every line stays");
    }

    @Test
    void aLineThatLooksTheSameStays() {
        ChatTabCategory c = config(x -> x.playerMessages.enable = true);
        assertEquals(ChatVerdict.Kind.SHOW, decide(RANKED, c, SKYBLOCK).kind(), "SkyHanni's default leaves an ordinary line as it is");
    }

    @Test
    void theOwnLineWithoutAColourBeforeTheColonIsRecognisedByTheName() {
        ChatPlace me = new Chat4Support.Place("Hub").own("lrg89");
        ChatTabCategory c = config(ChatPlayerMessagesWayTest::reversed);
        StyledText out = replaced(decide("§8[§6290§8] §b[MVP§d+§b] lrg89§r: hi", c, me));
        assertEquals("[MVP+] lrg89 [290]: hi", out.plain());
        // If you are not the player, their line without a colour code is not a player line
        assertEquals(ChatVerdict.Kind.SHOW, decide("§8[§6290§8] §b[MVP§d+§b] lrg89§r: hi", c, new Chat4Support.Place("Hub").own("other")).kind());
    }

    // ---- the rank hider ----

    @Test
    void theRankHiderAloneChangesOtherLinesButNotPlayerChat() {
        ChatTabCategory c = config(x -> x.playerMessages.playerRankHider = true);
        assertEquals(normal("§aFriend > §bBob §ejoined."), replaced(decide("§aFriend > §b[MVP§c+§b] Bob §ejoined.", c, SKYBLOCK)).legacy());
        assertEquals(ChatVerdict.Kind.SHOW, decide(RANKED, c, SKYBLOCK).kind(), "it only touches a player line with Enable Chat Formatting on");
        assertEquals(ChatVerdict.Kind.SHOW, decide("§9Party §8> §b[MVP§d+§b] lrg89§f: peee", c, SKYBLOCK).kind());
    }

    @Test
    void withTheFormattingOnTheRankHiderWorksOnPlayerChatToo() {
        ChatTabCategory c = config(x -> {
            x.playerMessages.enable = true;
            x.playerMessages.playerRankHider = true;
        });
        assertEquals(normal("§8[§6290§8]§r §blrg89§f: a"), replaced(decide(RANKED, c, SKYBLOCK)).legacy());
    }

    // ---- the click to translate ----

    private static int numberIn(StyledText line) {
        ClickEvent click = line.firstClick();
        assertInstanceOf(ClickEvent.RunCommand.class, click);
        String command = ((ClickEvent.RunCommand) click).command();
        assertTrue(command.startsWith("/shoki translateline "), command);
        return Integer.parseInt(command.substring("/shoki translateline ".length()));
    }

    @Test
    void aPlayerLineGetsTheClickAndTheTextIsRemembered() {
        ChatTabCategory c = config(x -> x.translator.translateOnClick = true);
        StyledText out = replaced(decide("[58] §7nea89o§7: haiiiii", c, SKYBLOCK));
        assertEquals("[58] nea89o: haiiiii", out.plain(), "the text of the line stays");
        assertEquals("haiiiii", TranslateLines.get(numberIn(out)), "only the message is remembered");
    }

    @Test
    void everyKindOfPlayerChatGetsTheClickExceptShow() {
        ChatTabCategory c = config(x -> x.translator.translateOnClick = true);
        for (String l : new String[] {RANKED, "§bCo-op > §7nea89o§f: hallooooo", "§9Party §8> §b[MVP§d+§b] lrg89§f: peee",
                "§2Guild > §b[MVP§d+§b] infave §e[Em]§f: CEMENT", "§dFrom §b[MVP§c+§b] Eisengolem§7: danke"}) {
            StyledText out = replaced(decide(l, c, SKYBLOCK));
            assertNotNull(out.firstClick(), l);
        }
        assertEquals(ChatVerdict.Kind.SHOW,
                decide("§b[MVP§c+§b] hannibal2§f§7 is holding §8[§6Heroic Aspect of the Void§8]", c, SKYBLOCK).kind(), "a /show line is not translated");
    }

    @Test
    void aLineThatIsNoPlayerChatGetsNoClick() {
        ChatTabCategory c = config(x -> x.translator.translateOnClick = true);
        assertEquals(ChatVerdict.Kind.SHOW, decide("§aYou found a thing", c, SKYBLOCK).kind());
        assertEquals(ChatVerdict.Kind.SHOW, decide("§e[NPC] Sirius§f: The highest bidder was Bob", c, SKYBLOCK).kind());
    }

    @Test
    void aLineWithAClickOfItsOwnIsNotTouched() {
        ChatTabCategory c = config(x -> x.translator.translateOnClick = true);
        StyledText mine = line(RANKED).withEvents(new ClickEvent.RunCommand("/other"), null);
        assertEquals(ChatVerdict.Kind.SHOW, decide(mine, c, SKYBLOCK).kind());
        // and nothing was remembered
        assertNull(TranslateLines.get(0));
    }

    @Test
    void theClickComesOnTheReformattedLine() {
        ChatTabCategory c = config(x -> {
            reversed(x);
            x.translator.translateOnClick = true;
        });
        StyledText out = replaced(decide(RANKED, c, SKYBLOCK));
        assertEquals("[MVP+] lrg89 [290]: a", out.plain());
        assertEquals("a", TranslateLines.get(numberIn(out)));
    }

    @Test
    void theSwitchesKeepTheirOwnEffects() {
        // The click alone does not change the text; rebuilding alone does not attach a click
        StyledText clickOnly = replaced(decide(RANKED, config(x -> x.translator.translateOnClick = true), SKYBLOCK));
        assertEquals(line(RANKED).plain(), clickOnly.plain());
        StyledText formatOnly = replaced(decide(RANKED, config(ChatPlayerMessagesWayTest::reversed), SKYBLOCK));
        assertNull(formatOnly.firstClick());
        assertFalse(formatOnly.plain().equals(line(RANKED).plain()));
    }

    // ---- the switches register themselves ----

    @Test
    void theSwitchesTurnOnTheRewritePath() {
        assertFalse(new ChatTabCategory().anyRewrite());
        assertTrue(config(x -> x.playerMessages.enable = true).anyRewrite());
        assertTrue(config(x -> x.playerMessages.playerRankHider = true).anyRewrite());
        assertTrue(config(x -> x.translator.translateOnClick = true).anyRewrite());
        // The switches alone, without the main switch, do nothing
        assertFalse(config(x -> x.playerMessages.sameChatColor = true).anyRewrite());
        assertFalse(config(x -> x.playerMessages.chatFilter = true).anyRewrite());
        assertFalse(config(x -> x.playerMessages.hideLevelBrackets = true).anyRewrite());
    }
}
