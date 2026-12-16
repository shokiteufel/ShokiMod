package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guild / Party > Party > Guild request profile: the request line opens the profile, "Click here to accept" stays Hypixel's */
class GuildRequestClickTest {

    private static final String RULE = "§9§m-----------------------------------------------------";
    private static final String ACCEPT = "/guild accept Test_Player";

    private static Component request(String who) {
        return Component.literal(RULE + "\n" + who + "§r §ehas requested to join the Guild!\n§r§bClick here §r§eto accept or type §r§b/guild accept Test_Player§r§e!\n" + RULE)
                .withStyle(Style.EMPTY.withClickEvent(new ClickEvent.RunCommand(ACCEPT))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to accept"))));
    }

    private static String commandAt(StyledText line, String part) {
        return ((ClickEvent.RunCommand) line.styleAt(line.plain().indexOf(part)).getClickEvent()).command();
    }

    @Test
    void offFromTheStart() {
        assertFalse(new ModConfig().guild.party.guildRequestProfile);
    }

    @Test
    void onlyTheRequestLineOpensTheProfile() {
        for (String who : new String[]{"§b[MVP§c+§b] Test_Player", "§6[MVP§0++§6] Test_Player", "§7Test_Player"}) {
            Component before = request(who);
            StyledText old = StyledText.of(before);
            StyledText line = StyledText.of(GuildRequestClick.rewrite(before));
            assertEquals(old.plain(), line.plain());
            assertEquals(old.legacy(), line.legacy(), "colours stay");
            assertEquals("/pv Test_Player", commandAt(line, "Test_Player"));
            assertEquals("/pv Test_Player", commandAt(line, "has requested"));
            assertTrue(GuildRequestClick.isOwn(line.styleAt(line.plain().indexOf("Test_Player"))));
            assertEquals(ACCEPT, commandAt(line, "Click here"));
            assertEquals(ACCEPT, commandAt(line, "/guild accept"));
            assertEquals(ACCEPT, commandAt(line, "---"));
            assertFalse(GuildRequestClick.isOwn(line.styleAt(line.plain().indexOf("Click here"))));
        }
    }

    @Test
    void otherLinesStayTheSame() {
        for (String text : new String[]{
                "Guild > Someone: Test_Player has requested to join the Guild!",
                "Test_Player has requested to join the Guild!",
                "Test_Player has requested to join the Guild!\nClick here to accept or type /guild accept Other!",
                "Guild > Test_Player joined."}) {
            Component message = Component.literal(text);
            assertSame(message, GuildRequestClick.rewrite(message));
        }
    }
}
