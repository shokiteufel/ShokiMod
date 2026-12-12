package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.CommandAlias;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;

import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;

/**
 * Aliases on sending: whoever sends {@code /g} gets {@code /warp garden}, if the second tab of {@code /shoki shortcut} says so.
 *
 * Origin of the idea: Skyblocker (LGPL-3.0, {@code Shortcuts}, where the same spot hooks into {@code ClientSendMessageEvents.MODIFY_COMMAND}). The rule
 * is in pure form in {@link CommandAlias#rewrite}; here is only the hook into sending. Without an entry in the list a command costs one comparison.
 *
 * <p>Limits: The event runs after other mods may already have seen the command ({@code ALLOW_COMMAND}, for example {@code WarpCommands}); an alias whose
 * target would only be rewritten by such a spot no longer arrives there. A target that is a client command of a mod (such as {@code /shoki ...}) goes to the
 * server instead of into the mod, because it is replaced after client commands have been evaluated.
 */
public final class CommandAliasHandler {

    private CommandAliasHandler() {
    }

    public static void register() {
        ClientSendMessageEvents.MODIFY_COMMAND.register(command -> {
            String sent = rewrite(command);
            if (sent != command && !sent.equals(command)) ShokiMod.LOGGER.info("[Alias] /{} -> /{}", command, sent);
            return sent;
        });
    }

    /** The command that is actually sent (without slash) - with the entries from the settings */
    static String rewrite(String command) {
        ModConfig config = ModConfig.INSTANCE;
        // With the 26.3 switch off the mod replaces nothing (the list stays saved)
        if (config == null || config.aliases == null || config.aliases.isEmpty() || !FeatureGate.update263()) return command;
        return CommandAlias.rewrite(config.aliases, command);
    }
}
