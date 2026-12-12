package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.CommandAlias;
import com.shokiteufel.shokimod.data.ModConfig;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** The hook into sending: takes the entries from the settings, leaves everything else unchanged and does not break on a missing list. */
class CommandAliasHandlerTest {

    private static CommandAlias alias(String alias, String command) {
        CommandAlias entry = new CommandAlias();
        entry.alias = alias;
        entry.command = command;
        return entry;
    }

    @Test
    void theHookUsesTheConfigAndLeavesOtherCommandsAlone() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            String untouched = "warp hub";
            assertSame(untouched, CommandAliasHandler.rewrite(untouched), "without an entry unchanged, the same string");

            ModConfig.INSTANCE.aliases.add(alias("/g", "/warp garden"));
            assertEquals("warp garden", CommandAliasHandler.rewrite("g"));
            assertEquals("warp garden", CommandAliasHandler.rewrite("G"));
            assertSame(untouched, CommandAliasHandler.rewrite(untouched));
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void withThe263SwitchOffNothingIsReplacedAndTheListStays() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.aliases.add(alias("/g", "/warp garden"));
            assertEquals("warp garden", CommandAliasHandler.rewrite("g"));

            ModConfig.INSTANCE.update263.enabled = false;
            assertSame("g", CommandAliasHandler.rewrite("g"), "off: the command goes out unchanged");
            assertEquals(1, ModConfig.INSTANCE.aliases.size(), "the list stays saved");

            ModConfig.INSTANCE.update263.enabled = true;
            assertEquals("warp garden", CommandAliasHandler.rewrite("g"), "on again: the alias takes effect again");
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void aMissingListBreaksNothing() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.aliases = null;
            assertSame("g", CommandAliasHandler.rewrite("g"));
            ModConfig.INSTANCE.aliases = new ArrayList<>();
            assertSame("g", CommandAliasHandler.rewrite("g"));
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void aDisabledAliasDoesNotFireInTheHook() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            CommandAlias off = alias("g", "warp garden");
            off.enabled = false;
            ModConfig.INSTANCE.aliases.add(off);
            assertEquals("g", CommandAliasHandler.rewrite("g"));
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
