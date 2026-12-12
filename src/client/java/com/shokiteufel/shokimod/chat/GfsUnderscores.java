package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.ShokiMod;

import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;

import java.util.Locale;
import java.util.Set;

/**
 * When sending {@code /gfs}: underscores in a sack name become spaces ("/gfs ENCHANTED_COAL 64" goes out as "/gfs ENCHANTED COAL 64").
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code GetFromSacksTabComplete.handleUnderlineReplace}). The suggestions after {@code /gfs} ({@link SackItems}) give the
 * names with underscores because the chat input suggests word by word; Hypixel wants the name with spaces. SkyHanni puts them back when sending - but only
 * if it is a name from the sack list, otherwise the command stays as it was typed. The implementation is our own work: Java.
 *
 * <p><b>Typed commands only:</b> The mod itself sends {@code gfs OIL_BARREL 5} and {@code gfs UMBER_KEY 2} (refuelling, keys; {@code CommandSequence}). Both
 * are in the sack list and would otherwise be rewritten - yet they are proven in exactly this form. That is why {@link #asOwn(Runnable)} marks them, and the mod
 * does not touch them (in SkyHanni {@code senderIsSkyhanni}).
 *
 * <p>Only with the "/gfs Sack" switch on, in SkyBlock and with the 26.3 switch on; otherwise the command goes out as it is.
 */
public final class GfsUnderscores {

    /** The mod is currently sending a command of its own: It runs through {@code MODIFY_COMMAND} within the same call, so a flag is enough */
    private static boolean own = false;

    private GfsUnderscores() {
    }

    public static void register() {
        ClientSendMessageEvents.MODIFY_COMMAND.register(GfsUnderscores::modify);
    }

    /** Performs the sending and counts as "the mod's own command" while doing so: it is never rewritten */
    public static void asOwn(Runnable send) {
        boolean before = own;
        own = true;
        try {
            send.run();
        } finally {
            own = before;
        }
    }

    /** What {@code MODIFY_COMMAND} calls: the command without slash, just as it goes out */
    static String modify(String command) {
        if (own || command == null) return command;
        try {
            if (!TabCompleteCommands.active("gfs")) return command;
            String sent = rewrite(command, SackItems.realNames());
            if (!sent.equals(command)) ShokiMod.LOGGER.info("[Chat] /{} -> /{}", command, sent);
            return sent;
        } catch (RuntimeException e) {
            // An error here must never cost a command: it goes out as typed
            return command;
        }
    }

    /**
     * The command as it goes out.
     *
     * @param command   without slash ("gfs ENCHANTED_COAL 64")
     * @param realNames the real names of the sack items, upper case, with spaces
     */
    static String rewrite(String command, Set<String> realNames) {
        String[] words = command.split(" ", -1);
        // "gfs <name> <amount>": at least three words, otherwise there is no name to replace
        if (words.length < 3) return command;
        String name = words[0].toLowerCase(Locale.ROOT);
        if (!name.equals("gfs") && !name.equals("getfromsacks")) return command;

        StringBuilder middle = new StringBuilder();
        for (int i = 1; i < words.length - 1; i++) {
            if (i > 1) middle.append(' ');
            middle.append(words[i]);
        }
        String raw = middle.toString();
        String real = raw.replace('_', ' ');
        if (real.equals(raw)) return command;
        if (!realNames.contains(real.toUpperCase(Locale.ROOT))) return command;
        return words[0] + " " + real + " " + words[words.length - 1];
    }
}
