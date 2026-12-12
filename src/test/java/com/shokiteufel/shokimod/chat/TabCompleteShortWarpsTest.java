package com.shokiteufel.shokimod.chat;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.shokiteufel.shokimod.handler.WarpCommands;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The short forms of "Shorten /warp" are also in the suggestions for the command word (2.14.5). */
class TabCompleteShortWarpsTest {

    /** The suggestions as the chat input gets them for server commands: the reader is positioned after the slash */
    private static Suggestions server(String typed) throws Exception {
        CommandDispatcher<Object> d = new CommandDispatcher<>();
        for (String name : new String[] {"resetlocation", "resourcepackbook", "resourcepackhelp", "hub"}) {
            d.register(LiteralArgumentBuilder.<Object>literal(name).executes(c -> 0));
        }
        StringReader reader = new StringReader(typed);
        reader.skip();
        ParseResults<Object> parse = d.parse(reader, new Object());
        return d.getCompletionSuggestions(parse, typed.length()).get();
    }

    private static List<String> texts(Suggestions s) {
        return s.getList().stream().map(Suggestion::getText).toList();
    }

    @Test
    void resShowsRestNextToTheServersCommands() throws Exception {
        Suggestions merged = TabCompleteCommands.addShortWarps("/res", 4, server("/res"), WarpCommands.shortNames());
        assertEquals(List.of("resetlocation", "resourcepackbook", "resourcepackhelp", "rest", "restless"), texts(merged));
        assertEquals("/restless", merged.getList().get(4).apply("/res"), "the selection only replaces the command word");
    }

    @Test
    void aWarpTheServerAlreadyHasAppearsOnce() throws Exception {
        Suggestions merged = TabCompleteCommands.addShortWarps("/hu", 3, server("/hu"), WarpCommands.shortNames());
        assertEquals(List.of("hub"), texts(merged));
    }

    @Test
    void withoutServerCommandsTheWarpsStillShow() throws Exception {
        Suggestions merged = TabCompleteCommands.addShortWarps("/Wiz", 4, server("/Wiz"), WarpCommands.shortNames());
        assertTrue(texts(merged).containsAll(List.of("wiz", "wizard", "wizard_tower")) || texts(merged).containsAll(List.of("wizard", "wizard_tower")), texts(merged).toString());
    }

    @Test
    void nothingIsAddedForASlashAloneBehindASpaceOrWithoutAMatch() throws Exception {
        Suggestions list = server("/res");
        assertSame(list, TabCompleteCommands.addShortWarps("/", 1, list, WarpCommands.shortNames()));
        assertSame(list, TabCompleteCommands.addShortWarps("/warp res", 9, list, WarpCommands.shortNames()));
        assertSame(list, TabCompleteCommands.addShortWarps("/zzz", 4, list, WarpCommands.shortNames()));
        assertSame(list, TabCompleteCommands.addShortWarps("res", 3, list, WarpCommands.shortNames()), "not a command");
    }
}
