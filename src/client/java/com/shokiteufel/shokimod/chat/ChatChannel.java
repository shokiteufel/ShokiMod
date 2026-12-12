package com.shokiteufel.shokimod.chat;

import java.util.Locale;

/**
 * The chat you are currently writing to on Hypixel: everyone, the party, the guild, the officers, a private conversation or the co-op.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code CurrentChatDisplay}). The six kinds come from there, their colors ("All" yellow, "Party" blue, "Guild" dark green,
 * "Officer" dark turquoise, "CO-OP" turquoise) and the names with which Hypixel reports them ("SKYBLOCK CO-OP" for the co-op). The implementation is our own work: Java.
 */
public enum ChatChannel {
    ALL("§e", "All", "ALL"),
    PARTY("§9", "Party", "PARTY"),
    GUILD("§2", "Guild", "GUILD"),
    OFFICER("§3", "Officer", "OFFICER"),
    PRIVATE("", "Private", "PRIVATE"),
    SKYBLOCK_COOP("§b", "CO-OP", "SKYBLOCK CO-OP");

    private final String colour;
    private final String label;
    private final String serverName;

    ChatChannel(String colour, String label, String serverName) {
        this.colour = colour;
        this.label = label;
        this.serverName = serverName;
    }

    /** The name as it appears in the box, with its color ("§eAll") */
    public String display() {
        return colour + label;
    }

    /** The chat for the name Hypixel gives in "You are now in the X channel" - or null if the mod does not know it (case does not matter) */
    public static ChatChannel fromServerName(String name) {
        if (name == null) return null;
        String wanted = name.trim().toUpperCase(Locale.ROOT);
        for (ChatChannel channel : values()) {
            if (channel.serverName.equals(wanted)) return channel;
        }
        return null;
    }
}
